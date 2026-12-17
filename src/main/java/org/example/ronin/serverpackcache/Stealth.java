package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Stealth mode toggled by one bind: suppresses every gameplay feature (player
 * and item glow, trajectories, armor/HP labels, TNT timers and alerts, markers,
 * legs HUD, PvP predictor, auto repair, item sizes) and removes the mod's
 * keybinds from the vanilla controls menu, so nothing gameplay-related is
 * visible to screensharing. Resource-pack caching features stay untouched.
 * The bind still works while hidden and the state persists in the config.
 */
public final class Stealth {
	private static final String KEY_PREFIX = "key.elinotpohue.";

	private Stealth() {
	}

	public static boolean active() {
		return ModConfig.get().stealthMode;
	}

	public static void toggle(MinecraftClient client) {
		ModConfig config = ModConfig.get();
		config.stealthMode = !config.stealthMode;
		config.save();

		if (client != null && client.player != null) {
			client.player.sendMessage(Text.literal(
				config.stealthMode ? "Скрытный режим: ВКЛ" : "Скрытный режим: ВЫКЛ"), true);
		}
	}

	/** Replacement for ArrayUtils.clone in the vanilla keybinds list: hides mod binds. */
	public static Object[] filterVisibleKeys(Object[] keys) {
		if (!active() || keys == null) {
			return keys;
		}

		List<Object> visible = new ArrayList<>(keys.length);

		for (Object key : keys) {
			if (key instanceof KeyBinding binding && binding.getId() != null
				&& binding.getId().startsWith(KEY_PREFIX)) {
				continue;
			}

			visible.add(key);
		}

		return visible.toArray();
	}
}
