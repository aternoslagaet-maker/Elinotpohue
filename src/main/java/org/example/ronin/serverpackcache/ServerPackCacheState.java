package org.example.ronin.serverpackcache;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.example.ronin.mixin.ClientCommonNetworkHandlerAccessor;

public final class ServerPackCacheState {
	private static volatile String currentServerKey;
	private static volatile boolean configurationActive;
	private static volatile boolean playActive;

	private ServerPackCacheState() {
	}

	public static String currentServerKey() {
		return currentServerKey;
	}

	/**
	 * True while the connection is in the CONFIGURATION or PLAY phase, the only
	 * phases where the resource_pack serverbound packet is registered. The loader
	 * is initialized by ConnectScreen before the LOGIN phase starts, so vanilla
	 * can otherwise fire ACCEPTED/finish packets for leftover entries while the
	 * protocol is still in LOGIN, which kills the connection with
	 * "EncoderException: Sending unknown packet".
	 */
	public static boolean canSendStatusPackets() {
		return configurationActive || playActive;
	}

	/** True while the connection is still in the CONFIGURATION phase (login flow). */
	public static boolean isConfigurationActive() {
		return configurationActive && !playActive;
	}

	public static String keyFor(ServerInfo entry) {
		if (entry != null && entry.address != null && !entry.address.isBlank()) {
			return HashUtil.sha1Hex(entry.address);
		}

		return null;
	}

	private static String keyFor(MinecraftClient client) {
		return keyFor(client.getCurrentServerEntry());
	}

	public static void init() {
		ClientConfigurationConnectionEvents.INIT.register((handler, client) -> {
			ServerInfo info = ((ClientCommonNetworkHandlerAccessor) (Object) handler).elinotpohue$getServerInfo();
			currentServerKey = keyFor(info);
			configurationActive = true;
			playActive = false;
			ElinotpohueLogger.LOGGER.info("Configuration phase started, server key = {}", currentServerKey);
		});
		ClientConfigurationConnectionEvents.READY.register((handler, client) -> {
			ServerResourcePackManager manager = CachedPackManager.currentManager();

			if (manager != null) {
				CachedPackManager.configurationFinished(manager);
			}
		});
		ClientConfigurationConnectionEvents.DISCONNECT.register((handler, client) -> {
			configurationActive = false;
			CachedPackManager.resetSession();
			currentServerKey = null;
			CachedPackManager.disconnectCleanup();
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			configurationActive = false;
			playActive = true;
			currentServerKey = keyFor(client);
			ServerPackInterceptor.onPlayJoin(client);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			playActive = false;
			CachedPackManager.resetSession();
			currentServerKey = null;
			CachedPackManager.disconnectCleanup();
		});
	}

	public static void setCurrentServerKey(String key) {
		currentServerKey = key;
	}
}
