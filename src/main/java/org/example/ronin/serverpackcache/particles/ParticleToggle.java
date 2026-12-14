package org.example.ronin.serverpackcache.particles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;

import java.util.concurrent.ThreadLocalRandom;

/**
 * The mod's own particle switch, independent of optimizers like Helium: a
 * master off toggle and a spawn density percentage, both bindable to a key.
 */
public final class ParticleToggle {
	private static final int[] DENSITY_STEPS = {100, 75, 50, 25, 0};
	private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> false);

	private ParticleToggle() {
	}

	public static boolean isOff() {
		return ModConfig.get().particlesOff;
	}

	public static boolean bypass() {
		return BYPASS.get();
	}

	public static void runWithBypass(Runnable action) {
		BYPASS.set(true);

		try {
			action.run();
		} finally {
			BYPASS.set(false);
		}
	}

	public static boolean densitySkips() {
		int percent = Math.max(0, Math.min(100, ModConfig.get().particleDensityPercent));
		return percent < 100 && ThreadLocalRandom.current().nextInt(100) >= percent;
	}

	public static void toggle(MinecraftClient client) {
		ModConfig config = ModConfig.get();
		config.particlesOff = !config.particlesOff;
		config.save();

		if (client != null && client.player != null) {
			client.player.sendMessage(Text.literal(
				config.particlesOff ? "Частицы: ВЫКЛ" : "Частицы: ВКЛ" + densitySuffix()
			), true);
		}
	}

	public static void cycleDensity(MinecraftClient client) {
		ModConfig config = ModConfig.get();
		int index = 0;

		for (int i = 0; i < DENSITY_STEPS.length; i++) {
			if (DENSITY_STEPS[i] == config.particleDensityPercent) {
				index = i;
				break;
			}
		}

		config.particleDensityPercent = DENSITY_STEPS[(index + 1) % DENSITY_STEPS.length];
		config.save();

		if (client != null && client.player != null) {
			client.player.sendMessage(Text.literal(
				"Плотность частиц: " + config.particleDensityPercent + "%"
					+ (config.particleDensityPercent == 0 ? " (все выключены)" : "")
			), true);
		}
	}

	private static String densitySuffix() {
		int percent = Math.max(0, Math.min(100, ModConfig.get().particleDensityPercent));
		return percent < 100 ? " (плотность " + percent + "%)" : "";
	}
}
