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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public class EditorListScreen extends Screen {
	private static final int LIST_X = 20;
	private static final int LIST_Y = 50;
	private static final int ROW_HEIGHT = 18;

	private final Screen parent;
	private final String serverKey;
	private final ServerPackCache cache = new ServerPackCache();
	private final Map<String, TreeSet<String>> groups = new TreeMap<>();
	private final Set<String> expanded = new TreeSet<>();
	private final List<Row> rows = new ArrayList<>();
	private int scrollOffset = 0;
	private int listHeight;
	private TextFieldWidget searchField;
	private String query = "";

	private record Row(boolean group, String key, String label, int count) {
	}

	public EditorListScreen(Screen parent, String serverKey) {
		super(Text.literal("Редактор текстур"));
		this.parent = parent;
		this.serverKey = serverKey;
	}

	@Override
	protected void init() {
		groups.clear();

		if (serverKey != null) {
			for (String path : cache.mergedEntries(serverKey).keySet()) {
				if (!path.endsWith(".png") || !path.contains("/textures/")) {
					continue;
				}

				int slash = path.lastIndexOf('/');

				if (slash <= 0) {
					continue;
				}

				groups.computeIfAbsent(path.substring(0, slash), dir -> new TreeSet<>()).add(path);
			}
		}

		String previous = searchField != null ? searchField.getText() : "";
		searchField = new TextFieldWidget(textRenderer, LIST_X, 28, width - 2 * LIST_X, 18, Text.literal("Поиск"));
		searchField.setMaxLength(128);
		searchField.setText(previous);
		searchField.setChangedListener(value -> {
			query = value.toLowerCase(Locale.ROOT).trim();
			scrollOffset = 0;
			rebuildRows();
		});
		addDrawableChild(searchField);
		listHeight = height - LIST_Y - 40;
		addDrawableChild(new SodiumButton(width - 100, height - 30, 80, 20, Text.literal("Назад"), button -> close()));
		rebuildRows();
	}

	/**
	 * Directory label like "textures/font/atliers": the last few segments of the
	 * folder path, everything the files in the group have in common minus the
	 * .png file names themselves.
	 */
	private static String groupLabel(String dir) {
		String[] parts = dir.split("/");

		if (parts.length <= 3) {
			return dir;
		}

		return parts[parts.length - 3] + "/" + parts[parts.length - 2] + "/" + parts[parts.length - 1];
	}

	private void rebuildRows() {
		rows.clear();

		for (Map.Entry<String, TreeSet<String>> entry : groups.entrySet()) {
			String dir = entry.getKey();
			List<String> matching = new ArrayList<>();

			for (String file : entry.getValue()) {
				if (query.isEmpty() || file.toLowerCase(Locale.ROOT).contains(query)) {
					matching.add(file);
				}
			}

			if (matching.isEmpty()) {
				continue;
			}

			boolean open = !query.isEmpty() || expanded.contains(dir);
			rows.add(new Row(true, dir, groupLabel(dir) + " (" + matching.size() + ")", matching.size()));

			if (open) {
				for (String file : matching) {
					String name = file.substring(file.lastIndexOf('/') + 1);
					rows.add(new Row(false, file, "    " + name, 0));
				}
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

		if (serverKey != null && groups.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Текстуры не найдены (нужен кэшированный серверный пак).", LIST_X + 8, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		if (rows.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Ничего не найдено по запросу.", LIST_X + 8, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, rows.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxOffset);

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= rows.size()) {
				break;
			}

			Row item = rows.get(index);
			int y = LIST_Y + row * ROW_HEIGHT;
			boolean hovered = UiHelper.inRect(mouseX, mouseY, LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT);
			context.fill(LIST_X + 1, y + 1, LIST_X + width - 2 * LIST_X - 1, y + ROW_HEIGHT - 1, hovered ? UiHelper.ROW_COLOR : 0);
			int color = item.group() ? UiHelper.SODIUM_ACCENT : UiHelper.TEXT_COLOR;
			String label = item.group() ? (expanded.contains(item.key()) || !query.isEmpty() ? "▾ " : "▸ ") + item.label() : item.label();
			context.drawTextWithShadow(textRenderer, trim(label, width - 2 * LIST_X - 20), LIST_X + 8, y + 5, color);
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

			if (index >= rows.size()) {
				break;
			}

			Row item = rows.get(index);
			int y = LIST_Y + row * ROW_HEIGHT;

			if (UiHelper.inRect(click.x(), click.y(), LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT)) {
				if (item.group()) {
					if (expanded.contains(item.key())) {
						expanded.remove(item.key());
					} else {
						expanded.add(item.key());
					}

					rebuildRows();
				} else {
					client.setScreen(new EditorCanvasScreen(this, serverKey, item.key()));
				}

				return true;
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, rows.size() - visibleRows);
		scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
