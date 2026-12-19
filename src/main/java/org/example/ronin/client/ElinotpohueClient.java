package org.example.ronin.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.example.ronin.serverpackcache.LegHints;
import org.example.ronin.serverpackcache.LegsCrafts;
import org.example.ronin.serverpackcache.LegsCraftItems;
import org.example.ronin.serverpackcache.LegsHud;
import org.example.ronin.serverpackcache.PvpPredictor;
import org.example.ronin.serverpackcache.PvpPredictorHud;
import org.example.ronin.serverpackcache.ElinotpohueLogger;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackCacheState;
import org.example.ronin.serverpackcache.TrajectoryRenderer;
import org.example.ronin.serverpackcache.XpRepair;
import org.example.ronin.serverpackcache.gui.SettingsScreen;
import org.example.ronin.serverpackcache.gui.RelayScreen;
import org.example.ronin.serverpackcache.relay.RelayManager;
import org.example.ronin.serverpackcache.relay.RelayState;
import org.example.ronin.serverpackcache.particles.ParticleToggle;
import org.lwjgl.glfw.GLFW;

public class ElinotpohueClient implements ClientModInitializer {
	private static final java.util.Map<String, KeyBinding> MOD_KEYS = new java.util.LinkedHashMap<>();

	public static java.util.Map<String, KeyBinding> modKeys() {
		return MOD_KEYS;
	}

	private static KeyBinding settingsKey;
	private static KeyBinding particlesKey;
	private static KeyBinding xpRepairKey;
	private static KeyBinding[] commandKeys;
	private static KeyBinding[] markerKeys;
	private static KeyBinding pieKey;
	private static KeyBinding glowSelectKey;
	private static KeyBinding glowClearKey;
	private static KeyBinding glowAllKey;
	private static KeyBinding relayKey;
	private static KeyBinding markerDropKey;
	private static KeyBinding stealthKey;

	@Override
	public void onInitializeClient() {
		org.example.ronin.serverpackcache.LogNoiseFilter.install();
		ModConfig.get().save();
		ServerPackCacheState.init();
		CachedPackManager.boot(MinecraftClient.getInstance());
		CachedPackManager.verifySnapshotAsync();
		org.example.ronin.serverpackcache.SkinChanger.loadAll();

		Thread validator = new Thread(() -> new ServerPackCache().validateAll(), "Elinotpohue-CacheValidation");
		validator.setDaemon(true);
		validator.start();

		settingsKey = registerKey("key.elinotpohue.settings", GLFW.GLFW_KEY_B);
		particlesKey = registerKey("key.elinotpohue.particles", GLFW.GLFW_KEY_O);
		xpRepairKey = registerKey("key.elinotpohue.xprepair", GLFW.GLFW_KEY_G);

		commandKeys = new KeyBinding[6];

		for (int i = 0; i < commandKeys.length; i++) {
			commandKeys[i] = registerKey("key.elinotpohue.cmd" + (i + 1), GLFW.GLFW_KEY_UNKNOWN);
		}

		pieKey = registerKey("key.elinotpohue.pie", GLFW.GLFW_KEY_RIGHT_BRACKET);
		glowSelectKey = registerKey("key.elinotpohue.glowselect", GLFW.GLFW_KEY_UNKNOWN);
		glowClearKey = registerKey("key.elinotpohue.glowclear", GLFW.GLFW_KEY_UNKNOWN);
		glowAllKey = registerKey("key.elinotpohue.glowall", GLFW.GLFW_KEY_UNKNOWN);
		relayKey = registerKey("key.elinotpohue.relay", GLFW.GLFW_KEY_UNKNOWN);
		markerDropKey = registerKey("key.elinotpohue.markerdrop", GLFW.GLFW_KEY_UNKNOWN);
		stealthKey = registerKey("key.elinotpohue.stealth", GLFW.GLFW_KEY_UNKNOWN);

		applySavedKeyBinds();

		LegHints.init();
		LegsCrafts.init();
		LegsCraftItems.init();
		PvpPredictor.init();
		PvpPredictor.exportTemplate();

		net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((context, tickCounter) -> {
			if (org.example.ronin.serverpackcache.Stealth.active()) {
				return;
			}

			int hudY = PvpPredictorHud.render(context);
			hudY = LegsHud.render(context, hudY);
			org.example.ronin.serverpackcache.FriendsInvHud.render(context, hudY);
			org.example.ronin.serverpackcache.Markers.renderHud(context, clientHeight());
		});

		markerKeys = new KeyBinding[4];
		markerKeys[0] = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.elinotpohue.marker1",
			InputUtil.Type.MOUSE,
			GLFW.GLFW_MOUSE_BUTTON_MIDDLE,
			KeyBinding.Category.MISC
		));

		for (int i = 1; i < markerKeys.length; i++) {
			markerKeys[i] = registerKey("key.elinotpohue.marker" + (i + 1), GLFW.GLFW_KEY_UNKNOWN);
		}

		WorldRenderEvents.AFTER_ENTITIES.register(TrajectoryRenderer::render);
		WorldRenderEvents.AFTER_ENTITIES.register(org.example.ronin.serverpackcache.BlockNotifyHighlight::render);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (settingsKey.wasPressed()) {
				if (client.currentScreen == null) {
					client.setScreen(new SettingsScreen(null));
				}
			}

			while (particlesKey.wasPressed()) {
				ParticleToggle.toggle(client);
			}

			int repairPresses = 0;

			while (xpRepairKey.wasPressed()) {
				repairPresses++;
			}

			XpRepair.tick(client, repairPresses);
			org.example.ronin.serverpackcache.AutoFishing.tick(client);

			for (int i = 0; i < commandKeys.length; i++) {
				KeyBinding key = commandKeys[i];

				while (key != null && key.wasPressed()) {
					fireCommandBind(client, i);
				}
			}

			for (int i = 0; i < markerKeys.length; i++) {
				KeyBinding key = markerKeys[i];

				while (key != null && key.wasPressed()) {
					fireBind(client, ModConfig.get().markerBinds, i, "метка " + (i + 1));
				}
			}

			while (pieKey.wasPressed()) {
				if (client.debugHudEntryList != null) {
					client.debugHudEntryList.toggleF3Enabled();
				}
			}

			while (glowSelectKey.wasPressed()) {
				org.example.ronin.serverpackcache.ItemGlowSelect.pick(client);
			}

			while (glowClearKey.wasPressed()) {
				org.example.ronin.serverpackcache.ItemGlowSelect.clear(client);
			}

			while (glowAllKey.wasPressed()) {
				org.example.ronin.serverpackcache.ItemGlowSelect.toggleAll(client);
			}

			while (relayKey.wasPressed()) {
				if (client.currentScreen == null && client.player != null) {
					client.setScreen(new RelayScreen(null));
				}
			}

			while (markerDropKey.wasPressed()) {
				if (client.player != null && !org.example.ronin.serverpackcache.Stealth.active()) {
					org.example.ronin.serverpackcache.Markers.addHere(client, null);
				}
			}

			while (stealthKey.wasPressed()) {
				org.example.ronin.serverpackcache.Stealth.toggle(client);
			}

			org.example.ronin.serverpackcache.relay.RelayBridge.tick(client);
			org.example.ronin.serverpackcache.ItemSpoof.tick(client);
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			org.example.ronin.serverpackcache.ItemSpoof.onWorldJoin();
			ModConfig config = ModConfig.get();

			if (config.relayAutoHost) {
				RelayManager.host(config.relayPort);
			} else if (!config.relayAutoConnect.isBlank()) {
				RelayManager.connect(config.relayAutoConnect);
			}
		}));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> RelayManager.stop());

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommandManager.literal("erp")
				.then(ClientCommandManager.literal("gui").executes(context -> {
					context.getSource().getClient().execute(() ->
						context.getSource().getClient().setScreen(new RelayScreen(null)));
					return 1;
				}))
				.then(ClientCommandManager.literal("host").executes(context -> {
					ModConfig config = ModConfig.get();
					RelayManager.host(config.relayPort);
					context.getSource().sendFeedback(Text.literal("§7Реле: §f" + RelayManager.statusMessage()));
					return 1;
				}))
				.then(ClientCommandManager.literal("connect")
					.then(ClientCommandManager.argument("адрес", StringArgumentType.string()).executes(context -> {
						String address = StringArgumentType.getString(context, "адрес");
						ModConfig config = ModConfig.get();
						config.relayLastAddress = address;
						config.save();
						RelayManager.connect(address);
						context.getSource().sendFeedback(Text.literal("§7Реле: §f" + RelayManager.statusMessage()));
						return 1;
					})))
				.then(ClientCommandManager.literal("stop").executes(context -> {
					RelayManager.stop();
					context.getSource().sendFeedback(Text.literal("§7Реле остановлено."));
					return 1;
				}))
				.then(ClientCommandManager.literal("packapply").executes(context -> {
				context.getSource().getClient().execute(() -> {
					String key = ServerPackCacheState.currentServerKey();

					if (key != null) {
						org.example.ronin.serverpackcache.PackUpdater.applyDeferredNow(
							context.getSource().getClient(), key);
					}
				});
				return 1;
			}))
			.then(ClientCommandManager.literal("players").executes(context -> {
					context.getSource().sendFeedback(Text.literal(
						"§7В реле (" + RelayState.sorted().size() + "): §f"
							+ RelayState.sorted().stream().map(p -> p.name).reduce((a, b) -> a + ", " + b).orElse("—")));
					return 1;
				}))
		));

		ElinotpohueLogger.LOGGER.info("Server pack cache initialized (settings screen on key B) [reload-suppression v5]");
	}

	private static KeyBinding registerKey(String name, int defaultKey) {
		KeyBinding binding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			name,
			InputUtil.Type.KEYSYM,
			defaultKey,
			KeyBinding.Category.MISC
		));
		MOD_KEYS.put(name, binding);
		return binding;
	}

	private static void applySavedKeyBinds() {
		ModConfig config = ModConfig.get();

		for (java.util.Map.Entry<String, KeyBinding> entry : MOD_KEYS.entrySet()) {
			KeyBinding binding = entry.getValue();
			String saved = config.keyBinds.get(entry.getKey());

			if (saved == null) {
				continue;
			}

			try {
				binding.setBoundKey(InputUtil.fromTranslationKey(saved));
			} catch (Exception ignored) {
			}
		}

		KeyBinding.updateKeysByCode();
	}

	private static int clientHeight() {
		return MinecraftClient.getInstance().getWindow().getScaledHeight();
	}

	private static void fireCommandBind(MinecraftClient client, int index) {
		fireBind(client, ModConfig.get().commandBinds, index, "команда " + (index + 1));
	}

	private static void fireBind(MinecraftClient client, String[] binds, int index, String label) {
		String command = binds != null && index < binds.length ? binds[index] : null;

		if (command == null || command.isBlank()) {
			if (client.player != null) {
				client.player.sendMessage(Text.literal(
					"Бинд не задан: Настройки (B) → Бой и мир → «Бинды команд и меток...»"
				), true);
			}

			return;
		}

		if (client.player == null || client.getNetworkHandler() == null) {
			return;
		}

		String trimmed = command.trim();

		if (trimmed.startsWith("/")) {
			trimmed = trimmed.substring(1);
		}

		client.getNetworkHandler().sendChatCommand(trimmed);
	}
}
