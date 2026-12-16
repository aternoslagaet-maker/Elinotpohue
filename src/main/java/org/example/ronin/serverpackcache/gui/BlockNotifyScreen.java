package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class BlockNotifyScreen extends Screen {
	private static final int LIST_Y = 62;
	private static final int ROW_HEIGHT = 22;

	private final Screen parent;
	private TextFieldWidget idField;
	private int scrollOffset = 0;

	public BlockNotifyScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Блоки-уведомления"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		idField = addDrawableChild(new TextFieldWidget(textRenderer, 20, 32, 220, 18, Text.literal("id блока")));
		idField.setMaxLength(64);

		addDrawableChild(new SodiumButton(246, 31, 110, 20, Text.literal("Добавить"), button -> {
			String value = idField.getText().toLowerCase(Locale.ROOT).trim();

			if (!value.isEmpty() && !ModConfig.get().notifyBlocks.contains(value)) {
				ModConfig.get().notifyBlocks.add(value);
				ModConfig.get().save();
				idField.setText("");
				rebuild();
			}
		}));

		addDrawableChild(new SodiumButton(362, 31, 120, 20, Text.literal("Очистить список"), button -> {
			ModConfig.get().notifyBlocks.clear();
			ModConfig.get().save();
			rebuild();
		}));
	}

	private void rebuild() {
		if (client != null) {
			client.setScreen(new BlockNotifyScreen(parent));
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);
		context.drawTextWithShadow(textRenderer,
			"Уведомление + звук, когда сервер ставит блок из списка рядом. Пример: tnt, chest, minecraft:tnt, shulker_box:*.",
			20, 54, UiHelper.SODIUM_DIM);

		List<String> blocks = new ArrayList<>(ModConfig.get().notifyBlocks);
		int y = LIST_Y;
		int index = 0;

		for (String block : blocks) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			boolean hovered = UiHelper.inRect(mouseX, mouseY, 20, y, width - 40, ROW_HEIGHT - 2);
			context.fill(20, y, width - 20, y + ROW_HEIGHT - 2, hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW);
			context.drawTextWithShadow(textRenderer, block, 28, y + 5, UiHelper.SODIUM_TEXT);
			context.drawTextWithShadow(textRenderer, "✕", width - 36, y + 5, 0xFFFF6666);
			y += ROW_HEIGHT;
		}

		if (blocks.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Список пуст. Впиши id блока (например tnt) и нажми «Добавить».",
				20, LIST_Y + 6, UiHelper.SODIUM_DIM);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		double mouseX = click.x();
		double mouseY = click.y();
		List<String> blocks = ModConfig.get().notifyBlocks;
		int y = LIST_Y;
		int index = 0;

		for (String block : new ArrayList<>(blocks)) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			if (UiHelper.inRect(mouseX, mouseY, width - 44, y, 24, ROW_HEIGHT - 2)) {
				blocks.remove(block);
				ModConfig.get().save();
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
		int max = Math.max(0, ModConfig.get().notifyBlocks.size() - 8);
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
