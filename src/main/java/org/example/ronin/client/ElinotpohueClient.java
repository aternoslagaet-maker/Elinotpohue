package org.example.ronin.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.example.ronin.serverpackcache.ElinotpohueLogger;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackCacheState;
import org.example.ronin.serverpackcache.gui.SettingsScreen;
import org.example.ronin.serverpackcache.particles.ParticleToggle;
import org.lwjgl.glfw.GLFW;

public class ElinotpohueClient implements ClientModInitializer {
	private static KeyBinding settingsKey;
	private static KeyBinding particlesKey;

	@Override
	public void onInitializeClient() {
		ModConfig.get().save();
		ServerPackCacheState.init();
		CachedPackManager.boot(MinecraftClient.getInstance());
		CachedPackManager.verifySnapshotAsync();

		Thread validator = new Thread(() -> new ServerPackCache().validateAll(), "Elinotpohue-CacheValidation");
		validator.setDaemon(true);
		validator.start();

		settingsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.elinotpohue.settings",
			InputUtil.Type.KEYSYM,
			GLFW.GLFW_KEY_B,
			KeyBinding.Category.MISC
		));

		particlesKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.elinotpohue.particles",
			InputUtil.Type.KEYSYM,
			GLFW.GLFW_KEY_O,
			KeyBinding.Category.MISC
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (settingsKey.wasPressed()) {
				if (client.currentScreen == null) {
					client.setScreen(new SettingsScreen(null));
				}
			}

			while (particlesKey.wasPressed()) {
				ParticleToggle.toggle(client);
			}
		});

		ElinotpohueLogger.LOGGER.info("Server pack cache initialized (settings screen on key B)");
	}
}
