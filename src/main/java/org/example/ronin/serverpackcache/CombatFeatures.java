package org.example.ronin.serverpackcache;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class CombatFeatures {
	private static Object lastWorld;
	private static final Set<Integer> seenTntIds = new HashSet<>();
	private static final Set<Long> seenNotifyBlocks = new HashSet<>();
	private static final int NOTIFY_BLOCK_LIMIT = 512;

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

		double maxDistance = config.enemyGlowDistance;

		if (maxDistance > 0 && self.squaredDistanceTo(player) > maxDistance * maxDistance) {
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

		double maxDistance = config.droppedGlowDistance;

		if (maxDistance > 0 && client.player.squaredDistanceTo(entity) > maxDistance * maxDistance) {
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
		if (org.example.ronin.serverpackcache.Stealth.active()) {
			return 0;
		}

		return enemyGlowColor(entity) | droppedItemGlowColor(entity);
	}

	public static void onEntityAdded(Entity entity) {
		ModConfig config = ModConfig.get();

		if (!config.tntPlacementNotify || org.example.ronin.serverpackcache.Stealth.active()) {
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

	/**
	 * Notification for user-configured block ids (e.g. tnt, chests) when the
	 * server sends a block update placing one of them nearby.
	 */
	public static void onBlockUpdate(BlockPos pos, BlockState state) {
		ModConfig config = ModConfig.get();

		if (!config.tntPlacementNotify || config.notifyBlocks.isEmpty() || org.example.ronin.serverpackcache.Stealth.active()) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.world == null || state == null || state.isAir()) {
			return;
		}

		if (lastWorld != client.world) {
			lastWorld = client.world;
			seenTntIds.clear();
			seenNotifyBlocks.clear();
		}

		String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
		String shortId = Registries.BLOCK.getId(state.getBlock()).getPath();

		if (!matchesNotifyList(config.notifyBlocks, blockId, shortId)) {
			return;
		}

		if (!seenNotifyBlocks.add(pos.asLong())) {
			return;
		}

		if (seenNotifyBlocks.size() > NOTIFY_BLOCK_LIMIT) {
			seenNotifyBlocks.clear();
		}

		if (pos.getSquaredDistance(client.player.getBlockPos()) > 64.0 * 64.0) {
			return;
		}

		client.player.sendMessage(Text.literal("⚠ Поставлен блок " + shortId
			+ " на " + pos.getX() + " " + pos.getY() + " " + pos.getZ()), false);
		TntAlert.play(client, pos);
		BlockNotifyHighlight.add(pos);
	}

	private static boolean matchesNotifyList(java.util.List<String> entries, String blockId, String shortId) {
		for (String raw : entries) {
			String entry = raw.toLowerCase(Locale.ROOT).trim();

			if (entry.isEmpty()) {
				continue;
			}

			if (entry.equals(blockId) || entry.equals(shortId)
				|| entry.equals("minecraft:" + shortId)
				|| (entry.endsWith(":*") && blockId.startsWith(entry.substring(0, entry.length() - 1)))) {
				return true;
			}
		}

		return false;
	}
}
