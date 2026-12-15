package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.Markers;
import org.example.ronin.serverpackcache.ModConfig;

import java.util.List;

public class MarkersScreen extends Screen {
	private static final int LIST_Y = 62;
	private static final int ROW_HEIGHT = 22;

	private final Screen parent;
	private TextFieldWidget textField;
	private int scrollOffset = 0;

	public MarkersScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Мои метки"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		textField = addDrawableChild(new TextFieldWidget(textRenderer, 20, 32, 200, 18, Text.literal("название")));
		textField.setMaxLength(48);

		addDrawableChild(new SodiumButton(226, 31, 150, 20, Text.literal("Метка здесь"), button -> {
			if (textField != null) {
				Markers.addHere(MinecraftClient.getInstance(), textField.getText());
				rebuild();
			}
		}));

		addDrawableChild(new SodiumButton(382, 31, 120, 20, Text.literal("Очистить всё"), button -> {
			Markers.list().clear();
			ModConfig.get().save();
			rebuild();
		}));
	}

	private void rebuild() {
		if (client != null) {
			client.setScreen(new MarkersScreen(parent));
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);
		context.drawTextWithShadow(textRenderer,
			"Метки видны только тебе: список в HUD с дистанцией. Бинд «Свои метки: поставить» ставит метку в твоей позиции.",
			20, 54, UiHelper.SODIUM_DIM);

		List<ModConfig.MarkerEntry> markers = Markers.list();
		int y = LIST_Y;
		int index = 0;

		for (ModConfig.MarkerEntry marker : markers) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			boolean hovered = UiHelper.inRect(mouseX, mouseY, 20, y, width - 40, ROW_HEIGHT - 2);
			context.fill(20, y, width - 20, y + ROW_HEIGHT - 2, hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW);
			context.drawTextWithShadow(textRenderer, "◆ " + marker.text, 28, y + 5, 0xFFFFCC55);
			String shortDim = marker.dimension.contains(":") ? marker.dimension.substring(marker.dimension.indexOf(':') + 1) : marker.dimension;
			context.drawTextWithShadow(textRenderer,
				String.format("%s  %d / %d / %d", shortDim, (int) marker.x, (int) marker.y, (int) marker.z),
				28 + textRenderer.getWidth("◆ " + marker.text) + 12, y + 5, UiHelper.SODIUM_DIM);
			context.drawTextWithShadow(textRenderer, "✕", width - 36, y + 5, 0xFFFF6666);
			y += ROW_HEIGHT;
		}

		if (markers.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Меток нет. Впиши название и жми «Метка здесь».", 20, LIST_Y + 6, UiHelper.SODIUM_DIM);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		double mouseX = click.x();
		double mouseY = click.y();
		List<ModConfig.MarkerEntry> markers = Markers.list();
		int y = LIST_Y;
		int index = 0;

		for (ModConfig.MarkerEntry marker : markers) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			if (UiHelper.inRect(mouseX, mouseY, width - 44, y, 24, ROW_HEIGHT - 2)) {
				Markers.remove(index);
				rebuild();
				return true;
			}

			y += ROW_HEIGHT;
			index++;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int max = Math.max(0, Markers.list().size() - 8);
		scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) Math.signum(vertical)));
		return true;
	}

	@Override
	public void close() {
		if (client != null) {
			client.setScreen(parent);
		}
	}
}
