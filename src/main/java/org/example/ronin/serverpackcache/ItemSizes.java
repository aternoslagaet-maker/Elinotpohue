package org.example.ronin.serverpackcache;

import net.minecraft.block.Block;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

public final class ItemSizes {
	private static final Map<ItemEntityRenderState, Float> droppedScales = new WeakHashMap<>();

	private ItemSizes() {
	}

	public static void capture(net.minecraft.entity.ItemEntity entity, ItemEntityRenderState state) {
		droppedScales.put(state, (float) droppedScale(entity.getStack()));
	}

	public static float droppedScaleOf(ItemEntityRenderState state) {
		Float scale = droppedScales.get(state);
		return scale != null ? scale : 1.0F;
	}

	public static double droppedScale(ItemStack stack) {
		ModConfig config = ModConfig.get();

		if (org.example.ronin.serverpackcache.Stealth.active()) {
			return 1.0;
		}

		Double individual = lookup(stack, config.droppedItemScales);

		if (individual != null) {
			return individual;
		}

		if (stack.getItem() instanceof BlockItem) {
			return config.droppedScaleBlocks;
		}

		if (isWeaponOrTool(stack)) {
			return config.droppedScaleWeapons;
		}

		return config.droppedScaleItems;
	}

	public static float heldScale(ItemStack stack, boolean mainHand) {
		if (stack.isEmpty() || org.example.ronin.serverpackcache.Stealth.active()) {
			return 1.0F;
		}

		ModConfig config = ModConfig.get();
		Double individual = lookup(stack, config.heldItemScales, mainHand);

		if (individual != null) {
			return individual.floatValue();
		}

		if (isWeaponOrTool(stack)) {
			return (float) config.heldScaleWeapons;
		}

		if (stack.getItem() instanceof BlockItem) {
			return (float) config.heldScaleBlocks;
		}

		return (float) config.heldScaleItems;
	}

	private static boolean isWeaponOrTool(ItemStack stack) {
		return stack.contains(DataComponentTypes.WEAPON) || stack.contains(DataComponentTypes.TOOL);
	}

	private static Double lookup(ItemStack stack, Map<String, Double> overrides) {
		return lookup(stack, overrides, true);
	}

	/**
	 * Keys prefixed with "R|" apply only to the main hand, "L|" only to the
	 * off-hand; plain keys apply to the main hand only, so a size picked for
	 * the right hand never leaks to the left one. Hand-specific entries win first.
	 */
	private static Double lookup(ItemStack stack, Map<String, Double> overrides, boolean mainHand) {
		if (overrides == null || overrides.isEmpty()) {
			return null;
		}

		String key = matchingKey(stack, overrides.keySet(), mainHand);
		return key != null ? overrides.get(key) : null;
	}

	/**
	 * Resolves the most specific matching key for this stack among the given
	 * keys: hand-prefixed full/short fingerprints first, then (main hand only)
	 * plain fingerprints, item id and substring patterns.
	 */
	public static String matchingKey(ItemStack stack, java.util.Set<String> keys, boolean mainHand) {
		if (keys == null || keys.isEmpty()) {
			return null;
		}

		String full = ItemSignatures.fingerprint(stack);
		String shortKey = ItemSignatures.shortFingerprint(stack);
		String handPrefix = mainHand ? "R|" : "L|";

		if (keys.contains(handPrefix + full)) {
			return handPrefix + full;
		}

		if (keys.contains(handPrefix + shortKey)) {
			return handPrefix + shortKey;
		}

		if (!mainHand) {
			return null;
		}

		if (keys.contains(full)) {
			return full;
		}

		if (keys.contains(shortKey)) {
			return shortKey;
		}

		Identifier id = Registries.ITEM.getId(stack.getItem());
		String itemId = id.toString();

		if (keys.contains(itemId)) {
			return itemId;
		}

		for (String pattern : keys) {
			if (pattern.contains("|")) {
				continue;
			}

			if (itemId.contains(pattern.toLowerCase(Locale.ROOT))) {
				return pattern;
			}
		}

		return null;
	}

	/**
	 * Per-item hand offset [x, y, z] in first person, only for the matching hand.
	 */
	public static double[] heldOffset(ItemStack stack, boolean mainHand) {
		if (stack.isEmpty() || org.example.ronin.serverpackcache.Stealth.active()) {
			return null;
		}

		ModConfig config = ModConfig.get();
		Map<String, java.util.List<Double>> offsets = config.heldItemOffsets;

		if (offsets == null || offsets.isEmpty()) {
			return null;
		}

		String key = matchingKey(stack, offsets.keySet(), mainHand);

		if (key == null) {
			return null;
		}

		java.util.List<Double> value = offsets.get(key);

		if (value == null || value.size() < 2) {
			return null;
		}

		return new double[]{value.get(0), value.get(1), value.size() > 2 ? value.get(2) : 0.0};
	}
}
