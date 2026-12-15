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
			y += 14;
		}
	}
}
