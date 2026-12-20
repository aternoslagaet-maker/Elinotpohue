package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * All resource reloads funnel through the private
 * reloadResources(boolean, LoadingContext) overload: the startup loader calls
 * it directly and the no-arg reloadResources() delegates to it. Recording the
 * live server pack content at its HEAD keeps the loader's content-based reload
 * suppression accurate — the manager already reflects exactly what the reload
 * will load. Recording at HEAD (instead of when the returned future completes)
 * is deliberate: the method can return a raw queued future whose real reload
 * runs through a path that never completes the future we could hook.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Inject(
		method = "reloadResources(ZLnet/minecraft/client/MinecraftClient$LoadingContext;)Ljava/util/concurrent/CompletableFuture;",
		at = @At("HEAD")
	)
	private void elinotpohue$recordLoadedPacks(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		CachedPackManager.recordLoadedPacks();
	}
}
