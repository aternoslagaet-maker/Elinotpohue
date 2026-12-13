package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.ServerPackCache;

import java.util.Date;
import java.util.List;

public class SettingsScreen extends Screen {
	private static final int LIST_X = 20;
	private static final int LIST_Y = 50;
	private static final int ROW_HEIGHT = 24;

	private final Screen parent;
	private final ServerPackCache cache = new ServerPackCache();
	private List<ServerPackCache.CachedServer> servers;
	private int selected = -1;
	private int scrollOffset = 0;
	private int listHeight;

	public SettingsScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Настройки"));
		this.parent = parent;
		this.servers = cache.listServers();
	}

	@Override
	protected void init() {
		listHeight = height - LIST_Y - 140;
		int columns = 4;
		int slotWidth = Math.max(96, (width - 20) / columns);
		int rowT = height - 108;
		int row0 = height - 82;
		int row1 = height - 56;
		int row2 = height - 30;

		addDrawableChild(ButtonWidget.builder(enemyGlowLabel(), button -> {
			ModConfig config = ModConfig.get();
			config.enemyGlowMode = (config.enemyGlowMode + 1) % 3;
			config.save();
			button.setMessage(enemyGlowLabel());
		}).dimensions(10, rowT, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(trajectoryLabel(), button -> {
			ModConfig config = ModConfig.get();
			config.trajectoryMode = (config.trajectoryMode + 1) % 4;
			config.save();
			button.setMessage(trajectoryLabel());
		}).dimensions(10 + slotWidth, rowT, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Таймер ТНТ: ", ModConfig.get().tntTimerEnabled), button -> {
			ModConfig.get().tntTimerEnabled = !ModConfig.get().tntTimerEnabled;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Таймер ТНТ: ", ModConfig.get().tntTimerEnabled));
		}).dimensions(10 + 2 * slotWidth, rowT, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Уведом. ТНТ: ", ModConfig.get().tntPlacementNotify), button -> {
			ModConfig.get().tntPlacementNotify = !ModConfig.get().tntPlacementNotify;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Уведом. ТНТ: ", ModConfig.get().tntPlacementNotify));
		}).dimensions(10 + 3 * slotWidth, rowT, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Частицы: ", !ModConfig.get().particlesOff), button -> {
			ModConfig.get().particlesOff = !ModConfig.get().particlesOff;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Частицы: ", !ModConfig.get().particlesOff));
		}).dimensions(10, row0, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Плотность частиц: " + ModConfig.get().particleDensityPercent + "%"), button -> {
			org.example.ronin.serverpackcache.particles.ParticleToggle.cycleDensity(client);
			button.setMessage(Text.literal("Плотность частиц: " + ModConfig.get().particleDensityPercent + "%"));
		}).dimensions(10 + slotWidth, row0, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Авто-обновления: ", ModConfig.get().autoAcceptUpdates), button -> {
			ModConfig.get().autoAcceptUpdates = !ModConfig.get().autoAcceptUpdates;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Авто-обновления: ", ModConfig.get().autoAcceptUpdates));
		}).dimensions(10, row1, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Дельта-оверлей: ", ModConfig.get().overlayEnabled), button -> {
			ModConfig.get().overlayEnabled = !ModConfig.get().overlayEnabled;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Дельта-оверлей: ", ModConfig.get().overlayEnabled));
		}).dimensions(10 + slotWidth, row1, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Предпросмотр: ", ModConfig.get().showPreviewBeforeApply), button -> {
			ModConfig.get().showPreviewBeforeApply = !ModConfig.get().showPreviewBeforeApply;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Предпросмотр: ", ModConfig.get().showPreviewBeforeApply));
		}).dimensions(10 + 2 * slotWidth, row1, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Частицы поверх запрета: ", ModConfig.get().forceCustomItemParticles), button -> {
			ModConfig.get().forceCustomItemParticles = !ModConfig.get().forceCustomItemParticles;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Частицы поверх запрета: ", ModConfig.get().forceCustomItemParticles));
		}).dimensions(10 + 3 * slotWidth, row1, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Размеры предметов..."), button -> {
			client.setScreen(new SizeScreen(this));
		}).dimensions(10 + 2 * slotWidth, row0, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Частицы..."), button -> {
			client.setScreen(new ParticleScreen(this));
		}).dimensions(10, row2, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Редактор текстур..."), button -> {
			client.setScreen(new EditorListScreen(this, currentServerKey()));
		}).dimensions(10 + slotWidth, row2, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Предпросмотр обновления"), button -> {
			String key = currentServerKey();

			if (key != null && cache.loadDiffManifest(key).isPresent()) {
				String packId = cache.readMeta(key).map(meta -> meta.basePackId).orElse(null);
				client.setScreen(new DiffScreen(this, client, key, packId != null ? java.util.UUID.fromString(packId) : java.util.UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
			} else if (client.player != null) {
				client.player.sendMessage(Text.literal("Нет сохранённого diff для выбранного сервера."), false);
			}
		}).dimensions(10 + 2 * slotWidth, row2, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(toggleLabel("Запретить серверные паки: ", ModConfig.get().blockServerPacks), button -> {
			ModConfig.get().blockServerPacks = !ModConfig.get().blockServerPacks;
			ModConfig.get().save();
			button.setMessage(toggleLabel("Запретить серверные паки: ", ModConfig.get().blockServerPacks));

			if (ModConfig.get().blockServerPacks) {
				var loader = client.getServerResourcePackProvider();

				if (loader != null) {
					org.example.ronin.serverpackcache.CachedPackManager.removeAllInternal(loader);
				}

				if (client.player != null) {
					client.player.sendMessage(Text.literal("Серверные паки запрещены: загрузка и обновление отключены."), false);
				}
			}
		}).dimensions(10 + 3 * slotWidth, row2, slotWidth - 8, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Очистить кэш"), button -> {
			String key = currentServerKey();

			if (key != null) {
				try {
					cache.deleteServerCache(key);
				} catch (Exception e) {
					org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to clear cache for {}", key, e);
				}

				servers = cache.listServers();
				selected = -1;
			}
		}).dimensions(10 + 3 * slotWidth - 88, row2, 80, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), button -> close())
			.dimensions(width - 88, row2, 80, 20).build());
	}

	private Text toggleLabel(String prefix, boolean value) {
		return Text.literal(prefix + UiHelper.onOff(value));
	}

	private Text enemyGlowLabel() {
		String[] names = {"Выкл", "Враги", "Все игроки"};
		return Text.literal("Подсветка врагов: " + names[Math.floorMod(ModConfig.get().enemyGlowMode, names.length)]);
	}

	private Text trajectoryLabel() {
		String[] names = {"Выкл", "Только я", "Тиммейты", "Все"};
		return Text.literal("Траектории: " + names[Math.floorMod(ModConfig.get().trajectoryMode, names.length)]);
	}

	private String currentServerKey() {
		if (selected >= 0 && selected < servers.size()) {
			return servers.get(selected).serverKey();
		}

		return org.example.ronin.serverpackcache.ServerPackCacheState.currentServerKey();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Elinotpohue — Настройки", width / 2, 15, UiHelper.HEADER_COLOR);

		if (servers.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "Нет кэшированных серверных паков.", LIST_X + 4, LIST_Y + 8, UiHelper.DIM_TEXT_COLOR);
			context.drawTextWithShadow(textRenderer, "Зайдите на сервер — пак появится здесь после первой загрузки.", LIST_X + 4, LIST_Y + 24, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, servers.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxOffset);

		UiHelper.drawPanel(context, LIST_X, LIST_Y, width - 2 * LIST_X, listHeight);

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= servers.size()) {
				break;
			}

			ServerPackCache.CachedServer server = servers.get(index);
			int y = LIST_Y + row * ROW_HEIGHT;
			boolean hovered = UiHelper.inRect(mouseX, mouseY, LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT);
			int background = index == selected ? UiHelper.SELECTED_ROW_COLOR : hovered ? UiHelper.ROW_COLOR : 0;
			context.fill(LIST_X + 1, y + 1, LIST_X + width - 2 * LIST_X - 1, y + ROW_HEIGHT - 1, background);

			context.drawTextWithShadow(textRenderer, "Сервер " + shortKey(server.serverKey()), LIST_X + 8, y + 3, UiHelper.TEXT_COLOR);
			String info = (server.url() != null ? server.url() : "?")
				+ " — " + UiHelper.humanBytes(server.bytes())
				+ ", " + (server.timestamp() > 0 ? new Date(server.timestamp()).toString() : "?");
			context.drawTextWithShadow(textRenderer, info, LIST_X + 8, y + 13, UiHelper.DIM_TEXT_COLOR);
		}
	}

	private String shortKey(String key) {
		return key.length() > 16 ? key.substring(0, 16) + "…" : key;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		int visibleRows = listHeight / ROW_HEIGHT;

		for (int row = 0; row < visibleRows; row++) {
			int index = scrollOffset + row;

			if (index >= servers.size()) {
				break;
			}

			int y = LIST_Y + row * ROW_HEIGHT;

			if (UiHelper.inRect(click.x(), click.y(), LIST_X, y, width - 2 * LIST_X, ROW_HEIGHT)) {
				selected = index;
				return true;
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, servers.size() - visibleRows);
		scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
		if (input.getKeycode() == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE && selected >= 0 && selected < servers.size()) {
			String key = servers.get(selected).serverKey();

			try {
				cache.deleteServerCache(key);
			} catch (Exception e) {
				org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to clear cache for {}", key, e);
			}

			servers = cache.listServers();
			selected = -1;
			return true;
		}

		return super.keyPressed(input);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
