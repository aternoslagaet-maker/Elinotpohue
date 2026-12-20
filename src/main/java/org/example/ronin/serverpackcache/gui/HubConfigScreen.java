package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;

/**
 * Live editor for the legs hub: position, scale, background and cell opacity.
 * The hub is rendered behind the screen (HudRenderCallback keeps drawing), so
 * moving a slider updates it immediately.
 */
public class HubConfigScreen extends Screen {
	private final Screen parent;

	public HubConfigScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Хаб лег"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int y = 40;
		int left = 40;
		int sliderWidth = Math.min(360, width - 80);

		addDrawableChild(new SliderWidget(left, y, sliderWidth, 18,
			Text.literal("Позиция X: " + ModConfig.get().hubX), clamp01(ModConfig.get().hubX / 600.0)) {
			@Override
			protected void updateMessage() {
				setMessage(Text.literal("Позиция X: " + ModConfig.get().hubX));
			}

			@Override
			protected void applyValue() {
				ModConfig.get().hubX = (int) Math.round(value * 600.0);
				save();
			}
		});
		y += 24;

		addDrawableChild(new SliderWidget(left, y, sliderWidth, 18,
			Text.literal("Позиция Y: " + ModConfig.get().hubY), clamp01(ModConfig.get().hubY / 400.0)) {
			@Override
			protected void updateMessage() {
				setMessage(Text.literal("Позиция Y: " + ModConfig.get().hubY));
			}

			@Override
			protected void applyValue() {
				ModConfig.get().hubY = (int) Math.round(value * 400.0);
				save();
			}
		});
		y += 24;

		addDrawableChild(new SliderWidget(left, y, sliderWidth, 18,
			Text.literal("Размер: x" + String.format("%.2f", ModConfig.get().hubScale)),
			clamp01((ModConfig.get().hubScale - 0.5) / 2.0)) {
			@Override
			protected void updateMessage() {
				setMessage(Text.literal("Размер: x" + String.format("%.2f", ModConfig.get().hubScale)));
			}

			@Override
			protected void applyValue() {
				ModConfig.get().hubScale = 0.5 + value * 2.0;
				save();
			}
		});
		y += 24;

		addDrawableChild(new SliderWidget(left, y, sliderWidth, 18,
			Text.literal("Прозрачность фона: " + percent(ModConfig.get().hubBgAlpha)),
			clamp01(ModConfig.get().hubBgAlpha)) {
			@Override
			protected void updateMessage() {
				setMessage(Text.literal("Прозрачность фона: " + percent(ModConfig.get().hubBgAlpha)));
			}

			@Override
			protected void applyValue() {
				ModConfig.get().hubBgAlpha = value;
				save();
			}
		});
		y += 24;

		addDrawableChild(new SliderWidget(left, y, sliderWidth, 18,
			Text.literal("Прозрачность ячеек: " + percent(ModConfig.get().hubCellAlpha)),
			clamp01(ModConfig.get().hubCellAlpha)) {
			@Override
			protected void updateMessage() {
				setMessage(Text.literal("Прозрачность ячеек: " + percent(ModConfig.get().hubCellAlpha)));
			}

			@Override
			protected void applyValue() {
				ModConfig.get().hubCellAlpha = value;
				save();
			}
		});
		y += 30;

		addDrawableChild(new SodiumButton(left, y, 140, 20, Text.literal("Сбросить"), button -> {
			ModConfig config = ModConfig.get();
			config.hubX = 4;
			config.hubY = 70;
			config.hubScale = 1.0;
			config.hubBgAlpha = 0.55;
			config.hubCellAlpha = 0.55;
			save();
			rebuild();
		}));

		addDrawableChild(new SodiumButton(left + 150, y, 140, 20, Text.literal("Готово"), button -> close()));
	}

	private void save() {
		ModConfig.get().save();
	}

	private void rebuild() {
		clearChildren();
		init();
	}

	private static double clamp01(double v) {
		return Math.max(0.0, Math.min(1.0, v));
	}

	private static String percent(double v) {
		return (int) Math.round(v * 100.0) + "%";
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Хаб лег — виден за этим окном, двигай ползунки", width / 2, 20, UiHelper.HEADER_COLOR);
	}

	@Override
	public void close() {
		ModConfig.get().save();
		client.setScreen(parent);
	}
}
