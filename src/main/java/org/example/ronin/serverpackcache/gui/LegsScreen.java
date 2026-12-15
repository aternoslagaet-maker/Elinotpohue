package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;

import java.util.ArrayList;
import java.util.List;

public class LegsScreen extends Screen {
	public static final String[] LEG_NAMES = {
		"Лук Артемиды", "Скалковый арбалет", "Катана Дракона", "Фугу-Пушка", "Эндер-лук",
		"Изумрудный Клинок", "Клинок Бури", "Отравленный Кинжал", "Ископаемый Меч", "Мьёльнир",
		"Экскалибур", "Посох Жителя", "Меч Мидаса", "Чакрам", "Книга Заклинателя",
		"Морозный лук", "Посох Стража", "Медовая пушка", "Зеркало Иллюзора", "Копьё Наутилуса",
		"Фонарь Вардена"
	};

	private static final int LIST_X = 20;
	private static final int LIST_Y = 60;
	private static final int ROW_HEIGHT = 18;

	private final Screen parent;
	private TextFieldWidget searchField;
	private final List<String> visible = new ArrayList<>();
	private int scrollOffset = 0;
	private int listHeight;

	public LegsScreen(Screen parent) {
		super(Text.literal("Леги"));
		this.parent = parent;
	}

	private List<String> pinned() {
		return ModConfig.get().pinnedLegs;
	}

	private boolean isPinned(String name) {
		return pinned().contains(name);
	}

	@Override
	protected void init() {
		String previous = searchField != null ? searchField.getText() : "";
		searchField = new TextFieldWidget(textRenderer, LIST_X, 28, width - 2 * LIST_X, 18, Text.literal("Поиск"));
		searchField.setMaxLength(64);
		searchField.setText(previous);
		searchField.setChangedListener(value -> {
			applyFilter();
			scrollOffset = 0;
		});
		addDrawableChild(searchField);
		listHeight = height - LIST_Y - 40;
		addDrawableChild(new SodiumButton(width - 100, height - 30, 80, 20, Text.literal("Готово"), button -> close()));
		applyFilter();
	}

	private void applyFilter() {
		String query = searchField.getText().toLowerCase(java.util.Locale.ROOT).trim();
		visible.clear();

		for (String name : LEG_NAMES) {
			if (query.isEmpty() || name.toLowerCase(java.util.Locale.ROOT).contains(query)) {
				visible.add(name);
			}
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawTextWithShadow(textRenderer, "Леги — клик: закрепить в HUD / открепить", 20, 14, UiHelper.HEADER_COLOR);
		super.render(context, mouseX, mouseY, delta);

		UiHelper.drawPanel(context, LIST_X, LIST_Y, width - 2 * LIST_X, listHeight);

		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, visible.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxOffset);

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= visible.size()) {
				break;
			}

			String name = visible.get(index);
			int y = LIST_Y + row * ROW_HEIGHT;
			boolean hovered = UiHelper.inRect(mouseX, mouseY, LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT);
			context.fill(LIST_X + 1, y + 1, LIST_X + width - 2 * LIST_X - 1, y + ROW_HEIGHT - 1, hovered ? UiHelper.SODIUM_ROW_HOVER : 0);
			int color = isPinned(name) ? UiHelper.SODIUM_ACCENT : UiHelper.SODIUM_TEXT;
			context.drawTextWithShadow(textRenderer, (isPinned(name) ? "✔ " : "   ") + name, LIST_X + 8, y + 5, color);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		int visibleRows = listHeight / ROW_HEIGHT;

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= visible.size()) {
				break;
			}

			int y = LIST_Y + row * ROW_HEIGHT;

			if (UiHelper.inRect(click.x(), click.y(), LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT)) {
				String name = visible.get(index);
				List<String> pinned = pinned();

				if (isPinned(name)) {
					pinned.remove(name);
				} else {
					pinned.add(name);
				}

				ModConfig.get().save();
				return true;
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, visible.size() - visibleRows);
		scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
