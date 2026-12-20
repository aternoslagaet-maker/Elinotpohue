package org.example.ronin.serverpackcache.particles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.Box;
import org.example.ronin.serverpackcache.ElinotpohueLogger;
import org.example.ronin.serverpackcache.ServerPackCacheState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class ParticleItemFilter {
	private static final double SEARCH_RADIUS = 3.5;
	private static final Map<UUID, CachedKey> KEY_CACHE = new HashMap<>();
	private static ParticleSettings current;

	private ParticleItemFilter() {
	}

	public record CachedKey(int tick, String key, String displayName) {
	}

	public enum Decision {
		ALLOW,
		CANCEL,
		FORCE_SPAWN
	}

	public static Decision decide(double x, double y, double z) {
		MinecraftClient client = MinecraftClient.getInstance();
		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null || client.world == null) {
			return Decision.ALLOW;
		}

		boolean forceEnabled = org.example.ronin.serverpackcache.ModConfig.get().forceCustomItemParticles;

		if (current == null || !serverKey.equals(currentServerKey)) {
			current = ParticleSettings.load(serverKey);
			currentServerKey = serverKey;
		}

		boolean filterEnabled = current.isFilterEnabled();

		String attributed = attribute(client, x, y, z);

		if (attributed == null) {
			return Decision.ALLOW;
		}

		if (filterEnabled && current.isDisabled(attributed)) {
			return Decision.CANCEL;
		}

		return forceEnabled ? Decision.FORCE_SPAWN : Decision.ALLOW;
	}

	public static boolean shouldCancel(double x, double y, double z) {
		return decide(x, y, z) == Decision.CANCEL;
	}

	private static String currentServerKey;

	public static ParticleSettings currentSettings() {
		String serverKey = ServerPackCacheState.currentServerKey();

		if (current == null || !serverKey.equals(currentServerKey)) {
			current = ParticleSettings.load(serverKey);
			currentServerKey = serverKey;
		}

		return current;
	}

	public static void reload() {
		current = null;
	}

	private static String attribute(MinecraftClient client, double x, double y, double z) {
		Box box = new Box(x - SEARCH_RADIUS, y - SEARCH_RADIUS, z - SEARCH_RADIUS, x + SEARCH_RADIUS, y + SEARCH_RADIUS, z + SEARCH_RADIUS);
		List<LivingEntity> entities = client.world.getEntitiesByType(TypeFilter.instanceOf(LivingEntity.class), box, entity -> true);
		String best = null;
		double bestDistance = Double.MAX_VALUE;

		for (LivingEntity entity : entities) {
			double distance = entity.squaredDistanceTo(x, y, z);

			if (distance >= bestDistance) {
				continue;
			}

			String key = customItemKey(entity);

			if (key != null) {
				best = key;
				bestDistance = distance;
			}
		}

		return best;
	}

	private static String customItemKey(LivingEntity entity) {
		String main = customItemKey(entity, entity.getMainHandStack());
		return main != null ? main : customItemKey(entity, entity.getOffHandStack());
	}

	private static String customItemKey(LivingEntity entity, ItemStack stack) {
		if (stack == null || stack.isEmpty() || !isCustom(stack)) {
			return null;
		}

		CachedKey cached = KEY_CACHE.get(entity.getUuid());
		int tick = entity.age;

		if (cached != null && cached.tick() == tick) {
			return cached.key();
		}

		String key = computeKey(stack);
		String displayName = stack.getName().getString();
		KEY_CACHE.put(entity.getUuid(), new CachedKey(tick, key, displayName));
		currentSettings().observe(key, displayName);

		if (KEY_CACHE.size() > 256) {
			KEY_CACHE.clear();
		}

		return key;
	}

	public static boolean isCustom(ItemStack stack) {
		return stack.contains(DataComponentTypes.CUSTOM_DATA)
			|| stack.contains(DataComponentTypes.CUSTOM_MODEL_DATA)
			|| stack.contains(DataComponentTypes.CUSTOM_NAME);
	}

	private static String computeKey(ItemStack stack) {
		StringBuilder builder = new StringBuilder(Registries.ITEM.getId(stack.getItem()).toString());

		try {
			NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);

			if (customData != null) {
				builder.append("|cd=").append(customData.copyNbt());
			}

			CustomModelDataComponent modelData = stack.get(DataComponentTypes.CUSTOM_MODEL_DATA);

			if (modelData != null) {
				builder.append("|md=").append(modelData.floats()).append(modelData.strings());
			}

			if (stack.contains(DataComponentTypes.CUSTOM_NAME)) {
				builder.append("|cn=").append(Objects.toString(stack.get(DataComponentTypes.CUSTOM_NAME).getString()));
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.debug("Failed to hash item components", e);
		}

		return builder.toString();
	}
}
