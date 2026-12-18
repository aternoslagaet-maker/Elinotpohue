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
 * instead of 18) and re-applies those components onto the held item on demand
 * (any item type) or every tick while the toggle is on. Purely client-side —
 * the server never sees it.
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

		ItemStack held = client.player.getMainHandStack();

		if (held == null || held.isEmpty()
			|| ItemStack.areItemsAndComponentsEqual(held, template)) {
			return;
		}

		try {
			held.applyComponentsFrom(template.getComponents());
		} catch (Exception ignored) {
		}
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
