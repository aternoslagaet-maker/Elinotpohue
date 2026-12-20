package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.example.ronin.serverpackcache.ElinotpohueLogger;
import org.example.ronin.serverpackcache.ServerPackCacheState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Mixin(ServerResourcePackLoader.class)
public abstract class ServerResourcePackLoaderMixin {
	@Inject(method = "reload(Lnet/minecraft/client/resource/server/ReloadScheduler$ReloadContext;)V", at = @At("HEAD"))
	private void elinotpohue$snapshotOnReload(ReloadScheduler.ReloadContext context, CallbackInfo ci) {
		CachedPackManager.snapshotOnReload();
	}

	@Redirect(
		method = "reload(Lnet/minecraft/client/resource/server/ReloadScheduler$ReloadContext;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MinecraftClient;reloadResources()Ljava/util/concurrent/CompletableFuture;")
	)
	private CompletableFuture<Void> elinotpohue$suppressStartupReload(MinecraftClient instance) {
		if (CachedPackManager.shouldSuppressServerPackReload()) {
			return CompletableFuture.completedFuture(null);
		}

		return instance.reloadResources()
			.thenRun(CachedPackManager::recordLoadedPacks)
			.exceptionally(ex -> {
				ElinotpohueLogger.LOGGER.warn("Server pack resource reload failed", ex);

				return null;
			});
	}

	@Inject(method = "initWorldPack", at = @At("HEAD"))
	private void elinotpohue$clearServerPacksForWorld(CallbackInfo ci) {
		CachedPackManager.invalidateLoadedPacks();
		CachedPackManager.removeAllInternal((ServerResourcePackLoader) (Object) this);
	}

	/**
	 * The loader is initialized by ConnectScreen before the connection enters the
	 * LOGIN phase, and init synchronously fires ACCEPTED (acceptAll) for leftover
	 * entries; the async update can also fire finish packets for discarded
	 * entries while the connection is still not in CONFIGURATION/PLAY. Those
	 * packets are not registered in the LOGIN protocol state and disconnect the
	 * client with "EncoderException: Sending unknown packet". Redirecting the
	 * callback creation wraps every send (including the ones inside init itself)
	 * with a phase guard.
	 */
	@Redirect(
		method = "init(Lnet/minecraft/network/ClientConnection;Lnet/minecraft/client/resource/server/ServerResourcePackManager$AcceptanceStatus;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/resource/server/ServerResourcePackLoader;getStateChangeCallback(Lnet/minecraft/network/ClientConnection;)Lnet/minecraft/client/resource/server/PackStateChangeCallback;"
		)
	)
	private PackStateChangeCallback elinotpohue$guardStatusPackets(net.minecraft.network.ClientConnection connection) {
		return new PackStateChangeCallback() {
			@Override
			public void onStateChanged(UUID id, PackStateChangeCallback.State state) {
				if (!ServerPackCacheState.canSendStatusPackets()) {
					ElinotpohueLogger.LOGGER.debug("Dropped pack status {} for {} outside configuration/play", state, id);
					return;
				}

				ResourcePackStatusC2SPacket.Status status = switch (state) {
					case ACCEPTED -> ResourcePackStatusC2SPacket.Status.ACCEPTED;
					case DOWNLOADED -> ResourcePackStatusC2SPacket.Status.DOWNLOADED;
				};
				connection.send(new ResourcePackStatusC2SPacket(id, status));
			}

			@Override
			public void onFinish(UUID id, PackStateChangeCallback.FinishState state) {
				if (!ServerPackCacheState.canSendStatusPackets()) {
					ElinotpohueLogger.LOGGER.debug("Dropped pack finish {} for {} outside configuration/play", state, id);
					return;
				}

				ResourcePackStatusC2SPacket.Status status = switch (state) {
					case APPLIED -> ResourcePackStatusC2SPacket.Status.SUCCESSFULLY_LOADED;
					case DOWNLOAD_FAILED -> ResourcePackStatusC2SPacket.Status.FAILED_DOWNLOAD;
					case DECLINED -> ResourcePackStatusC2SPacket.Status.DECLINED;
					case DISCARDED -> ResourcePackStatusC2SPacket.Status.DISCARDED;
					case ACTIVATION_FAILED -> ResourcePackStatusC2SPacket.Status.FAILED_RELOAD;
				};
				connection.send(new ResourcePackStatusC2SPacket(id, status));
			}
		};
	}
}
