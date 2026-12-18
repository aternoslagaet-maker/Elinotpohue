package org.example.ronin.serverpackcache.relay;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridges the nested Player Relay mod into {@link RelayState}: listed relay
 * players feed the friends-inventory hub, and inventories are requested from
 * Player Relay on a slow round-robin so panels refresh themselves without any
 * command. All calls are guarded — if Player Relay is absent everything
 * degrades to a no-op.
 */
public final class RelayBridge {
	private static final long REQUEST_INTERVAL_MS = 4000;
	private static final Map<String, Long> lastRequest = new ConcurrentHashMap<>();
	private static boolean checked = false;
	private static boolean available = false;
	private static int tickCounter;

	private RelayBridge() {
	}

	public static boolean available() {
		if (!checked) {
			checked = true;

			try {
				Class.forName("dev.hintsystem.playerrelay.ElinotpohueBridge");
				available = true;
			} catch (Throwable t) {
				available = false;
			}
		}

		return available;
	}

	public static void tick(MinecraftClient client) {
		if (client == null || client.player == null || !available()) {
			return;
		}

		tickCounter++;

		if (tickCounter % 20 != 0) {
			return;
		}

		try {
			for (dev.hintsystem.playerrelay.ElinotpohueBridge.BridgePlayer bridge
				: dev.hintsystem.playerrelay.ElinotpohueBridge.listedPlayers()) {
				String uuid = bridge.uuid().toString();
				RelayState.PlayerInfo existing = RelayState.get(uuid);
				RelayState.PlayerInfo info = new RelayState.PlayerInfo();
				info.uuid = uuid;
				info.name = bridge.name();
				info.health = bridge.health();
				info.food = bridge.hunger();
				info.dimension = simplifyDimension(bridge.dimension());
				info.x = bridge.x();
				info.y = bridge.y();
				info.z = bridge.z();
				info.gamemode = existing != null ? existing.gamemode : "?";
				info.xpLevel = existing != null ? existing.xpLevel : 0;
				info.inv = existing != null ? existing.inv : null;
				info.echest = existing != null ? existing.echest : null;
				info.echestShared = existing != null && existing.echestShared;
				RelayState.apply(info);

				long now = System.currentTimeMillis();
				Long last = lastRequest.get(uuid);

				if (last == null || now - last >= REQUEST_INTERVAL_MS) {
					lastRequest.put(uuid, now);
					requestInventory(uuid);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private static void requestInventory(String uuid) {
		try {
			UUID id = UUID.fromString(uuid);

			dev.hintsystem.playerrelay.ElinotpohueBridge.requestInventory(id).whenComplete((stacks, error) -> {
				if (stacks == null) {
					return;
				}

				ItemStack[] inv = new ItemStack[41];

				for (int i = 0; i < 41 && i < stacks.length; i++) {
					inv[i] = stacks[i] != null ? stacks[i] : ItemStack.EMPTY;
				}

				RelayState.PlayerInfo info = RelayState.get(uuid);

				if (info != null) {
					info.inv = inv;
				}
			});
		} catch (Throwable ignored) {
		}
	}

	private static String simplifyDimension(String dimension) {
		if (dimension == null || dimension.isEmpty()) {
			return "";
		}

		int slash = dimension.indexOf(':');

		return slash >= 0 ? dimension.substring(slash + 1) : dimension;
	}
}
