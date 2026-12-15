package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public final class LegsHud {
	private LegsHud() {
	}

	public static void render(DrawContext context, int startY) {
		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.options.hudHidden) {
			return;
		}

		java.util.List<String> pinned = ModConfig.get().pinnedLegs;

		if (pinned == null || pinned.isEmpty()) {
			return;
		}

		int y = startY;

		for (String name : pinned) {
			String label = "Лег: " + name;
			context.fill(4, y, 6 + client.textRenderer.getWidth(label), y + 12, 0x88000000);
			context.drawTextWithShadow(client.textRenderer, label, 6, y + 2, 0xFFFFD37F);
			y += 13;

			String craft = LegsCrafts.craftFor(name);

			if (!craft.isEmpty()) {
				context.fill(4, y, 6 + client.textRenderer.getWidth(craft), y + 11, 0x66000000);
				context.drawTextWithShadow(client.textRenderer, craft, 6, y + 2, 0xFFB0B0B0);
				y += 12;
			} else {
				String hint = "крафт: впиши в leg_crafts.json";
				context.fill(4, y, 6 + client.textRenderer.getWidth(hint), y + 11, 0x66000000);
				context.drawTextWithShadow(client.textRenderer, hint, 6, y + 2, 0xFF707070);
				y += 12;
			}

			y += 2;
		}
	}
}
