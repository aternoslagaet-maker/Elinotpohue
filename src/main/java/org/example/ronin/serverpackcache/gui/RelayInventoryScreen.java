package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.relay.RelayState;


/**
 * Viewer for a relayed player's inventory: main inventory + armor + offhand,
 * with a tab for the ender chest when that player shares it.
 */
public class RelayInventoryScreen extends Screen {
	private static final int SLOT = 18;
	private static final int COLS = 9;

	private final Screen parent;
	private final RelayState.PlayerInfo info;
	private boolean echestTab = false;

	private int gridX;
	private int gridY;

	public RelayInventoryScreen(Screen parent, RelayState.PlayerInfo info) {
		super(Text.literal("Инвентарь: " + info.name));
		this.parent = parent;
		this.info = info;
	}

	@Override
	protected void init() {
		gridX = width / 2 - (COLS * SLOT) / 2;
		gridY = 56;

		addDrawableChild(new SodiumButton(width / 2 - 160, 30, 150, 18, Text.literal("Инвентарь"), button -> {
			echestTab = false;
			rebuild();
		}));

		addDrawableChild(new SodiumButton(width / 2 + 10, 30, 150, 18, Text.literal("Эндер-сундук"), button -> {
			echestTab = true;
			rebuild();
		}));
	}

	private void rebuild() {
		if (client != null) {
			client.setScreen(new RelayInventoryScreen(parent, info));
			RelayInventoryScreen screen = (RelayInventoryScreen) client.currentScreen;
			screen.echestTab = echestTab;
		}
	}

	private ItemStack[] slots() {
		return echestTab ? info.echest : info.inv;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		UiHelper.drawSodiumBackground(context, width, height);
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);

		if (!echestTab) {
			int hearts = Math.round(info.health / 2.0F);
			context.drawTextWithShadow(textRenderer,
				"❤ " + hearts + "/10   " + info.gamemode + "   " + info.dimension
					+ "   " + RelayState.coordinates(info) + "   XP: " + info.xpLevel,
				width / 2 - 150, 22, UiHelper.SODIUM_DIM);
		} else if (!info.echestShared) {
			context.drawCenteredTextWithShadow(textRenderer,
				"Этот игрок не делится эндер-сундуком.", width / 2, 52, 0xFFFF6666);
		}

		ItemStack[] slots = slots();
		int rows = (slots.length + COLS - 1) / COLS;

		for (int i = 0; i < rows * COLS; i++) {
			int col = i % COLS;
			int row = i / COLS;
			int x = gridX + col * SLOT;
			int y = gridY + row * SLOT;
			boolean hotbarRow = !echestTab && row == rows - 1;
			context.fill(x, y, x + SLOT, y + SLOT, hotbarRow ? 0xFF2A2A38 : UiHelper.SODIUM_ROW);
			frameEdges(context, x, y);

			if (slots != null && i < slots.length && slots[i] != null && !slots[i].isEmpty()) {
				context.drawItem(slots[i], x + 1, y + 1);
				ItemStack stack = slots[i];
				context.drawTextWithShadow(textRenderer, String.valueOf(stack.getCount()), x + 2, y + SLOT - 10, 0xFFFFFFFF);
			}
		}

		if (!echestTab) {
			int armorY = gridY;
			int[] armorSlots = {36, 37, 38, 39};
			context.drawTextWithShadow(textRenderer, "Броня", gridX - 64, armorY + 4, UiHelper.SODIUM_DIM);

			for (int i = 0; i < armorSlots.length; i++) {
				int x = gridX - 52;
				int y = armorY + i * (SLOT + 2);
				context.fill(x, y, x + SLOT, y + SLOT, UiHelper.SODIUM_ROW);
				frameEdges(context, x, y);

				if (info.inv != null && info.inv[armorSlots[i]] != null && !info.inv[armorSlots[i]].isEmpty()) {
					context.drawItem(info.inv[armorSlots[i]], x + 1, y + 1);
				}
			}

			context.drawTextWithShadow(textRenderer, "Левая рука", gridX - 64, armorY + 4 * (SLOT + 2) + 4, UiHelper.SODIUM_DIM);
			int ox = gridX - 52;
			int oy = armorY + 4 * (SLOT + 2) + 16;
			context.fill(ox, oy, ox + SLOT, oy + SLOT, UiHelper.SODIUM_ROW);
			frameEdges(context, ox, oy);

			if (info.inv != null && info.inv[40] != null && !info.inv[40].isEmpty()) {
				context.drawItem(info.inv[40], ox + 1, oy + 1);
			}
		}

		ItemStack hovered = hoveredStack(mouseX, mouseY);

		if (hovered != null && !hovered.isEmpty()) {
			context.drawItemTooltip(textRenderer, hovered, mouseX, mouseY + 12);
		}
	}

	private static void frameEdges(DrawContext context, int x, int y) {
		context.fill(x, y, x + SLOT, y + 1, UiHelper.BORDER_COLOR);
		context.fill(x, y + SLOT - 1, x + SLOT, y + SLOT, UiHelper.BORDER_COLOR);
		context.fill(x, y, x + 1, y + SLOT, UiHelper.BORDER_COLOR);
		context.fill(x + SLOT - 1, y, x + SLOT, y + SLOT, UiHelper.BORDER_COLOR);
	}

	private ItemStack hoveredStack(double mouseX, double mouseY) {
		ItemStack[] slots = slots();

		if (slots == null) {
			return null;
		}

		int rows = (slots.length + COLS - 1) / COLS;

		for (int i = 0; i < rows * COLS; i++) {
			int col = i % COLS;
			int row = i / COLS;
			int x = gridX + col * SLOT;
			int y = gridY + row * SLOT;

			if (UiHelper.inRect(mouseX, mouseY, x, y, SLOT, SLOT) && i < slots.length) {
				return slots[i];
			}
		}

		return null;
	}

	@Override
	public void close() {
		if (client != null) {
			client.setScreen(parent);
		}
	}
}
