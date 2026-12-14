package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;

public class SizeScreen extends Screen {
	private static final double[] STEPS = {0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0};

	private final Screen parent;

	public SizeScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Размеры предметов"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int row = 50;
		int y = row;

		y = addCycler(y, "В руке — все предметы", () -> (float) ModConfig.get().heldScaleItems,
			value -> ModConfig.get().heldScaleItems = value);
		y = addCycler(y, "В руке — оружие", () -> (float) ModConfig.get().heldScaleWeapons,
			value -> ModConfig.get().heldScaleWeapons = value);
		y = addCycler(y, "В руке — блоки", () -> (float) ModConfig.get().heldScaleBlocks,
			value -> ModConfig.get().heldScaleBlocks = value);
		y = addCycler(y, "На земле — блоки", () -> (float) ModConfig.get().droppedScaleBlocks,
			value -> ModConfig.get().droppedScaleBlocks = value);
		y = addCycler(y, "На земле — оружие/инструменты", () -> (float) ModConfig.get().droppedScaleWeapons,
			value -> ModConfig.get().droppedScaleWeapons = value);
		y = addCycler(y, "На земле — прочее", () -> (float) ModConfig.get().droppedScaleItems,
			value -> ModConfig.get().droppedScaleItems = value);

		addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), button -> close())
			.dimensions(width / 2 - 40, y + 16, 80, 20).build());
	}

	private interface Getter {
		float get();
	}

	private interface Setter {
		void set(double value);
	}

	private int addCycler(int y, String label, Getter getter, Setter setter) {
		int labelWidth = Math.min(190, width / 2 - 60);
		addDrawableChild(ButtonWidget.builder(Text.literal(label), button -> {
		}).dimensions(20, y, labelWidth, 20).build());

		ButtonWidget valueButton = ButtonWidget.builder(valueLabel(getter.get()), button -> {
			ModConfig config = ModConfig.get();
			double current = nearestStep(getter.get());
			double next = STEPS[(java.util.Arrays.binarySearch(STEPS, current) + 1 + STEPS.length) % STEPS.length];
			setter.set(next);
			config.save();
			button.setMessage(valueLabel((float) next));
		}).dimensions(20 + labelWidth + 8, y, 80, 20).build();

		addDrawableChild(valueButton);
		return y + 26;
	}

	private Text valueLabel(float value) {
		return Text.literal(String.format("x %.2f", value));
	}

	private double nearestStep(float value) {
		double best = STEPS[0];

		for (double step : STEPS) {
			if (Math.abs(step - value) < Math.abs(best - value)) {
				best = step;
			}
		}

		return best;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Elinotpohue — Размеры предметов", width / 2, 15, UiHelper.HEADER_COLOR);
		context.drawTextWithShadow(textRenderer, "Точный размер одного предмета: config/elinotpohue.json →", 20, 30, UiHelper.DIM_TEXT_COLOR);
		context.drawTextWithShadow(textRenderer, "heldItemScales / droppedItemScales, пример: \"minecraft:diamond_sword\": 2.0", 20, 40, UiHelper.DIM_TEXT_COLOR);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
