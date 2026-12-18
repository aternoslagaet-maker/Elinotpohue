package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.ServerPackCache;

import java.util.Date;
import java.util.List;

public class SettingsScreen extends Screen {
	private static final int TABS_X = 10;
	private static final int TABS_W = 120;
	private static final int CONTENT_X = TABS_X + TABS_W + 10;
	private static final int LIST_Y = 40;
	private static final int ROW_HEIGHT = 20;

	private final Screen parent;
	private final ServerPackCache cache = new ServerPackCache();
	private List<ServerPackCache.CachedServer> servers;
	private int selected = -1;
	private int scrollOffset = 0;
	private int listHeight;
	private int tab = 0;
	private static final String[] TABS = {"Сервер-паки", "Бой и мир", "Частицы"};

	public SettingsScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Настройки"));
		this.parent = parent;
		this.servers = cache.listServers();
	}

	@Override
	protected void init() {
		boolean stealth = org.example.ronin.serverpackcache.Stealth.active();

		if (stealth) {
			initStealth();
			return;
		}

		for (int i = 0; i < TABS.length; i++) {
			final int index = i;
			addDrawableChild(new SodiumButton(TABS_X, LIST_Y + i * 26, TABS_W - 10, 22, Text.literal((tab == i ? "▶ " : "") + TABS[i]), button -> {
				tab = index;
				rebuild();
			}));
		}

		int contentWidth = width - CONTENT_X - 20;
		int colWidth = Math.max(110, (contentWidth - 10) / 2);
		int y = tab == 0 ? 112 : LIST_Y;

		if (tab == 0) {
			addToggle(y, contentWidth, colWidth, "Авто-обновления: ", value -> ModConfig.get().autoAcceptUpdates = value, () -> ModConfig.get().autoAcceptUpdates);
			addToggle(y, contentWidth, colWidth, "Дельта-оверлей: ", value -> {
			try {
				ModConfig.get().overlayEnabled = value;
				String key = currentServerKey();

				if (value && key != null) {
					try {
						var base = cache.basePath(key);
						var latest = cache.latestVersionPath(key);

						if (java.nio.file.Files.isRegularFile(base) && latest.isPresent()) {
							cache.rebuildOverlay(key,
								org.example.ronin.serverpackcache.OverlayBuilder.changedPaths(base, latest.get()));

							if (client != null && client.player != null) {
								client.player.sendMessage(Text.literal("Дельта-оверлей собран (" + latest.get().getFileName() + ")."), false);
							}
						} else if (client != null && client.player != null) {
							client.player.sendMessage(Text.literal("Нет базовой или последней версии пака в кэше — оверлей не собрать."), false);
						}
					} catch (Exception e) {
						org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to rebuild delta overlay for {}", key, e);
					}
				}

				var manager = org.example.ronin.serverpackcache.CachedPackManager.currentManager();

				if (manager != null) {
					org.example.ronin.serverpackcache.ServerPackInterceptor.ensureOverlays(manager);
					org.example.ronin.serverpackcache.ServerPackStates.firePackChanged(manager);
				}

				if (client != null) {
					client.reloadResources();
				}
			} catch (Exception e) {
				org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to toggle delta overlay", e);
			}
			}, () -> ModConfig.get().overlayEnabled);
			y += 26;
			addToggle(y, contentWidth, colWidth, "Предпросмотр: ", value -> ModConfig.get().showPreviewBeforeApply = value, () -> ModConfig.get().showPreviewBeforeApply);
			addToggle(y, contentWidth, colWidth, "Частицы поверх запрета: ", value -> ModConfig.get().forceCustomItemParticles = value, () -> ModConfig.get().forceCustomItemParticles);
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Предпросмотр обновления"), button -> {
				String key = currentServerKey();

				if (key != null && cache.loadDiffManifest(key).isPresent()) {
					String packId = cache.readMeta(key).map(meta -> meta.basePackId).orElse(null);
					client.setScreen(new DiffScreen(this, client, key, packId != null ? java.util.UUID.fromString(packId) : java.util.UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
				} else if (client.player != null) {
					client.player.sendMessage(Text.literal("Нет сохранённого diff для выбранного сервера."), false);
				}
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, toggleLabel("Запретить серверные паки: ", ModConfig.get().blockServerPacks), button -> {
				ModConfig.get().blockServerPacks = !ModConfig.get().blockServerPacks;
				ModConfig.get().save();
				button.setMessage(toggleLabel("Запретить серверные паки: ", ModConfig.get().blockServerPacks));

				if (!ModConfig.get().blockServerPacks) {
					org.example.ronin.serverpackcache.CachedPackManager.resetDeclinedNow();
				}

				if (ModConfig.get().blockServerPacks) {
					var loader = client.getServerResourcePackProvider();

					if (loader != null) {
						org.example.ronin.serverpackcache.CachedPackManager.removeAllInternal(loader);
					}

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Серверные паки запрещены: загрузка и обновление отключены."), false);
					}
				}
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Проверить обновление пака"), button -> {
				String key = currentServerKey();

				if (key != null) {
					button.active = false;
					button.setMessage(Text.literal("Проверяю..."));
					org.example.ronin.serverpackcache.PackUpdater.checkAsync(client, key, false, true);
				} else if (client.player != null) {
					client.player.sendMessage(Text.literal("Нет выбранного сервера."), false);
				}
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Применить новый пак"), button -> {
				String key = currentServerKey();

				if (key != null) {
					org.example.ronin.serverpackcache.PackUpdater.applyDeferredNow(client, key);
				} else if (client.player != null) {
					client.player.sendMessage(Text.literal("Нет выбранного сервера."), false);
				}
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Очистить кэш выбранного"), button -> {
				String key = currentServerKey();

				if (key != null) {
					String packId = cache.readMeta(key).map(meta -> meta.basePackId).orElse(null);
					org.example.ronin.serverpackcache.CachedPackManager.purgeVanillaDownloadCache(packId);

					try {
						cache.deleteServerCache(key);
					} catch (Exception e) {
						org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to clear cache for {}", key, e);
					}

					servers = cache.listServers();
					selected = -1;
				}
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Леги..."), button -> {
				client.setScreen(new LegsScreen(this));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Хаб лег..."), button -> {
				client.setScreen(new HubConfigScreen(this));
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Реле инвентарей..."), button -> {
				client.setScreen(new RelayScreen(this));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Клавиши мода..."), button -> {
				client.setScreen(new KeysScreen(this));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Порядок: сервер-пак снизу: " + (ModConfig.get().serverPackBottom ? "Вкл" : "Выкл")), button -> {
				ModConfig.get().serverPackBottom = !ModConfig.get().serverPackBottom;
				ModConfig.get().save();
				button.setMessage(Text.literal("Порядок: сервер-пак снизу: " + (ModConfig.get().serverPackBottom ? "Вкл" : "Выкл")));

				if (client != null && client.world != null) {
					client.reloadResources();
				}
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Скрытный режим: " + (ModConfig.get().stealthMode ? "ВКЛ" : "выкл")), button -> {
				ModConfig.get().stealthMode = !ModConfig.get().stealthMode;
				ModConfig.get().save();
				button.setMessage(Text.literal("Скрытный режим: " + (ModConfig.get().stealthMode ? "ВКЛ" : "выкл")));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Редактор текстур..."), button -> {
				client.setScreen(new EditorListScreen(this, currentServerKey()));
			}));
		} else if (tab == 1) {
			y = addToggle(y, contentWidth, colWidth, "Авто-рыбалка: ", value -> ModConfig.get().autoFishing = value, () -> ModConfig.get().autoFishing);
			y = addToggle(y, contentWidth, colWidth, "Скрывать поплавок: ", value -> ModConfig.get().hideFishingBobber = value, () -> ModConfig.get().hideFishingBobber);

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Скины (локально)..."), button -> {
				client.setScreen(new SkinChangerScreen(this));
			}));
			y += 26;
			y = addCycler(y, contentWidth, colWidth, "Подсветка врагов: ", 3, () -> ModConfig.get().enemyGlowMode, value -> ModConfig.get().enemyGlowMode = value, ENEMY_GLOW_NAMES);
			y = addCycler(y, contentWidth, colWidth, "Траектории: ", 4, () -> ModConfig.get().trajectoryMode, value -> ModConfig.get().trajectoryMode = value, TRAJECTORY_NAMES);
			y = addToggle(y, contentWidth, colWidth, "Таймер ТНТ: ", value -> ModConfig.get().tntTimerEnabled = value, () -> ModConfig.get().tntTimerEnabled);
			y = addToggle(y, contentWidth, colWidth, "Уведом. ТНТ: ", value -> ModConfig.get().tntPlacementNotify = value, () -> ModConfig.get().tntPlacementNotify);
			y = addToggle(y, contentWidth, colWidth, "Подсветка выбранных: ", value -> ModConfig.get().droppedGlowEnabled = value, () -> ModConfig.get().droppedGlowEnabled);

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Выбрано предметов: " + ModConfig.get().droppedGlowSignatures.size() + " (очистить)"), button -> {
				ModConfig.get().droppedGlowSignatures.clear();
				ModConfig.get().save();
				button.setMessage(Text.literal("Выбрано предметов: 0 (очистить)"));
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Режим всё: " + (ModConfig.get().droppedGlowAll ? "Вкл" : "Выкл")), button -> {
				ModConfig.get().droppedGlowAll = !ModConfig.get().droppedGlowAll;
				ModConfig.get().save();
				button.setMessage(Text.literal("Режим всё: " + (ModConfig.get().droppedGlowAll ? "Вкл" : "Выкл")));
			}));
			y += 26;

			int[] itemDistances = {16, 32, 64, 0};
			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Дистанция предметов: " + (ModConfig.get().droppedGlowDistance <= 0 ? "всегда" : ModConfig.get().droppedGlowDistance + " блоков")), button -> {
				int idx = 0;

				for (int i = 0; i < itemDistances.length; i++) {
					if (itemDistances[i] == ModConfig.get().droppedGlowDistance) {
						idx = i;
						break;
					}
				}

				int next = itemDistances[(idx + 1) % itemDistances.length];
				ModConfig.get().droppedGlowDistance = next;
				ModConfig.get().save();
				button.setMessage(Text.literal("Дистанция предметов: " + (next <= 0 ? "всегда" : next + " блоков")));
			}));

			int[] glowDistances = {32, 48, 64, 128, 0};
			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Дистанция подсветки: " + (ModConfig.get().enemyGlowDistance <= 0 ? "всегда" : ModConfig.get().enemyGlowDistance + " блоков")), button -> {
				int idx = 0;

				for (int i = 0; i < glowDistances.length; i++) {
					if (glowDistances[i] == ModConfig.get().enemyGlowDistance) {
						idx = i;
						break;
					}
				}

				int next = glowDistances[(idx + 1) % glowDistances.length];
				ModConfig.get().enemyGlowDistance = next;
				ModConfig.get().save();
				button.setMessage(Text.literal("Дистанция подсветки: " + (next <= 0 ? "всегда" : next + " блоков")));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Размеры предметов..."), button -> {
				client.setScreen(new SizeScreen(this));
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Бинды команд и меток..."), button -> {
				client.setScreen(new BindsScreen(this));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Друзья..."), button -> {
				client.setScreen(new FriendsScreen(this));
			}));

			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Мои метки..."), button -> {
				client.setScreen(new MarkersScreen(this));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Блоки-уведомления (" + ModConfig.get().notifyBlocks.size() + ")..."), button -> {
				client.setScreen(new BlockNotifyScreen(this));
			}));
			y += 26;

			y = addToggle(y, contentWidth, colWidth, "Прогноз брони: ", value -> ModConfig.get().armorPreviewEnabled = value, () -> ModConfig.get().armorPreviewEnabled);

			addDrawableChild(new SodiumButton(CONTENT_X, y + 26, colWidth, 20, Text.literal("Громкость ТНТ: " + (int) ModConfig.get().tntAlertVolume + "%"), button -> {
				float[] steps = {0.0F, 25.0F, 50.0F, 75.0F, 100.0F, 150.0F, 200.0F};
				int idx = 0;

				for (int i = 0; i < steps.length; i++) {
					if (Math.abs(steps[i] - ModConfig.get().tntAlertVolume) < 0.01F) {
						idx = i;
						break;
					}
				}

				float next = steps[(idx + 1) % steps.length];
				ModConfig.get().tntAlertVolume = next;
				ModConfig.get().save();
				button.setMessage(Text.literal("Громкость ТНТ: " + (int) next + "%"));
			}));
			addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y + 26, colWidth, 20, Text.literal("Звук ТНТ: " + org.example.ronin.serverpackcache.TntAlert.SOUND_NAMES[Math.floorMod(ModConfig.get().tntAlertSound, org.example.ronin.serverpackcache.TntAlert.SOUND_NAMES.length)]), button -> {
				ModConfig.get().tntAlertSound = Math.floorMod(ModConfig.get().tntAlertSound + 1, org.example.ronin.serverpackcache.TntAlert.SOUND_NAMES.length);
				ModConfig.get().save();
				button.setMessage(Text.literal("Звук ТНТ: " + org.example.ronin.serverpackcache.TntAlert.SOUND_NAMES[Math.floorMod(ModConfig.get().tntAlertSound, org.example.ronin.serverpackcache.TntAlert.SOUND_NAMES.length)]));
			}));
			y += 52;
		} else {
			y = addToggle(y, contentWidth, colWidth, "Частицы: ", value -> ModConfig.get().particlesOff = !value, () -> !ModConfig.get().particlesOff);

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Плотность частиц: " + ModConfig.get().particleDensityPercent + "%"), button -> {
				org.example.ronin.serverpackcache.particles.ParticleToggle.cycleDensity(client);
				button.setMessage(Text.literal("Плотность частиц: " + ModConfig.get().particleDensityPercent + "%"));
			}));
			y += 26;

			addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Фильтр частиц..."), button -> {
				client.setScreen(new ParticleScreen(this));
			}));
		}

		listHeight = 64;

		addDrawableChild(new SodiumButton(width - 88, height - 30, 80, 20, Text.literal("Готово"), button -> close()));
	}

	/**
	 * Stealth mode exposes only the pack-check/apply controls: everything else
	 * (tabs, toggles, feature screens) stays hidden while it is active.
	 */
	private void initStealth() {
		int contentWidth = width - CONTENT_X - 20;
		int colWidth = Math.max(110, (contentWidth - 10) / 2);
		int y = 40;

		addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Проверить обновление пака"), button -> {
			String key = currentServerKey();

			if (key != null) {
				button.active = false;
				button.setMessage(Text.literal("Проверяю..."));
				org.example.ronin.serverpackcache.PackUpdater.checkAsync(client, key, false, true);
			} else if (client.player != null) {
				client.player.sendMessage(Text.literal("Нет выбранного сервера."), false);
			}
		}));

		addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Применить новый пак"), button -> {
			String key = currentServerKey();

			if (key != null) {
				org.example.ronin.serverpackcache.PackUpdater.applyDeferredNow(client, key);
			} else if (client.player != null) {
				client.player.sendMessage(Text.literal("Нет выбранного сервера."), false);
			}
		}));
		y += 26;

		addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Очистить кэш выбранного"), button -> {
			String key = currentServerKey();

			if (key != null) {
				String packId = cache.readMeta(key).map(meta -> meta.basePackId).orElse(null);
				org.example.ronin.serverpackcache.CachedPackManager.purgeVanillaDownloadCache(packId);

				try {
					cache.deleteServerCache(key);
				} catch (Exception e) {
					org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to clear cache for {}", key, e);
				}

				servers = cache.listServers();
				selected = -1;
			}
		}));

		addDrawableChild(new SodiumButton(CONTENT_X + colWidth + 10, y, colWidth, 20, Text.literal("Порядок: сервер-пак снизу: " + (ModConfig.get().serverPackBottom ? "Вкл" : "Выкл")), button -> {
			ModConfig.get().serverPackBottom = !ModConfig.get().serverPackBottom;
			ModConfig.get().save();
			button.setMessage(Text.literal("Порядок: сервер-пак снизу: " + (ModConfig.get().serverPackBottom ? "Вкл" : "Выкл")));

			if (client != null && client.world != null) {
				client.reloadResources();
			}
		}));
		y += 26;

		addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal("Скрытный режим: ВКЛ"), button -> {
			ModConfig.get().stealthMode = false;
			ModConfig.get().save();
			rebuild();
		}));

		listHeight = 0;

		addDrawableChild(new SodiumButton(width - 88, height - 30, 80, 20, Text.literal("Готово"), button -> close()));
	}

	private static final String[] ENEMY_GLOW_NAMES = {"Выкл", "Враги", "Все игроки"};
	private static final String[] TRAJECTORY_NAMES = {"Выкл", "Только я", "Тиммейты", "Все"};

	private interface ToggleGet {
		boolean get();
	}

	private interface ToggleSet {
		void set(boolean value);
	}

	private interface IntGet {
		int get();
	}

	private interface IntSet {
		void set(int value);
	}

	private int addToggle(int y, int contentWidth, int colWidth, String prefix, ToggleSet setter, ToggleGet getter) {
		addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, toggleLabel(prefix, getter.get()), button -> {
			setter.set(!getter.get());
			ModConfig.get().save();
			button.setMessage(toggleLabel(prefix, getter.get()));
		}));
		return y + 26;
	}

	private int addCycler(int y, int contentWidth, int colWidth, String prefix, int count, IntGet getter, IntSet setter, String[] names) {
		addDrawableChild(new SodiumButton(CONTENT_X, y, colWidth, 20, Text.literal(prefix + names[Math.floorMod(getter.get(), count)]), button -> {
			setter.set((getter.get() + 1) % count);
			ModConfig.get().save();
			button.setMessage(Text.literal(prefix + names[Math.floorMod(getter.get(), count)]));
		}));
		return y + 26;
	}

	private void rebuild() {
		clearChildren();
		init();
	}

	private Text toggleLabel(String prefix, boolean value) {
		return Text.literal(prefix + UiHelper.onOff(value));
	}

	private String currentServerKey() {
		if (selected >= 0 && selected < servers.size()) {
			return servers.get(selected).serverKey();
		}

		return org.example.ronin.serverpackcache.ServerPackCacheState.currentServerKey();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawTextWithShadow(textRenderer, "Elinotpohue", 12, 9, UiHelper.SODIUM_TEXT);
		context.drawTextWithShadow(textRenderer, "Настройки", CONTENT_X, 9, UiHelper.SODIUM_ACCENT);

		super.render(context, mouseX, mouseY, delta);

		if (!org.example.ronin.serverpackcache.Stealth.active() && tab == 0 && !servers.isEmpty()) {
			int contentWidth = width - CONTENT_X - 20;
			int panelHeight = listHeight;
			UiHelper.drawPanel(context, CONTENT_X, listTopY(), contentWidth, panelHeight);

			int visibleRows = panelHeight / ROW_HEIGHT;
			int maxOffset = Math.max(0, servers.size() - visibleRows);
			scrollOffset = Math.min(scrollOffset, maxOffset);

			for (int row = 0; row < visibleRows; row++) {
				int index = scrollOffset + row;

				if (index >= servers.size()) {
					break;
				}

				ServerPackCache.CachedServer server = servers.get(index);
				int y = listTopY() + row * ROW_HEIGHT;
				boolean hovered = UiHelper.inRect(mouseX, mouseY, CONTENT_X, y, contentWidth, ROW_HEIGHT);
				int background = index == selected ? UiHelper.SELECTED_ROW_COLOR : hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW;
				context.fill(CONTENT_X + 1, y + 1, CONTENT_X + contentWidth - 1, y + ROW_HEIGHT - 1, background);

				context.drawTextWithShadow(textRenderer, "Сервер " + shortKey(server.serverKey()), CONTENT_X + 8, y + 3, UiHelper.SODIUM_TEXT);
				String info = (server.url() != null ? server.url() : "?")
					+ " — " + UiHelper.humanBytes(server.bytes())
					+ ", " + (server.timestamp() > 0 ? new Date(server.timestamp()).toString() : "?");
				context.drawTextWithShadow(textRenderer, trim(info, contentWidth - 20), CONTENT_X + 8, y + 12, UiHelper.SODIUM_DIM);
			}
		} else if (tab == 0) {
			context.drawTextWithShadow(textRenderer, "Нет кэшированных серверных паков.", CONTENT_X, listTopY() + 8, UiHelper.SODIUM_DIM);
			context.drawTextWithShadow(textRenderer, "Зайдите на сервер — пак появится здесь после первой загрузки.", CONTENT_X, listTopY() + 22, UiHelper.SODIUM_DIM);
		}
	}

	private int listTopY() {
		return 40;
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

	private String shortKey(String key) {
		return key.length() > 16 ? key.substring(0, 16) + "…" : key;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		if (tab == 0 && !servers.isEmpty()) {
			int contentWidth = width - CONTENT_X - 20;
			int panelHeight = Math.max(listHeight, 60);
			int visibleRows = panelHeight / ROW_HEIGHT;

			for (int row = 0; row < visibleRows; row++) {
				int index = scrollOffset + row;

				if (index >= servers.size()) {
					break;
				}

				int y = listTopY() + row * ROW_HEIGHT;

				if (UiHelper.inRect(click.x(), click.y(), CONTENT_X, y, contentWidth, ROW_HEIGHT)) {
					selected = index;
					return true;
				}
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (tab == 0 && !servers.isEmpty()) {
			int panelHeight = Math.max(listHeight, 60);
			int visibleRows = panelHeight / ROW_HEIGHT;
			int maxOffset = Math.max(0, servers.size() - visibleRows);
			scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		}

		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
		if (input.getKeycode() == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE && selected >= 0 && selected < servers.size()) {
			String key = servers.get(selected).serverKey();
			String packId = cache.readMeta(key).map(meta -> meta.basePackId).orElse(null);
			org.example.ronin.serverpackcache.CachedPackManager.purgeVanillaDownloadCache(packId);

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
