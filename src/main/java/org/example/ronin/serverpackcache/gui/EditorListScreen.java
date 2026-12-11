package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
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

	public EditorListScreen(Screen parent, String serverKey) {
		super(Text.literal("Редактор текстур"));
		this.parent = parent;
		this.serverKey = serverKey;
	}

	@Override
	protected void init() {
		textures.clear();

		if (serverKey != null) {
			for (String path : cache.mergedEntries(serverKey).keySet()) {
				if (path.endsWith(".png") && path.contains("/textures/")) {
					textures.add(path);
				}
			}
		}

		listHeight = height - LIST_Y - 40;
		addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close()).dimensions(width - 100, height - 30, 80, 20).build());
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

		if (textures.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Текстуры не найдены (нужен кэшированный серверный пак).", LIST_X + 8, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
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
