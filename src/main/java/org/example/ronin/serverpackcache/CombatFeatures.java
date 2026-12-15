package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.text.Text;

import java.util.HashSet;
import java.util.Set;

public final class CombatFeatures {
	private static Object lastWorld;
	private static final Set<Integer> seenTntIds = new HashSet<>();

	private CombatFeatures() {
	}

	public static int enemyGlowColor(Entity entity) {
		ModConfig config = ModConfig.get();

		if (config.enemyGlowMode == 0) {
			return 0;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity self = client.player;

		if (self == null || entity == self || !(entity instanceof PlayerEntity player)) {
			return 0;
		}

		double maxDistance = Math.max(8, config.enemyGlowDistance);

		if (self.squaredDistanceTo(player) > maxDistance * maxDistance) {
			return 0;
		}

		if (Friends.isFriend(player)) {
			return 0;
		}

		if (config.enemyGlowMode == 2) {
			return config.enemyGlowColor;
		}

		if (self.isTeammate(player)) {
			return 0;
		}

		boolean selfHasTeam = self.getScoreboardTeam() != null;
		boolean otherHasTeam = player.getScoreboardTeam() != null;

		if (!selfHasTeam && !otherHasTeam) {
			return 0;
		}

		return config.enemyGlowColor;
	}

	public static int droppedItemGlowColor(Entity entity) {
		ModConfig config = ModConfig.get();

		if (!(entity instanceof ItemEntity item)) {
			return 0;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null) {
			return 0;
		}

		boolean glowAll = config.droppedGlowAll;
		boolean glowSelected = config.droppedGlowEnabled
			&& config.droppedGlowSignatures != null
			&& !config.droppedGlowSignatures.isEmpty();

		if (!glowAll && !glowSelected) {
			return 0;
		}

		double maxDistance = Math.max(8, config.droppedGlowDistance);

		if (client.player.squaredDistanceTo(entity) > maxDistance * maxDistance) {
			return 0;
		}

		if (glowAll) {
			return config.droppedGlowColor;
		}

		return config.droppedGlowSignatures.contains(ItemSignatures.fingerprint(item.getStack()))
			? config.droppedGlowColor
			: 0;
	}

	public static int glowColor(Entity entity) {
		return enemyGlowColor(entity) | droppedItemGlowColor(entity);
	}

	public static void onEntityAdded(Entity entity) {
		ModConfig config = ModConfig.get();

		if (!config.tntPlacementNotify) {
			return;
		}

		boolean tnt = entity instanceof TntEntity;
		boolean cart = entity instanceof TntMinecartEntity;

		if (!tnt && !cart) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.world == null) {
			return;
		}

		if (lastWorld != client.world) {
			lastWorld = client.world;
			seenTntIds.clear();
		}

		if (!seenTntIds.add(entity.getId())) {
			return;
		}

		if (entity.squaredDistanceTo(client.player) > 64.0 * 64.0) {
			return;
		}

		String message = tnt ? "⚠ ТНТ заложено рядом!" : "⚠ Карт с ТНТ рядом!";
		client.player.sendMessage(Text.literal(message), true);
		TntAlert.play(client, entity.getBlockPos());
	}
}
