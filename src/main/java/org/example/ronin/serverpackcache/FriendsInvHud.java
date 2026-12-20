package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Friends-inventory hub: a compact auto-updating panel per relayed player
 * (armor column, 27 main slots, hotbar + offhand). Fed straight from
 * RelayState — no command needed, panels appear and refresh themselves while
 * the relay is connected. Status line (hp/hunger/level) is off by default and
 * no 3D model is rendered, so the hub stays inventory-only.
 */
public final class FriendsInvHud {
	private FriendsInvHud() {
	}

	private static final int SLOT = 18;
	private static final int PAD = 3;
	private static final int GRID_COLS = 9;
	private static final int GRID_ROWS = 4;
	private static final int GRID_W = GRID_COLS * SLOT;
	private static final int ARMOR_H = 4 * (SLOT + 1);

	private static final double[] OPACITY_STEPS = {0.3, 0.5, 0.6, 0.8, 1.0};
	private static final double[] SCALE_STEPS = {0.5, 0.75, 1.0, 1.25, 1.5};

	/**
	 * Origin used by the most recent render: the explicit dragged position when
	 * one is stored, else the legacy stacked position. The move screen
	 * hit-tests against these instead of recomputing the HUD stack.
	 */
	private static volatile int lastX;
	private static volatile int lastY;

	public static void render(DrawContext context, int startY) {
		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.options.hudHidden
			|| org.example.ronin.serverpackcache.Stealth.active()) {
			return;
		}

		ModConfig config = ModConfig.get();

		if (!config.friendsInvHub) {
			return;
		}

		List<org.example.ronin.serverpackcache.relay.RelayState.PlayerInfo> players =
			org.example.ronin.serverpackcache.relay.RelayState.sorted();

		if (players.isEmpty()) {
			return;
		}

		float scale = (float) Math.max(0.25, config.friendsInvScale);
		int bgAlpha = alphaByte(config.friendsInvOpacity);
		int cellAlpha = alphaByte(Math.min(1.0, config.friendsInvOpacity + 0.15));
		int x = config.friendsInvX >= 0 ? config.friendsInvX : config.hubX;
		int y = config.friendsInvY >= 0 ? config.friendsInvY : startY;
		lastX = x;
		lastY = y;

		for (org.example.ronin.serverpackcache.relay.RelayState.PlayerInfo info : players) {
			int panelH = panelHeight(info, config);
			int panelW = PAD * 2 + ARMOR_H + 4 + GRID_W + (SLOT + 2);

			context.getMatrices().pushMatrix();
			context.getMatrices().translate(x, y);
			context.getMatrices().scale(scale, scale);

			context.fill(0, 0, panelW, panelH, (bgAlpha << 24) | 0x0A0A0E);
			context.drawTextWithShadow(client.textRenderer, info.name, PAD, PAD + 1, 0xFFFFD37F);

			int textY = PAD + 12;

			if (config.friendsInvStats) {
				int hearts = Math.round(info.health / 2.0F);
				context.drawTextWithShadow(client.textRenderer,
					"❤" + hearts + " 🍗" + Math.round(info.food / 2.0F) + " ✦" + info.xpLevel,
					PAD, textY + 1, 0xFFB8B8C0);
				textY += 11;
			}

			int gridX = PAD + ARMOR_H + 4;
			int gridY = textY;

			for (int row = 0; row < GRID_ROWS; row++) {
				for (int col = 0; col < GRID_COLS; col++) {
					int cx = gridX + col * SLOT;
					int cy = gridY + row * (SLOT + 1);
					drawSlot(context, cx, cy, cellAlpha);

					int index = row < GRID_ROWS - 1 ? 9 + row * GRID_COLS + col : col;

					if (info.inv != null && index < info.inv.length && info.inv[index] != null
						&& !info.inv[index].isEmpty()) {
						context.drawItem(info.inv[index], cx + 1, cy + 1);
					}
				}
			}

			int[] armorSlots = {39, 38, 37, 36};

			for (int i = 0; i < armorSlots.length; i++) {
				int cx = PAD;
				int cy = gridY + i * (SLOT + 1);
				drawSlot(context, cx, cy, cellAlpha);

				if (info.inv != null && armorSlots[i] < info.inv.length && info.inv[armorSlots[i]] != null
					&& !info.inv[armorSlots[i]].isEmpty()) {
					context.drawItem(info.inv[armorSlots[i]], cx + 1, cy + 1);
				}
			}

			int ox = gridX + GRID_W + 2;
			int oy = gridY + (GRID_ROWS - 1) * (SLOT + 1);
			drawSlot(context, ox, oy, cellAlpha);

			if (info.inv != null && info.inv.length > 40 && info.inv[40] != null && !info.inv[40].isEmpty()) {
				context.drawItem(info.inv[40], ox + 1, oy + 1);
			}

			context.getMatrices().popMatrix();

			y += (int) Math.ceil((panelH + 6) * scale);
		}
	}

	public static int panelHeight(org.example.ronin.serverpackcache.relay.RelayState.PlayerInfo info, ModConfig config) {
		int textH = PAD + 12 + (config.friendsInvStats ? 11 : 0);
		return textH + GRID_ROWS * (SLOT + 1) + PAD;
	}

	/**
	 * True when the given (scaled GUI) mouse position is over one of the
	 * inventory panels as they were last rendered. Used by the move screen.
	 */
	public static boolean isOverPanel(double mouseX, double mouseY) {
		ModConfig config = ModConfig.get();

		if (!config.friendsInvHub) {
			return false;
		}

		List<org.example.ronin.serverpackcache.relay.RelayState.PlayerInfo> players =
			org.example.ronin.serverpackcache.relay.RelayState.sorted();

		if (players.isEmpty()) {
			return false;
		}

		float scale = (float) Math.max(0.25, config.friendsInvScale);
		double x = lastX;
		double y = lastY;

		for (org.example.ronin.serverpackcache.relay.RelayState.PlayerInfo info : players) {
			int panelW = PAD * 2 + ARMOR_H + 4 + GRID_W + (SLOT + 2);
			double height = Math.ceil((panelHeight(info, config) + 6) * scale);
			double width = panelW * scale;

			if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height) {
				return true;
			}

			y += height;
		}

		return false;
	}

	/** Origin of the most recent render, for drag anchoring. */
	public static int[] lastOrigin() {
		return new int[] {lastX, lastY};
	}

	private static void drawSlot(DrawContext context, int x, int y, int cellAlpha) {
		context.fill(x, y, x + SLOT, y + SLOT, (cellAlpha << 24) | 0x37373D);
		context.fill(x, y, x + SLOT, y + 1, (cellAlpha << 24) | 0x14141A);
		context.fill(x, y + SLOT - 1, x + SLOT, y + SLOT, (cellAlpha << 24) | 0x14141A);
		context.fill(x, y, x + 1, y + SLOT, (cellAlpha << 24) | 0x14141A);
		context.fill(x + SLOT - 1, y, x + SLOT, y + SLOT, (cellAlpha << 24) | 0x14141A);
	}

	private static int alphaByte(double value) {
		return Math.max(0, Math.min(255, (int) Math.round(value * 255.0)));
	}

	public static double nextOpacity(double current) {
		return nextStep(OPACITY_STEPS, current);
	}

	public static double nextScale(double current) {
		return nextStep(SCALE_STEPS, current);
	}

	private static double nextStep(double[] steps, double current) {
		double best = steps[0];

		for (double step : steps) {
			if (Math.abs(step - current) < Math.abs(best - current)) {
				best = step;
			}
		}

		for (int i = 0; i < steps.length; i++) {
			if (steps[i] == best) {
				return steps[(i + 1) % steps.length];
			}
		}

		return steps[0];
	}
}
