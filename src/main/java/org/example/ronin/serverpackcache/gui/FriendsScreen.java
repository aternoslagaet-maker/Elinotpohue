package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.Friends;
import org.example.ronin.serverpackcache.ModConfig;

import java.util.List;

public class FriendsScreen extends Screen {
	private static final int LIST_Y = 62;
	private static final int ROW_HEIGHT = 22;

	private final Screen parent;
	private TextFieldWidget nameField;
	private int scrollOffset = 0;

	public FriendsScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Друзья"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		nameField = addDrawableChild(new TextFieldWidget(textRenderer, 20, 32, 200, 18, Text.literal("ник")));
		nameField.setMaxLength(32);

		addDrawableChild(new SodiumButton(226, 31, 110, 20, Text.literal("Добавить"), button -> {
			if (nameField != null && Friends.add(nameField.getText())) {
				nameField.setText("");
				rebuild();
			}
		}));

		addDrawableChild(new SodiumButton(342, 31, 110, 20, Text.literal("Взять из прицела"), button -> {
			MinecraftClient client = MinecraftClient.getInstance();

			if (client.targetedEntity instanceof net.minecraft.entity.player.PlayerEntity target
				&& Friends.add(target.getName().getString())) {
				rebuild();
			}
		}));
	}

	private void rebuild() {
		if (client != null) {
			client.setScreen(new FriendsScreen(parent));
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);
		context.drawTextWithShadow(textRenderer,
			"Друзья не подсвечиваются как враги, их стрелы — зелёные. Действует только у тебя.", 20, 54, UiHelper.SODIUM_DIM);

		List<String> friends = Friends.list();
		int y = LIST_Y;
		int index = 0;

		for (String friend : friends) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			boolean hovered = UiHelper.inRect(mouseX, mouseY, 20, y, width - 40, ROW_HEIGHT - 2);
			context.fill(20, y, width - 20, y + ROW_HEIGHT - 2, hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW);
			context.drawTextWithShadow(textRenderer, friend, 28, y + 5, UiHelper.SODIUM_TEXT);
			context.drawTextWithShadow(textRenderer, "✕", width - 36, y + 5, 0xFFFF6666);
			y += ROW_HEIGHT;
		}

		if (friends.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Список пуст. Впиши ник или посмотри на игрока и жми «Взять из прицела».",
				20, LIST_Y + 6, UiHelper.SODIUM_DIM);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		double mouseX = click.x();
		double mouseY = click.y();
		List<String> friends = Friends.list();
		int y = LIST_Y;
		int index = 0;

		for (String friend : friends) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			if (UiHelper.inRect(mouseX, mouseY, width - 44, y, 24, ROW_HEIGHT - 2)) {
				Friends.remove(friend);
				rebuild();
				return true;
			}

			y += ROW_HEIGHT;
			index++;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int max = Math.max(0, Friends.list().size() - 8);
		scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) Math.signum(vertical)));
		return true;
	}

	@Override
	public void close() {
		if (client != null) {
			client.setScreen(parent);
		}
	}
}
