package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackCacheState;

import java.util.ArrayList;
import java.util.List;

public class EditorListScreen extends Screen {
	private static final int LIST_X = 20;
	private static final int LIST_Y = 50;
	private static final int ROW_HEIGHT = 18;

	private final Screen parent;
	private final String serverKey;
	private final ServerPackCache cache = new ServerPackCache();
	private final List<String> textures = new ArrayList<>();
	private int scrollOffset = 0;
	private int listHeight;
	private TextFieldWidget searchField;
	private List<String> allTextures = new ArrayList<>();

	public EditorListScreen(Screen parent, String serverKey) {
		super(Text.literal("Редактор текстур"));
		this.parent = parent;
		this.serverKey = serverKey;
	}

	@Override
	protected void init() {
		allTextures.clear();

		if (serverKey != null) {
			for (String path : cache.mergedEntries(serverKey).keySet()) {
				if (path.endsWith(".png") && path.contains("/textures/")) {
					allTextures.add(path);
				}
			}
		}

		String previous = searchField != null ? searchField.getText() : "";
		searchField = new TextFieldWidget(textRenderer, LIST_X, 28, width - 2 * LIST_X, 18, Text.literal("Поиск"));
		searchField.setMaxLength(128);
		searchField.setText(previous);
		searchField.setChangedListener(value -> {
			applyFilter();
			scrollOffset = 0;
		});
		addDrawableChild(searchField);
		listHeight = height - LIST_Y - 40;
		addDrawableChild(new SodiumButton(width - 100, height - 30, 80, 20, Text.literal("Назад"), button -> close()));
		applyFilter();
	}

	private void applyFilter() {
		String query = searchField.getText().toLowerCase(java.util.Locale.ROOT).trim();
		textures.clear();

		for (String path : allTextures) {
			if (query.isEmpty() || path.toLowerCase(java.util.Locale.ROOT).contains(query)) {
				textures.add(path);
			}
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Редактор текстур — выберите текстуру", width / 2, 15, UiHelper.HEADER_COLOR);

		if (serverKey == null) {
			context.drawCenteredTextWithShadow(textRenderer, "Доступно только на сервере с кэшированным паком.", width / 2, 30, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		UiHelper.drawPanel(context, LIST_X, LIST_Y, width - 2 * LIST_X, listHeight);

		if (serverKey != null && allTextures.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Текстуры не найдены (нужен кэшированный серверный пак).", LIST_X + 8, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		if (textures.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Ничего не найдено по запросу.", LIST_X + 8, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, textures.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxOffset);

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= textures.size()) {
				break;
			}

			int y = LIST_Y + row * ROW_HEIGHT;
			boolean hovered = UiHelper.inRect(mouseX, mouseY, LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT);
			context.fill(LIST_X + 1, y + 1, LIST_X + width - 2 * LIST_X - 1, y + ROW_HEIGHT - 1, hovered ? UiHelper.ROW_COLOR : 0);
			context.drawTextWithShadow(textRenderer, trim(textures.get(index), width - 2 * LIST_X - 20), LIST_X + 8, y + 5, UiHelper.TEXT_COLOR);
		}
	}

	private String trim(String text, int maxWidth) {
		if (textRenderer.getWidth(text) <= maxWidth) {
			return text;
		}

		while (text.length() > 3 && textRenderer.getWidth(text + "...") > maxWidth) {
			text = text.substring(1);
		}

		return "..." + text;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		int visibleRows = listHeight / ROW_HEIGHT;

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= textures.size()) {
				break;
			}

			int y = LIST_Y + row * ROW_HEIGHT;

			if (UiHelper.inRect(click.x(), click.y(), LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT)) {
				client.setScreen(new EditorCanvasScreen(this, serverKey, textures.get(index)));
				return true;
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, textures.size() - visibleRows);
		scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
