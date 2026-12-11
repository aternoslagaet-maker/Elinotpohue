package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ServerPackCacheState;
import org.example.ronin.serverpackcache.particles.ParticleItemFilter;
import org.example.ronin.serverpackcache.particles.ParticleSettings;

import java.util.ArrayList;
import java.util.List;

public class ParticleScreen extends Screen {
	private static final int LIST_X = 20;
	private static final int LIST_Y = 70;
	private static final int ROW_HEIGHT = 22;

	private final Screen parent;
	private ParticleSettings settings;
	private int scrollOffset = 0;
	private int listHeight;
	private List<String> itemKeys = new ArrayList<>();

	public ParticleScreen(Screen parent) {
		super(Text.literal("Частицы"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		settings = ServerPackCacheState.currentServerKey() != null ? ParticleItemFilter.currentSettings() : null;
		refreshItems();
		listHeight = height - LIST_Y - 40;

		addDrawableChild(ButtonWidget.builder(toggleMasterLabel(), button -> {
			if (settings != null) {
				settings.setFilterEnabled(!settings.isFilterEnabled());
				settings.save(ServerPackCacheState.currentServerKey());
				button.setMessage(toggleMasterLabel());
			}
		}).dimensions(width / 2 - 200, LIST_Y - 26, 400, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Забыть все предметы"), button -> {
			if (settings != null) {
				settings.clearItems();
				settings.save(ServerPackCacheState.currentServerKey());
				refreshItems();
			}
		}).dimensions(width / 2 - 200, height - 30, 150, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close()).dimensions(width / 2 + 50, height - 30, 100, 20).build());
	}

	private Text toggleMasterLabel() {
		return Text.literal("Фильтр частиц кастомных предметов: " + UiHelper.onOff(settings != null && settings.isFilterEnabled()));
	}

	private void refreshItems() {
		itemKeys = settings != null ? new ArrayList<>(settings.getItems().keySet()) : new ArrayList<>();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Частицы кастомных предметов", width / 2, 15, UiHelper.HEADER_COLOR);

		if (settings == null) {
			context.drawCenteredTextWithShadow(textRenderer, "Доступно только на сервере.", width / 2, 32, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		context.drawCenteredTextWithShadow(textRenderer, "Клик по предмету — вкл/выкл его частицы. Настройки хранятся per-server.", width / 2, 32, UiHelper.DIM_TEXT_COLOR);
		context.drawCenteredTextWithShadow(textRenderer, "Тумблер «Частицы поверх запрета» в настройках принудительно включает частицы кастомных предметов (например, поверх Helium).", width / 2, 44, UiHelper.DIM_TEXT_COLOR);
		UiHelper.drawPanel(context, LIST_X, LIST_Y, width - 2 * LIST_X, listHeight);

		if (itemKeys.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Кастомные предметы пока не замечены. Они появятся здесь, когда сервер заспавнит частицы рядом с ними.", LIST_X + 8, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, itemKeys.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxOffset);

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= itemKeys.size()) {
				break;
			}

			String key = itemKeys.get(index);
			ParticleSettings.ItemEntry entry = settings.getItems().get(key);
			int y = LIST_Y + row * ROW_HEIGHT;
			boolean hovered = UiHelper.inRect(mouseX, mouseY, LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT);
			context.fill(LIST_X + 1, y + 1, LIST_X + width - 2 * LIST_X - 1, y + ROW_HEIGHT - 1, hovered ? UiHelper.ROW_COLOR : 0);

			context.drawTextWithShadow(textRenderer, entry.disabled ? "[выкл]" : "[вкл] ", LIST_X + 8, y + 7, entry.disabled ? 0xFFFF7070 : 0xFF80FF80);
			context.drawTextWithShadow(textRenderer, entry.displayName, LIST_X + 70, y + 7, UiHelper.TEXT_COLOR);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		int visibleRows = listHeight / ROW_HEIGHT;

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= itemKeys.size()) {
				break;
			}

			int y = LIST_Y + row * ROW_HEIGHT;

			if (UiHelper.inRect(click.x(), click.y(), LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT)) {
				String key = itemKeys.get(index);
				ParticleSettings.ItemEntry entry = settings.getItems().get(key);
				entry.disabled = !entry.disabled;
				settings.save(ServerPackCacheState.currentServerKey());
				return true;
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, itemKeys.size() - visibleRows);
		scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
