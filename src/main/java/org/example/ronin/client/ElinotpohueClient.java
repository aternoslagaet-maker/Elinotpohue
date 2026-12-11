package org.example.ronin.client;

import net.fabricmc.api.ClientModInitializer;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackCacheState;
import org.example.ronin.serverpackcache.ElinotpohueLogger;

public class ElinotpohueClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModConfig.get().save();
		ServerPackCacheState.init();
		new ServerPackCache().validateAll();
		ElinotpohueLogger.LOGGER.info("Server pack cache initialized");
	}
}
