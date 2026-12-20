package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.FriendsInvHud;
import org.example.ronin.serverpackcache.ModConfig;

/**
 * Drag surface for the friends-inventory hub: the HUD keeps rendering behind
 * this screen, mouse press on a panel grabs the stack, dragging moves the
 * anchor (config.friendsInvX/Y) live and release saves it. Esc or "Готово"
 * leaves the mode. Until the first drag the hub keeps its legacy stacked
 * position (-1/-1 in config).
 */
public class HubMoveScreen extends Screen {
	private final Screen parent;
	private boolean dragging;
	private double grabX;
	private double grabY;

	public HubMoveScreen(Screen parent) {
		super(Text.literal("Elinotpohue — перемещение хаба инвентарей"));
		this.parent = parent;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		if (click.button() == 0 && FriendsInvHud.isOverPanel(click.x(), click.y())) {
			int[] origin = FriendsInvHud.lastOrigin();
			dragging = true;
			grabX = click.x() - origin[0];
			grabY = click.y() - origin[1];
			return true;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.gui.Click click, double offsetX, double offsetY) {
		if (dragging) {
			ModConfig config = ModConfig.get();
			config.friendsInvX = (int) Math.round(click.x() - grabX);
			config.friendsInvY = (int) Math.round(click.y() - grabY);
			return true;
		}

		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.gui.Click click) {
		if (dragging) {
			dragging = false;
			ModConfig.get().save();
			return true;
		}

		return super.mouseReleased(click);
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);

		context.drawCenteredTextWithShadow(textRenderer,
			"Тяни панель инвентарей мышкой, Esc — готово", width / 2, 20, UiHelper.HEADER_COLOR);

		if (dragging) {
			context.drawCenteredTextWithShadow(textRenderer,
				"X: " + ModConfig.get().friendsInvX + "  Y: " + ModConfig.get().friendsInvY,
				width / 2, 32, 0xFFB8B8C0);
		} else if (!FriendsInvHud.isOverPanel(mouseX, mouseY)) {
			context.drawCenteredTextWithShadow(textRenderer,
				"Панелей нет или хаб пуст — подключи relay-игроков",
				width / 2, 32, 0xFFB8B8C0);
		}
	}

	@Override
	public void close() {
		ModConfig.get().save();
		client.setScreen(parent);
	}
}
