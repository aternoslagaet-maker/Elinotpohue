package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;

public final class UiHelper {
	public static final int HEADER_COLOR = 0xFF55FFFF;
	public static final int TEXT_COLOR = 0xFFE0E0E0;
	public static final int DIM_TEXT_COLOR = 0xFF909090;
	public static final int PANEL_COLOR = 0xC0101018;
	public static final int ROW_COLOR = 0x80202028;
	public static final int SELECTED_ROW_COLOR = 0x80303058;
	public static final int BORDER_COLOR = 0xFF505058;

	private UiHelper() {
	}

	public static boolean inRect(double mx, double my, int x, int y, int width, int height) {
		return mx >= x && mx < x + width && my >= y && my < y + height;
	}

	public static void drawPanel(DrawContext context, int x, int y, int width, int height) {
		context.fill(x, y, x + width, y + height, PANEL_COLOR);
		context.fill(x, y, x + width, y + 1, BORDER_COLOR);
		context.fill(x, y + height - 1, x + width, y + height, BORDER_COLOR);
		context.fill(x, y, x + 1, y + height, BORDER_COLOR);
		context.fill(x + width - 1, y, x + width, y + height, BORDER_COLOR);
	}

	public static String humanBytes(long bytes) {
		if (bytes < 1024) {
			return bytes + " Б";
		}

		if (bytes < 1024 * 1024) {
			return String.format(java.util.Locale.ROOT, "%.1f КБ", bytes / 1024.0);
		}

		return String.format(java.util.Locale.ROOT, "%.1f МБ", bytes / 1048576.0);
	}

	public static String onOff(boolean value) {
		return value ? "Вкл" : "Выкл";
	}
}
