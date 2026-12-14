package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public final class PvpPredictorHud {
	private PvpPredictorHud() {
	}

	public static void render(DrawContext context) {
		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || !PvpPredictor.isActive()) {
			return;
		}

		String target = PvpPredictor.getTargetPlayer();
		String label = "PvP-прогноз: " + (target.isBlank() ? "ожидание данных" : target)
			+ " (" + PvpPredictor.getTicksSinceStart() / 20 + " с)";
		context.fill(4, 4, 6 + client.textRenderer.getWidth(label), 16, 0x88000000);
		context.drawTextWithShadow(client.textRenderer, label, 6, 6, 0xFF7FE8FF);
	}
}
