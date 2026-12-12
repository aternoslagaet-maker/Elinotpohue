package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
}
