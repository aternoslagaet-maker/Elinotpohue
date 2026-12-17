package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

/**
 * Auto-fishing: detects the bobber splash sound near the player's own bobber,
 * reels in, waits for the bobber to disappear and casts again. Purely client
 * side — it only right-clicks with the rod, like a player would.
 */
public final class AutoFishing {
	private static volatile boolean bite = false;
	private static boolean waitingRecast = false;
	private static int ticksSinceReel = 0;

	private AutoFishing() {
	}

	/** Called from SoundSystemMixin for every sound the client plays. */
	public static void onSound(net.minecraft.client.sound.SoundInstance sound) {
		if (bite || !ModConfig.get().autoFishing) {
			return;
		}

		net.minecraft.util.Identifier id = sound.getId();

		if (!"minecraft".equals(id.getNamespace()) || !"entity.fishing_bobber.splash".equals(id.getPath())) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		PlayerEntity player = client != null ? client.player : null;

		if (player == null || player.fishHook == null) {
			return;
		}

		double dx = sound.getX() - player.fishHook.getX();
		double dy = sound.getY() - player.fishHook.getY();
		double dz = sound.getZ() - player.fishHook.getZ();

		if (dx * dx + dy * dy + dz * dz < 16.0) {
			bite = true;
		}
	}

	public static void tick(MinecraftClient client) {
		if (!ModConfig.get().autoFishing || Stealth.active()) {
			bite = false;
			waitingRecast = false;
			return;
		}

		PlayerEntity player = client.player;

		if (player == null || client.interactionManager == null || client.currentScreen != null) {
			bite = false;
			waitingRecast = false;
			return;
		}

		ItemStack held = player.getMainHandStack();

		if (!(held.getItem() instanceof FishingRodItem)) {
			bite = false;
			waitingRecast = false;
			return;
		}

		if (bite) {
			bite = false;
			waitingRecast = true;
			ticksSinceReel = 0;

			if (player.fishHook != null) {
				client.interactionManager.interactItem(player, Hand.MAIN_HAND);
				player.swingHand(Hand.MAIN_HAND);
			}

			return;
		}

		if (waitingRecast) {
			ticksSinceReel++;

			if (ticksSinceReel > 100) {
				waitingRecast = false;
				return;
			}

			if (player.fishHook == null && ticksSinceReel >= 10) {
				client.interactionManager.interactItem(player, Hand.MAIN_HAND);
				player.swingHand(Hand.MAIN_HAND);
				waitingRecast = false;
			}
		} else if (player.fishHook == null) {
			idleTicks++;

			if (idleTicks >= 60) {
				idleTicks = 0;
				client.interactionManager.interactItem(player, Hand.MAIN_HAND);
				player.swingHand(Hand.MAIN_HAND);
			}
		} else {
			idleTicks = 0;
		}
	}

	private static int idleTicks;
}
