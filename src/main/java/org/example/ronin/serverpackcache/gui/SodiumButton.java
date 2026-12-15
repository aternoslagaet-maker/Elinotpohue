package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;

/**
 * Sodium-style flat button: dark row, no vanilla sprite, light text that
 * turns accent-blue on hover.
 */
public class SodiumButton extends ClickableWidget {
	public interface Action {
		void onPress(SodiumButton button);
	}

	private final Action action;

	public SodiumButton(int x, int y, int width, int height, net.minecraft.text.Text message, Action action) {
		super(x, y, width, height, message);
		this.action = action;
	}

	@Override
	protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
		int background = hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW;
		context.fill(getX(), getY(), getX() + width, getY() + height, background);

		if (hovered) {
			context.fill(getX(), getY() + height - 1, getX() + width, getY() + height, UiHelper.SODIUM_ACCENT);
		}

		int color = !active ? 0xFF55555C : hovered ? UiHelper.SODIUM_ACCENT : UiHelper.SODIUM_TEXT;
		var textRenderer = MinecraftClient.getInstance().textRenderer;
		context.drawCenteredTextWithShadow(textRenderer, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, color);
	}

	@Override
	public void onClick(net.minecraft.client.gui.Click click, boolean doubled) {
		if (this.active && this.visible && action != null) {
			playDownSound(MinecraftClient.getInstance().getSoundManager());
			action.onPress(this);
		}
	}

	@Override
	protected void appendClickableNarrations(net.minecraft.client.gui.screen.narration.NarrationMessageBuilder builder) {
		appendDefaultNarrations(builder);
	}
}
