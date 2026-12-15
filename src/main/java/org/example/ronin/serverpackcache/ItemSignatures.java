package org.example.ronin.serverpackcache;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Stable fingerprint of a stack that distinguishes a custom item from a plain
 * one sharing the same item ID: custom data (NBT), custom model data, display
 * name, item name, lore and enchantments. Volatile data (count, damage) is
 * deliberately left out so a picked-up copy still matches a dropped one.
 */
public final class ItemSignatures {
	private ItemSignatures() {
	}

	/**
	 * Fingerprint without custom data: survives servers that stamp unique
	 * instance UUIDs into CUSTOM_DATA, while still separating custom items
	 * from vanilla ones via model data, names, lore and enchantments.
	 */
	public static String shortFingerprint(ItemStack stack) {
		return fingerprint(stack, false);
	}

	public static String fingerprint(ItemStack stack) {
		return fingerprint(stack, true);
	}

	private static String fingerprint(ItemStack stack, boolean includeCustomData) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}

		StringBuilder sb = new StringBuilder(Registries.ITEM.getId(stack.getItem()).toString());

		NbtComponent customData = includeCustomData ? stack.get(DataComponentTypes.CUSTOM_DATA) : null;

		if (customData != null) {
			sb.append("|cd:").append(customData);
		}

		CustomModelDataComponent cmd = stack.get(DataComponentTypes.CUSTOM_MODEL_DATA);

		if (cmd != null) {
			sb.append("|cmd:").append(cmd);
		}

		Text customName = stack.get(DataComponentTypes.CUSTOM_NAME);

		if (customName != null) {
			sb.append("|cn:").append(customName.getString());
		}

		Text itemName = stack.get(DataComponentTypes.ITEM_NAME);

		if (itemName != null) {
			sb.append("|in:").append(itemName.getString());
		}

		LoreComponent lore = stack.get(DataComponentTypes.LORE);

		if (lore != null && !lore.lines().isEmpty()) {
			sb.append("|lore:");

			for (Text line : lore.lines()) {
				sb.append(line.getString()).append("/");
			}
		}

		ItemEnchantmentsComponent enchantments = stack.get(DataComponentTypes.ENCHANTMENTS);

		if (enchantments != null && !enchantments.getEnchantments().isEmpty()) {
			List<String> parts = new ArrayList<>();

			for (var entry : enchantments.getEnchantments()) {
				parts.add(entry.getIdAsString() + ":" + enchantments.getLevel(entry));
			}

			parts.sort(Comparator.naturalOrder());
			sb.append("|ench:").append(String.join(",", parts));
		}

		return sb.toString();
	}

	public static String shortLabel(ItemStack stack) {
		return stack.getName().getString();
	}
}
