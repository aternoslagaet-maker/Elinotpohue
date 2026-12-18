package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.ComponentMap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import com.mojang.serialization.DataResult;

/**
 * Local item-component spoof: remembers the full component set of a "skinned"
 * sample item (a helmet the server gave extra components to, e.g. 19-23
 * instead of 18). While enabled, every tick re-applies those components to
 * every stack of the remembered item type in the inventory, so the skin
 * survives relogs and inventory updates (moves, pickups, drops). The one-shot
 * "replace held" action ignores item type. Purely client-side — the server
 * never sees it.
 */
public final class ItemSpoof {
	private static ItemStack sample;
	private static boolean restored;

	private ItemSpoof() {
	}

	public static boolean hasSample() {
		return sampleOrNull() != null;
	}

	public static ItemStack sample(MinecraftClient client) {
		ItemStack stack = sampleOrNull();

		if (stack != null) {
			return stack;
		}

		if (restored) {
			return null;
		}

		restored = true;

		String snbt = ModConfig.get().spoofSampleSnbt;

		if (snbt == null || snbt.isBlank() || client == null || client.world == null) {
			return null;
		}

		try {
			DynamicRegistryManager registryManager = client.world.getRegistryManager();
			DataResult<ItemStack> parsed = ItemStack.CODEC.parse(
				registryManager.getOps(NbtOps.INSTANCE), StringNbtReader.readCompound(snbt));
			sample = parsed.getOrThrow();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to restore spoof sample", e);
		}

		return sample;
	}

	public static void capture(MinecraftClient client) {
		if (client == null || client.player == null || client.world == null) {
			return;
		}

		ItemStack held = client.player.getMainHandStack();

		if (held == null || held.isEmpty()) {
			send(client, "Возьми предмет в основную руку.");
			return;
		}

		sample = held.copy();
		restored = true;

		ModConfig config = ModConfig.get();
		config.itemSpoof = true;

		try {
			DynamicRegistryManager registryManager = client.world.getRegistryManager();
			DataResult<NbtCompound> encoded = ItemStack.CODEC.encodeStart(
				registryManager.getOps(NbtOps.INSTANCE), sample)
				.map(element -> element instanceof NbtCompound compound ? compound : new NbtCompound());
			ModConfig.get().spoofSampleSnbt = encoded.getOrThrow().toString();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to save spoof sample", e);
		}

		ModConfig.get().save();

		ComponentMap components = held.getComponents();
		StringBuilder ids = new StringBuilder();

		for (var component : components) {
			if (ids.length() > 0) {
				ids.append(", ");
			}

			ids.append(Registries.DATA_COMPONENT_TYPE.getId(component.type()));
		}

		send(client, "Запомнил предмет (" + components.size() + " компонентов): " + ids);
		send(client, "Скин закреплён за «" + Registries.ITEM.getId(held.getItem()) + "» и сам применится после перезахода.");
	}

	public static boolean applyToHeld(MinecraftClient client) {
		if (client == null || client.player == null || client.world == null) {
			return false;
		}

		ItemStack template = sample(client);

		if (template == null || template.isEmpty()) {
			send(client, "Сначала запомни предмет с нужными компонентами.");
			return false;
		}

		ItemStack held = client.player.getMainHandStack();

		if (held == null || held.isEmpty()) {
			send(client, "Возьми предмет в основную руку.");
			return false;
		}

		if (ItemStack.areItemsAndComponentsEqual(held, template)) {
			send(client, "В руке уже предмет с этими компонентами.");
			return true;
		}

		try {
			held.applyComponentsFrom(template.getComponents());
		} catch (Exception e) {
			send(client, "Не удалось заменить компоненты: " + e);
			return false;
		}

		send(client, "Компоненты перенесены на предмет в руке (" + held.getItem() + ").");
		return true;
	}

	public static void clear() {
		sample = null;
		restored = true;
		ModConfig config = ModConfig.get();
		config.spoofSampleSnbt = "";
		config.itemSpoof = false;
		config.save();
	}

	public static void tick(MinecraftClient client) {
		if (client == null || client.player == null || client.world == null) {
			return;
		}

		ModConfig config = ModConfig.get();

		if (!config.itemSpoof || org.example.ronin.serverpackcache.Stealth.active()) {
			return;
		}

		ItemStack template = sample(client);

		if (template == null || template.isEmpty()) {
			return;
		}

		for (int i = 0; i < client.player.getInventory().size(); i++) {
			applyIfWrong(client, template, client.player.getInventory().getStack(i));
		}

		applyIfWrong(client, template, client.player.currentScreenHandler.getCursorStack());
	}

	/**
	 * The client wipes locally applied components whenever the server resends
	 * the stack (moves, pickups, drops, screen clicks), so every tick we put
	 * the remembered components back. While a stack is being dragged it lives
	 * in the screen handler cursor, not the inventory, so cover that too.
	 */
	private static void applyIfWrong(MinecraftClient client, ItemStack template, ItemStack stack) {
		if (stack == null || stack.isEmpty()
			|| stack.getItem() != template.getItem()
			|| ItemStack.areItemsAndComponentsEqual(stack, template)) {
			return;
		}

		try {
			stack.applyComponentsFrom(template.getComponents());
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to re-apply spoof components to {}", stack.getItem(), e);
		}
	}

	/** Allows the sample to be re-parsed after (re)joining a world. */
	public static void onWorldJoin() {
		restored = false;
	}

	public static String boundItem(MinecraftClient client) {
		ItemStack template = sample(client);

		if (template == null || template.isEmpty()) {
			return null;
		}

		return Registries.ITEM.getId(template.getItem()).toString();
	}

	private static ItemStack sampleOrNull() {
		return sample != null && !sample.isEmpty() ? sample : null;
	}

	private static void send(MinecraftClient client, String message) {
		if (client.player != null) {
			client.player.sendMessage(Text.literal(message), false);
		}
	}
}
