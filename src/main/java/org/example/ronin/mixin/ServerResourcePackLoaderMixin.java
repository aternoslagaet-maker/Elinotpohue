package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.resource.server.ServerResourcePackManager;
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
		return CachedPackManager.isStartup() ? CompletableFuture.completedFuture(null) : instance.reloadResources();
	}

	@Inject(method = "initWorldPack", at = @At("HEAD"))
	private void elinotpohue$clearServerPacksForWorld(CallbackInfo ci) {
		CachedPackManager.removeAllInternal((ServerResourcePackLoader) (Object) this);
	}

	/**
	 * The loader is initialized by ConnectScreen before the connection enters the
	 * LOGIN phase, and init can synchronously fire ACCEPTED (acceptAll) or
	 * async-update fire finish packets for leftover entries. Those packets are
	 * not registered in the LOGIN protocol state and disconnect the client with
	 * "EncoderException: Sending unknown packet". Wrapping the callback so
	 * packets are only sent during CONFIGURATION/PLAY makes this impossible.
	 */
	@Inject(
		method = "init(Lnet/minecraft/network/ClientConnection;Lnet/minecraft/client/resource/server/ServerResourcePackManager$AcceptanceStatus;)V",
		at = @At("TAIL")
	)
	private void elinotpohue$guardStatusPackets(
		net.minecraft.network.ClientConnection connection,
		ServerResourcePackManager.AcceptanceStatus acceptanceStatus,
		CallbackInfo ci
	) {
		ServerResourcePackLoaderAccessor accessor = (ServerResourcePackLoaderAccessor) this;
		PackStateChangeCallback original = accessor.elinotpohue$getPackStateChangeCallback();

		accessor.elinotpohue$setPackStateChangeCallback(new PackStateChangeCallback() {
			@Override
			public void onStateChanged(UUID id, PackStateChangeCallback.State state) {
				if (ServerPackCacheState.canSendStatusPackets()) {
					original.onStateChanged(id, state);
				} else {
					ElinotpohueLogger.LOGGER.debug("Dropped pack status {} for {} outside configuration/play", state, id);
				}
			}

			@Override
			public void onFinish(UUID id, PackStateChangeCallback.FinishState state) {
				if (ServerPackCacheState.canSendStatusPackets()) {
					original.onFinish(id, state);
				} else {
					ElinotpohueLogger.LOGGER.debug("Dropped pack finish {} for {} outside configuration/play", state, id);
				}
			}
		});
	}
}
