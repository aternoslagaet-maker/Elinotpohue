package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

public final class ItemGlowSelect {
	private ItemGlowSelect() {
	}

	/**
	 * Adds the item under the crosshair to the highlighted list; falls back to
	 * the main-hand item. The captured fingerprint covers custom data, model
	 * data, names, lore and enchantments, so a custom item sharing its ID with
	 * the vanilla one still matches only itself.
	 */
	public static void pick(MinecraftClient client) {
		if (org.example.ronin.serverpackcache.Stealth.active()) {
			return;
		}

		if (client.player == null || client.world == null) {
			return;
		}

		ItemStack stack = null;
		String source = "в руке";

		if (client.crosshairTarget != null
			&& client.crosshairTarget.getType() == HitResult.Type.ENTITY
			&& client.crosshairTarget instanceof EntityHitResult hit
			&& hit.getEntity() instanceof ItemEntity item) {
			stack = item.getStack();
			source = "под прицелом";
		}

		if (stack == null || stack.isEmpty()) {
			stack = client.player.getMainHandStack();
		}

		if (stack == null || stack.isEmpty()) {
			client.player.sendMessage(Text.literal("§7Нет предмета: смотри на лежачий предмет или возьми его в руку."), true);
			return;
		}

		var config = ModConfig.get();
		String fingerprint = ItemSignatures.fingerprint(stack);

		if (config.droppedGlowSignatures.contains(fingerprint)) {
			client.player.sendMessage(Text.literal("§e" + ItemSignatures.shortLabel(stack) + "§7 уже подсвечивается."), true);
			return;
		}

		config.droppedGlowSignatures.add(fingerprint);
		config.save();

		client.player.sendMessage(Text.literal(
			"§aПодсвечиваю: §f" + ItemSignatures.shortLabel(stack)
				+ " §7(" + source + ", всего " + config.droppedGlowSignatures.size() + ")"
		), true);
	}

	public static void clear(MinecraftClient client) {
		var config = ModConfig.get();

		if (config.droppedGlowSignatures.isEmpty()) {
			client.player.sendMessage(Text.literal("§7Список подсветки и так пуст."), true);
			return;
		}

		int count = config.droppedGlowSignatures.size();
		config.droppedGlowSignatures.clear();
		config.save();

		if (client.player != null) {
			client.player.sendMessage(Text.literal("§7Убрал из подсветки предметов: " + count), true);
		}
	}

	public static void toggleAll(MinecraftClient client) {
		if (client.player == null) {
			return;
		}

		var config = ModConfig.get();
		config.droppedGlowAll = !config.droppedGlowAll;
		config.save();

		client.player.sendMessage(Text.literal(
			config.droppedGlowAll
				? "§aПодсветка ВСЕХ предметов включена."
				: "§7Подсветка всех предметов выключена."
		), true);
	}
}
