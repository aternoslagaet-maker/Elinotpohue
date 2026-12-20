package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.relay.RelayManager;
import org.example.ronin.serverpackcache.relay.RelayState;

import java.util.List;

public class RelayScreen extends Screen {
	private static final int LIST_Y = 160;
	private static final int ROW_HEIGHT = 24;

	private final Screen parent;
	private TextFieldWidget addressField;
	private TextFieldWidget p2pField;

	public RelayScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Реле инвентарей"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int y = 34;

		addDrawableChild(new SodiumButton(20, y, 150, 20, hostLabel(), button -> {
			ModConfig config = ModConfig.get();
			config.relayAutoConnect = "";
			config.save();
			RelayManager.host(config.relayPort);
			rebuild();
		}));

		y += 24;

		addressField = addDrawableChild(new TextFieldWidget(textRenderer, 20, y, 200, 18, Text.literal("ip:порт")));
		addressField.setMaxLength(128);
		addressField.setText(ModConfig.get().relayLastAddress);

		addDrawableChild(new SodiumButton(226, y, 100, 20, Text.literal("Подключиться"), button -> {
			String address = addressField.getText().trim();

			if (!address.isEmpty()) {
				ModConfig config = ModConfig.get();
				config.relayLastAddress = address;
				config.relayAutoConnect = "";
				config.save();
				RelayManager.connect(address);
				rebuild();
			}
		}));

		y += 24;

		addDrawableChild(new SodiumButton(20, y, 100, 20, Text.literal("Отключить"), button -> {
			RelayManager.stop();
			rebuild();
		}));

		addDrawableChild(new SodiumButton(130, y, 190, 20, Text.literal("Делиться инвентарём: " + UiHelper.onOff(ModConfig.get().relayShareInventory)),
			button -> {
				ModConfig config = ModConfig.get();
				config.relayShareInventory = !config.relayShareInventory;
				config.save();
				rebuild();
			}));

		addDrawableChild(new SodiumButton(330, y, 150, 20, Text.literal("Эндер-сундук: " + UiHelper.onOff(ModConfig.get().relayShareEnderChest)),
			button -> {
				ModConfig config = ModConfig.get();
				config.relayShareEnderChest = !config.relayShareEnderChest;
				config.save();
				rebuild();
			}));

		y += 24;

		addDrawableChild(new SodiumButton(20, y, 120, 20, Text.literal("P2P-хостинг"), button -> {
			ModConfig config = ModConfig.get();
			config.relayAutoConnect = "";
			config.save();
			RelayManager.hostP2p(config.relayPort);
			rebuild();
		}));

		p2pField = addDrawableChild(new TextFieldWidget(textRenderer, 150, y, 160, 18, Text.literal("код друга ip:порт")));
		p2pField.setMaxLength(64);

		addDrawableChild(new SodiumButton(316, y, 140, 20, Text.literal("Соединиться P2P"), button -> {
			String code = p2pField.getText().trim();

			if (!code.isEmpty()) {
				RelayManager.connectP2p(code);
				rebuild();
			}
		}));

		y += 26;

		addDrawableChild(new SodiumButton(20, y, 150, 20, Text.literal("Хаб инвентарей: " + UiHelper.onOff(ModConfig.get().friendsInvHub)), button -> {
			ModConfig config = ModConfig.get();
			config.friendsInvHub = !config.friendsInvHub;
			config.save();
			button.setMessage(Text.literal("Хаб инвентарей: " + UiHelper.onOff(config.friendsInvHub)));
		}));

		addDrawableChild(new SodiumButton(178, y, 120, 20, Text.literal(String.format("Прозрачность: %d%%", Math.round(ModConfig.get().friendsInvOpacity * 100))), button -> {
			ModConfig config = ModConfig.get();
			config.friendsInvOpacity = org.example.ronin.serverpackcache.FriendsInvHud.nextOpacity(config.friendsInvOpacity);
			config.save();
			button.setMessage(Text.literal(String.format("Прозрачность: %d%%", Math.round(config.friendsInvOpacity * 100))));
		}));

		addDrawableChild(new SodiumButton(306, y, 100, 20, Text.literal(String.format("Размер: x %.2f", ModConfig.get().friendsInvScale)), button -> {
			ModConfig config = ModConfig.get();
			config.friendsInvScale = org.example.ronin.serverpackcache.FriendsInvHud.nextScale(config.friendsInvScale);
			config.save();
			button.setMessage(Text.literal(String.format("Размер: x %.2f", config.friendsInvScale)));
		}));

		addDrawableChild(new SodiumButton(414, y, 160, 20, Text.literal("Хп/голод/уровень: " + UiHelper.onOff(ModConfig.get().friendsInvStats)), button -> {
			ModConfig config = ModConfig.get();
			config.friendsInvStats = !config.friendsInvStats;
			config.save();
			button.setMessage(Text.literal("Хп/голод/уровень: " + UiHelper.onOff(config.friendsInvStats)));
		}));

		y += 24;

		addDrawableChild(new SodiumButton(20, y, 150, 20, Text.literal("Переместить мышкой"), button ->
			client.setScreen(new HubMoveScreen(this))));

		addDrawableChild(new SodiumButton(178, y, 150, 20, Text.literal("Сбросить позицию хаба"), button -> {
			ModConfig config = ModConfig.get();
			config.friendsInvX = -1;
			config.friendsInvY = -1;
			config.save();
		}));
	}

	private static String lanAddress() {
		try {
			java.util.Enumeration<java.net.NetworkInterface> interfaces = java.net.NetworkInterface.getNetworkInterfaces();

			while (interfaces.hasMoreElements()) {
				java.net.NetworkInterface networkInterface = interfaces.nextElement();

				if (!networkInterface.isUp() || networkInterface.isLoopback()) {
					continue;
				}

				java.util.Enumeration<java.net.InetAddress> addresses = networkInterface.getInetAddresses();

				while (addresses.hasMoreElements()) {
					java.net.InetAddress address = addresses.nextElement();

					if (address instanceof java.net.Inet4Address && !address.isLoopbackAddress()) {
						int port = RelayManager.mode() == RelayManager.Mode.HOSTING ? RelayManager.activePort() : ModConfig.get().relayPort;
						return address.getHostAddress() + ":" + port;
					}
				}
			}
		} catch (Exception ignored) {
		}

		return "не найден";
	}

	private Text hostLabel() {
		int port = RelayManager.mode() == RelayManager.Mode.HOSTING ? RelayManager.activePort() : ModConfig.get().relayPort;
		return Text.literal("Хостить (порт " + port + ")");
	}

	private void rebuild() {
		client.setScreen(new RelayScreen(parent));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		UiHelper.drawSodiumBackground(context, width, height);
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);
		context.drawTextWithShadow(textRenderer, RelayManager.statusMessage(), 20, 20, RelayManager.hasError() ? 0xFFFF6666 : UiHelper.SODIUM_DIM);

		int color = RelayManager.hasError() ? 0xFFFF6666 : UiHelper.SODIUM_DIM;
		context.drawTextWithShadow(textRenderer, RelayManager.connectionInfo(), 20, height - 36, color);
		context.drawTextWithShadow(textRenderer, "Твой IP в локальной сети: " + lanAddress(), 20, height - 24, UiHelper.SODIUM_DIM);

		List<RelayState.PlayerInfo> players = RelayState.sorted();
		int y = LIST_Y;

		for (RelayState.PlayerInfo info : players) {
			boolean hovered = UiHelper.inRect(mouseX, mouseY, 20, y, width - 40, ROW_HEIGHT - 2);
			context.fill(20, y, width - 20, y + ROW_HEIGHT - 2, hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW);
			context.drawTextWithShadow(textRenderer, info.name, 28, y + 4, UiHelper.SODIUM_TEXT);
			int hearts = Math.round(info.health / 2.0F);
			context.drawTextWithShadow(textRenderer,
				"❤ " + hearts + "/10  " + info.gamemode + "  " + info.dimension
					+ "  " + RelayState.coordinates(info),
				28 + textRenderer.getWidth(info.name) + 12, y + 4, UiHelper.SODIUM_DIM);
			context.drawTextWithShadow(textRenderer, "Инвентарь ▸", width - 110, y + 4, UiHelper.SODIUM_ACCENT);

			y += ROW_HEIGHT;
		}

		if (players.isEmpty()) {
			context.drawTextWithShadow(textRenderer,
				"Никого нет. Один жмёт «Хостить» (или «P2P-хостинг») и даёт свой IP/код, остальные вводят его и жмут «Подключиться».",
				20, LIST_Y + 6, UiHelper.SODIUM_DIM);
			context.drawTextWithShadow(textRenderer,
				"Работает без мода на сервере: данные идут напрямую между клиентами. Подключайся только к своим.",
				20, LIST_Y + 20, UiHelper.SODIUM_DIM);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		List<RelayState.PlayerInfo> players = RelayState.sorted();
		int y = LIST_Y;

		for (RelayState.PlayerInfo info : players) {
			if (UiHelper.inRect(click.x(), click.y(), 20, y, width - 40, ROW_HEIGHT - 2)) {
				if (client != null) {
					client.setScreen(new RelayInventoryScreen(this, info));
				}

				return true;
			}

			y += ROW_HEIGHT;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public void close() {
		if (client != null) {
			client.setScreen(parent);
		}
	}
}
