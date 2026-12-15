package org.example.ronin.mixin;

import com.google.common.hash.HashCode;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import net.minecraft.util.Downloader;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.example.ronin.serverpackcache.ElinotpohueLogger;
import org.example.ronin.serverpackcache.ServerPackStates;
import org.example.ronin.serverpackcache.ServerPackInterceptor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.net.URL;
import java.nio.file.Path;
import java.util.Collection;
import java.util.UUID;

@Mixin(ServerResourcePackManager.class)
public abstract class ServerResourcePackManagerMixin {
	@Inject(method = "update", at = @At("HEAD"))
	private void elinotpohue$sweepUnpushedPacks(CallbackInfo ci) {
		CachedPackManager.sweepIncomingPacks((ServerResourcePackManager) (Object) this);
	}

	@Inject(
		method = "addResourcePack(Ljava/util/UUID;Ljava/net/URL;Lcom/google/common/hash/HashCode;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void elinotpohue$onPushPack(UUID id, URL url, @Nullable HashCode hash, CallbackInfo ci) {
		ServerResourcePackManager manager = (ServerResourcePackManager) (Object) this;

		if (org.example.ronin.serverpackcache.ModConfig.get().blockServerPacks) {
			ServerPackStates.reportDeclined(manager, id);
			ci.cancel();
			return;
		}

		if (ServerPackStates.isDeclined(manager)) {
			ElinotpohueLogger.LOGGER.info("Acceptance status was DECLINED; resetting so packs flow again");
			ServerPackStates.resetDeclined(manager);
		}

		ServerPackInterceptor.onIncomingPush(id);

		if (hash != null) {
			Path cached = ServerPackInterceptor.cachedPackFile(id, hash.toString());

			if (cached != null) {
				ElinotpohueLogger.LOGGER.info("CACHE HIT: serving pack {} from {} instead of downloading", id, cached);
				ServerPackStates.reportAccepted(manager, id);

				PackEntryAccessor entry = ServerPackStates.findEntry(manager, id);

				if (entry == null) {
					manager.addResourcePack(id, cached);
					entry = ServerPackStates.findEntry(manager, id);
					ServerPackInterceptor.ensureOverlays(manager);
				}

				if (entry != null && !entry.elinotpohue$isAccepted()) {
					entry.elinotpohue$setAccepted(true);
					ServerPackStates.firePackChanged(manager);
				} else {
					ServerPackStates.reportApplied(manager, id);
				}

				ci.cancel();
			}
		}

		if (!ci.isCancelled()) {
			CachedPackManager.markBatchPending();
		}
	}

	@Inject(method = "onDownload", at = @At("RETURN"))
	private void elinotpohue$afterDownload(Collection<?> packs, Downloader.DownloadResult result, CallbackInfo ci) {
		CachedPackManager.afterBatch(!result.failed().isEmpty(), (ServerResourcePackManager) (Object) this, packs);
	}

	@Inject(method = "removeAll", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$keepPacksAcrossSessions(CallbackInfo ci) {
		if (!CachedPackManager.isInternalRemove()) {
			ElinotpohueLogger.LOGGER.info("Keeping live server packs across disconnect (cache)");
			ServerPackStates.resetDeclined((ServerResourcePackManager) (Object) this);
			ci.cancel();
		}
	}
}
