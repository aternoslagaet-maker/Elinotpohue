package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class XpRepair {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		private static final int MIN_DAMAGE_TO_THROW = 6;
	private static final float MIN_DOWNWARD_PITCH = 10.0F;
	private static final double WALL_DISTANCE = 1.0;

	private static final int CLICKS_PER_SECOND = 20;
	private static final int TICKS_PER_SECOND = 20;

	private static final int AVG_BOTTLE_DURABILITY = 14;

	private static int cooldown;
	private static int throwAccumulator;
	private static int pendingRepair;
	private static int lastDamage;
	private static boolean active;

	private XpRepair() {
	}

	public static void tick(MinecraftClient client, int pressCount) {
		if (org.example.ronin.serverpackcache.Stealth.active()) {
			if (active) {
				setActive(client, false);
			}

			return;
		}

		for (int i = 0; i < pressCount; i++) {
			setActive(client, !active);
		}

		if (!active || client.player == null || client.interactionManager == null) {
			return;
		}

		if (cooldown > 0) {
			cooldown--;
			return;
		}

		PlayerEntity player = client.player;

		if (player.getPitch() < MIN_DOWNWARD_PITCH) {
			setActive(client, false);
			client.player.sendMessage(Text.literal("Починка остановлена: смотри вниз, чтобы пузырьки падали на тебя."), true);
			return;
		}

		if (hasWallAhead(player)) {
			setActive(client, false);
			client.player.sendMessage(Text.literal("Починка остановлена: стена слишком близко, пузырьки потратятся зря."), true);
			return;
		}

		int damage = armorDamage(player);

		if (damage < lastDamage) {
			pendingRepair = Math.max(0, pendingRepair - (lastDamage - damage));
		}

		lastDamage = damage;

		if (damage <= 0) {
			setActive(client, false);
			client.player.sendMessage(Text.literal("Починка: броня целая, готово."), true);
			return;
		}

		if (damage < MIN_DAMAGE_TO_THROW) {
			setActive(client, false);
			client.player.sendMessage(Text.literal("Починка: почти готово, остановился, чтобы не перелить XP."), true);
			return;
		}

		if (damage <= pendingRepair) {
			setActive(client, false);
			client.player.sendMessage(Text.literal("Починка: доливаю то, что в полёте — хватит."), true);
			return;
		}

		PlayerInventory inventory = player.getInventory();
		int bottleSlot = -1;

		for (int i = 0; i < 9; i++) {
			if (inventory.getStack(i).isOf(Items.EXPERIENCE_BOTTLE)) {
				bottleSlot = i;
				break;
			}
		}

		if (bottleSlot < 0) {
			setActive(client, false);
			client.player.sendMessage(Text.literal("Починка: в хотбаре нет пузырьков опыта."), true);
			return;
		}

		if (inventory.getSelectedSlot() != bottleSlot) {
			inventory.setSelectedSlot(bottleSlot);
			client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(bottleSlot));
			cooldown = 2;
			return;
		}

		throwAccumulator += CLICKS_PER_SECOND;

		if (throwAccumulator < TICKS_PER_SECOND) {
			return;
		}

		throwAccumulator -= TICKS_PER_SECOND;
		pendingRepair += AVG_BOTTLE_DURABILITY;
		client.interactionManager.interactItem(player, Hand.MAIN_HAND);
		player.swingHand(Hand.MAIN_HAND);
	}

	private static void setActive(MinecraftClient client, boolean value) {
		if (active == value) {
			return;
		}

		active = value;
		cooldown = 0;
		throwAccumulator = 0;
		pendingRepair = 0;
		lastDamage = client.player != null ? armorDamage(client.player) : 0;

		if (value && client.player != null) {
			client.player.sendMessage(Text.literal("Авто-починка запущена: кидаю пузырьки, пока броня не починена."), true);
		}
	}

	private static boolean hasWallAhead(PlayerEntity player) {
		Vec3d eye = player.getEyePos();
		Vec3d horizontal = Vec3d.fromPolar(0.0F, player.getYaw());
		Vec3d end = eye.add(horizontal.multiply(WALL_DISTANCE));
		BlockHitResult hit = player.getEntityWorld().raycast(new RaycastContext(
			eye, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player
		));
		return hit.getType() == HitResult.Type.BLOCK;
	}

	private static int armorDamage(PlayerEntity player) {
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
