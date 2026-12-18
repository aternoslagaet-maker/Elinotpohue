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

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.DataResult;

/**
 * Local item-component spoof: remembers the full component set of a "skinned"
 * sample item (a helmet the server gave extra components to, e.g. 19-23
 * instead of 18). Pressing "replace held" binds THAT specific stack (by its
 * pre-apply component state) as a spoof target; every tick the remembered
 * components are re-applied only to bound stacks, because the server wipes
 * client-side components on every inventory resync (moves, pickups, drops,
 * screen clicks). Identical sibling stacks cannot be told apart (everything
 * is client-side), so binding affects all stacks matching the recorded state.
 * Purely client-side — the server never sees it.
 */
public final class ItemSpoof {
	private static final int MAX_TARGETS = 16;
	private static ItemStack sample;
	private static boolean restored;
	private static List<ItemStack> targets;
	private static boolean targetsRestored;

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
		send(client, "Теперь нажми «Заменить предмет (в руке)» на тех предметах, куда перенести скин.");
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

		rememberTarget(client, held);

		try {
			held.applyComponentsFrom(template.getComponents());
		} catch (Exception e) {
			send(client, "Не удалось заменить компоненты: " + e);
			return false;
		}

		send(client, "Компоненты перенесены и закреплены за этим предметом (закреплено: " + targetCount() + ").");
		return true;
	}

	public static void clear() {
		sample = null;
		restored = true;
		targets = new ArrayList<>();
		targetsRestored = true;
		ModConfig config = ModConfig.get();
		config.spoofSampleSnbt = "";
		config.spoofTargetSnbt = new ArrayList<>();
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

		List<ItemStack> bound = targets();

		if (bound.isEmpty()) {
			return;
		}

		for (int i = 0; i < client.player.getInventory().size(); i++) {
			applyIfWrong(client, template, bound, client.player.getInventory().getStack(i));
		}

		applyIfWrong(client, template, bound, client.player.currentScreenHandler.getCursorStack());
	}

	/**
	 * The client wipes locally applied components whenever the server resends
	 * the stack (moves, pickups, drops, screen clicks), so every tick we put
	 * the remembered components back — but only on stacks bound by the user
	 * (they matched a recorded target state). While a stack is being dragged
	 * it lives in the screen handler cursor, not the inventory, so cover that
	 * too.
	 */
	private static void applyIfWrong(MinecraftClient client, ItemStack template, List<ItemStack> bound, ItemStack stack) {
		if (stack == null || stack.isEmpty()
			|| ItemStack.areItemsAndComponentsEqual(stack, template)) {
			return;
		}

		for (ItemStack target : bound) {
			if (stack.getItem() == target.getItem()
				&& ItemStack.areItemsAndComponentsEqual(stack, target)) {
				try {
					stack.applyComponentsFrom(template.getComponents());
				} catch (Exception e) {
					ElinotpohueLogger.LOGGER.warn("Failed to re-apply spoof components to {}", stack.getItem(), e);
				}

				return;
			}
		}
	}

	/** Allows the sample and targets to be re-parsed after (re)joining a world. */
	public static void onWorldJoin() {
		restored = false;
		targetsRestored = false;
	}

	public static int targetCount() {
		return targets().size();
	}

	private static List<ItemStack> targets() {
		if (targets != null && targetsRestored) {
			return targets;
		}

		targetsRestored = true;
		targets = new ArrayList<>();

		ModConfig config = ModConfig.get();

		if (config.spoofTargetSnbt == null) {
			return targets;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client == null || client.world == null) {
			return targets;
		}

		DynamicRegistryManager registryManager = client.world.getRegistryManager();

		for (String snbt : config.spoofTargetSnbt) {
			if (snbt == null || snbt.isBlank()) {
				continue;
			}

			try {
				DataResult<ItemStack> parsed = ItemStack.CODEC.parse(
					registryManager.getOps(NbtOps.INSTANCE), StringNbtReader.readCompound(snbt));
				ItemStack stack = parsed.getOrThrow();

				if (!stack.isEmpty()) {
					targets.add(stack);
				}
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Failed to restore spoof target", e);
			}
		}

		return targets;
	}

	private static void rememberTarget(MinecraftClient client, ItemStack plainStack) {
		List<ItemStack> bound = targets();
		String snbt = encode(client, plainStack);

		if (snbt == null) {
			return;
		}

		ModConfig config = ModConfig.get();

		if (config.spoofTargetSnbt == null) {
			config.spoofTargetSnbt = new ArrayList<>();
		}

		if (config.spoofTargetSnbt.contains(snbt)) {
			return;
		}

		if (bound.size() < MAX_TARGETS) {
			config.spoofTargetSnbt.add(snbt);
			targets.add(plainStack.copy());
			config.save();
		}
	}

	private static String encode(MinecraftClient client, ItemStack stack) {
		if (client == null || client.world == null) {
			return null;
		}

		try {
			DynamicRegistryManager registryManager = client.world.getRegistryManager();
			DataResult<NbtCompound> encoded = ItemStack.CODEC.encodeStart(
				registryManager.getOps(NbtOps.INSTANCE), stack.copy())
				.map(element -> element instanceof NbtCompound compound ? compound : new NbtCompound());

			return encoded.getOrThrow().toString();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to encode spoof stack", e);
			return null;
		}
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
