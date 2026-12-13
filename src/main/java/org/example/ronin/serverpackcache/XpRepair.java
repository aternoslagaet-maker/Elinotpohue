package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

public final class XpRepair {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int THROW_INTERVAL_TICKS = 10;
	private static final int MIN_DAMAGE_TO_THROW = 6;

	private static int cooldown;
	private static boolean wasPressed;
	private static boolean announcedEmpty;
	private static boolean announcedDone;

	private XpRepair() {
	}

	public static void tick(MinecraftClient client, boolean pressed) {
		if (pressed && !wasPressed) {
			announcedEmpty = false;
			announcedDone = false;
			cooldown = 0;
		}

		wasPressed = pressed;

		if (!pressed || client.player == null || client.interactionManager == null) {
			return;
		}

		if (cooldown > 0) {
			cooldown--;
			return;
		}

		int damage = armorDamage(client.player);

		if (damage <= 0) {
			if (!announcedDone) {
				announcedDone = true;
				client.player.sendMessage(Text.literal("Починка: броня целая, пузырьки не нужны."), true);
			}

			return;
		}

		if (damage < MIN_DAMAGE_TO_THROW) {
			if (!announcedDone) {
				announcedDone = true;
				client.player.sendMessage(Text.literal("Починка: почти готово, остановился, чтобы не перелить XP."), true);
			}

			return;
		}

		PlayerInventory inventory = client.player.getInventory();
		int bottleSlot = -1;

		for (int i = 0; i < 9; i++) {
			if (inventory.getStack(i).isOf(Items.EXPERIENCE_BOTTLE)) {
				bottleSlot = i;
				break;
			}
		}

		if (bottleSlot < 0) {
			if (!announcedEmpty) {
				announcedEmpty = true;
				client.player.sendMessage(Text.literal("Починка: в хотбаре нет пузырьков опыта."), true);
			}

			return;
		}

		if (inventory.getSelectedSlot() != bottleSlot) {
			inventory.setSelectedSlot(bottleSlot);
			cooldown = 2;
			return;
		}

		client.interactionManager.interactItem(client.player, Hand.MAIN_HAND);
		client.player.swingHand(Hand.MAIN_HAND);
		cooldown = THROW_INTERVAL_TICKS;
	}

	private static int armorDamage(net.minecraft.entity.player.PlayerEntity player) {
		int damage = 0;

		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = player.getEquippedStack(slot);

			if (!stack.isEmpty() && stack.isDamageable() && stack.getDamage() > 0 && hasMending(stack)) {
				damage += stack.getDamage();
			}
		}

		return damage;
	}

	private static boolean hasMending(ItemStack stack) {
		ItemEnchantmentsComponent enchantments = stack.get(DataComponentTypes.ENCHANTMENTS);

		if (enchantments == null) {
			return false;
		}

		return enchantments.getEnchantmentEntries().stream()
			.anyMatch(entry -> entry.getKey().matchesKey(Enchantments.MENDING) && entry.getValue() > 0);
	}
}
