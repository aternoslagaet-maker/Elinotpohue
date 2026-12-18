package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Legs hub: every pinned leg is drawn as a compact 3x3 grid of item icons
 * (the craft recipe, like the crafting-table screenshot but without the
 * arrow) with the leg name next to it. Position, scale and background/cell
 * opacity are user-configurable (HubConfigScreen).
 */
public final class LegsHud {
	private LegsHud() {
	}

	private static final int CELL = 18;
	private static final int PAD = 2;

	public static int render(DrawContext context, int startY) {
		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.options.hudHidden) {
			return startY;
		}

		ModConfig config = ModConfig.get();
		java.util.List<String> pinned = config.pinnedLegs;

		if (pinned == null || pinned.isEmpty()) {
			return startY;
		}

		float scale = (float) Math.max(0.25, config.hubScale);
		int bgAlpha = alphaByte(config.hubBgAlpha);
		int cellAlpha = alphaByte(config.hubCellAlpha);
		int x = config.hubX;
		int y = config.hubY;

		for (String name : pinned) {
			String[] cells = LegsCraftItems.cellsFor(name);

			if (cells == null) {
				renderTextFallback(context, client, name, x, y, bgAlpha);
				y += 14 + 2;
				continue;
			}

			int size = PAD * 2 + CELL * 3;
			context.getMatrices().pushMatrix();
			context.getMatrices().translate(x, y);
			context.getMatrices().scale(scale, scale);

			context.fill(0, 0, size, size, (bgAlpha << 24) | 0x0A0A0E);

			for (int row = 0; row < 3; row++) {
				for (int col = 0; col < 3; col++) {
					int cx = PAD + col * CELL;
					int cy = PAD + row * CELL;
					context.fill(cx, cy, cx + CELL, cy + CELL, (cellAlpha << 24) | 0x37373D);
					context.fill(cx, cy, cx + CELL, cy + 1, (cellAlpha << 24) | 0x14141A);
					context.fill(cx, cy + CELL - 1, cx + CELL, cy + CELL, (cellAlpha << 24) | 0x14141A);
					context.fill(cx, cy, cx + 1, cy + CELL, (cellAlpha << 24) | 0x14141A);
					context.fill(cx + CELL - 1, cy, cx + CELL, cy + CELL, (cellAlpha << 24) | 0x14141A);

					ItemStack stack = stackFor(cells[row * 3 + col]);

					if (!stack.isEmpty()) {
						context.drawItem(stack, cx + 1, cy + 1);
					}
				}
			}

			context.drawTextWithShadow(client.textRenderer, name, size + 5, size / 2 - 4, 0xFFFFD37F);

			context.getMatrices().popMatrix();

			y += (int) Math.ceil((size + 4) * scale);
		}

		return y;
	}

	private static void renderTextFallback(DrawContext context, MinecraftClient client, String name, int x, int y, int bgAlpha) {
		String label = "Лег: " + name;
		context.fill(x, y, x + 6 + client.textRenderer.getWidth(label), y + 12, (bgAlpha << 24) | 0x000000);
		context.drawTextWithShadow(client.textRenderer, label, x + 6, y + 2, 0xFFFFD37F);
		String hint = "крафт: впиши в leg_items.json";
		context.fill(x, y + 13, x + 6 + client.textRenderer.getWidth(hint), y + 24, (bgAlpha << 24) | 0x000000);
		context.drawTextWithShadow(client.textRenderer, hint, x + 6, y + 15, 0xFF707070);
	}

	private static ItemStack stackFor(String id) {
		if (id == null || id.isBlank()) {
			return ItemStack.EMPTY;
		}

		try {
			String raw = id.trim().toLowerCase(java.util.Locale.ROOT);

			if (!raw.contains(":")) {
				raw = "minecraft:" + raw;
			}

			return new ItemStack(Registries.ITEM.get(Identifier.of(raw)));
		} catch (Exception e) {
			return ItemStack.EMPTY;
		}
	}

	private static int alphaByte(double value) {
		return Math.max(0, Math.min(255, (int) Math.round(value * 255.0)));
	}
}
