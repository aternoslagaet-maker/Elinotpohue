package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * "Прогноз брони": when the crosshair is on a player, a small panel shows
 * their armor pieces with remaining durability and the summed armor value.
 */
public final class ArmorPreviewHud {
	private static final EquipmentSlot[] ARMOR = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	private ArmorPreviewHud() {
	}

	public static void render(DrawContext context, int screenWidth, int screenHeight) {
		ModConfig config = ModConfig.get();

		if (!config.armorPreviewEnabled) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.targetedEntity == null
			|| !(client.targetedEntity instanceof PlayerEntity target)) {
			return;
		}

		var textRenderer = client.textRenderer;
		int totalArmor = target.getArmor();
		int x = screenWidth / 2 + 40;
		int y = screenHeight / 2 - 20;

		context.fill(x - 4, y - 4, x + 108, y + 14 + ARMOR.length * 12, 0x90000000);
		context.drawTextWithShadow(textRenderer, "Броня: " + totalArmor, x, y, 0xFF55FFFF);

		int row = y + 14;

		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = target.getEquippedStack(slot);

			if (stack.isEmpty()) {
				context.drawTextWithShadow(textRenderer, "— пусто —", x, row, 0xFF707078);
			} else {
				int max = stack.getOrDefault(DataComponentTypes.MAX_DAMAGE, 0);
				int damage = stack.getOrDefault(DataComponentTypes.DAMAGE, 0);
				String line = stack.getName().getString();

				if (max > 0) {
					int percent = Math.max(0, Math.round((max - damage) * 100.0F / max));
					int color = percent > 60 ? 0xFF55FF55 : percent > 25 ? 0xFFFFFF55 : 0xFFFF5555;
					line = line + " " + percent + "%";
					context.drawTextWithShadow(textRenderer, line, x, row, color);
				} else {
					context.drawTextWithShadow(textRenderer, line, x, row, 0xFFE0E0E0);
				}
			}

			row += 12;
		}

		float health = target.getHealth();
		context.drawTextWithShadow(textRenderer,
			Text.literal(String.format("❤ %.1f/20", health)), x, row + 2, 0xFFFF6666);
	}
}
