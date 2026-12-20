package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;

public class BindsScreen extends Screen {
	private static final int ROWS_TOP = 40;
	private static final int ROW_HEIGHT = 24;

	private final Screen parent;
	private final String[] labels = new String[10];
	private TextFieldWidget[] commandFields;
	private TextFieldWidget[] markerFields;

	public BindsScreen(Screen parent) {
		super(Text.literal("Бинды команд и меток"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ModConfig config = ModConfig.get();
		commandFields = new TextFieldWidget[config.commandBinds.length];
		markerFields = new TextFieldWidget[config.markerBinds.length];
		int fieldWidth = Math.min(320, width / 2 - 30);

		for (int i = 0; i < commandFields.length; i++) {
			int y = ROWS_TOP + i * ROW_HEIGHT;
			labels[i] = "Команда " + (i + 1) + ":";
			commandFields[i] = makeField(config.commandBinds[i], width / 2, y, fieldWidth);
			final int index = i;
			commandFields[i].setChangedListener(value -> {
				config.commandBinds[index] = value;
				config.save();
			});
		}

		int markerTop = ROWS_TOP + commandFields.length * ROW_HEIGHT + 8;

		for (int i = 0; i < markerFields.length; i++) {
			int y = markerTop + i * ROW_HEIGHT;
			labels[commandFields.length + i] = i == 0 ? "Метка 1 (СКМ):" : "Метка " + (i + 1) + ":";
			markerFields[i] = makeField(config.markerBinds[i], width / 2, y, fieldWidth);
			final int index = i;
			markerFields[i].setChangedListener(value -> {
				config.markerBinds[index] = value;
				config.save();
			});
		}

		addDrawableChild(new SodiumButton(width / 2 - 40, height - 30, 80, 20, Text.literal("Готово"), button -> close()));
	}

	private TextFieldWidget makeField(String value, int x, int y, int fieldWidth) {
		TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, fieldWidth, 18, Text.literal(""));
		field.setMaxLength(256);
		field.setText(value == null ? "" : value);
		addDrawableChild(field);
		return field;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawTextWithShadow(textRenderer, "Впиши команду (без /); клавиши — в Управлении игры", 20, 14, UiHelper.HEADER_COLOR);
		super.render(context, mouseX, mouseY, delta);

		int markerTop = ROWS_TOP + commandFields.length * ROW_HEIGHT + 8;

		for (int i = 0; i < commandFields.length; i++) {
			context.drawTextWithShadow(textRenderer, labels[i], 20, ROWS_TOP + i * ROW_HEIGHT + 5, UiHelper.TEXT_COLOR);
		}

		for (int i = 0; i < markerFields.length; i++) {
			context.drawTextWithShadow(textRenderer, labels[commandFields.length + i], 20, markerTop + i * ROW_HEIGHT + 5, UiHelper.TEXT_COLOR);
		}
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
