package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.DebugHud;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Locale;

@Mixin(DebugHud.class)
public class DebugHudMixin {
	@Inject(method = "drawText", at = @At("HEAD"))
	private void elinotpohue$highlightTrialLines(DrawContext context, List<String> text, boolean left, CallbackInfo ci) {
		var textRenderer = MinecraftClient.getInstance().textRenderer;

		for (int j = 0; j < text.size(); j++) {
			String line = text.get(j);

			if (line == null || line.isEmpty()) {
				continue;
			}

			String lower = line.toLowerCase(Locale.ROOT);

			if (lower.contains("trial") || line.contains("спавн")) {
				int lineWidth = textRenderer.getWidth(line);
				int x = left ? 2 : context.getScaledWindowWidth() - 2 - lineWidth;
				int y = 2 + 9 * j;
				context.fill(x - 1, y - 1, x + lineWidth + 1, y + 8, 0x90FF9C15);
			}
		}
	}
}
