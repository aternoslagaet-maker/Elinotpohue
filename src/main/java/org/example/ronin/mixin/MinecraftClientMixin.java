package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * Every resource reload (startup, join, F3+T, pack screen) re-records which
 * server pack content is live once its future completes, so the loader can
 * suppress redundant pack reloads by content. The HEAD invalidation keeps the
 * record honest when a reload fails before completion.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Inject(method = "reloadResources()Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"))
	private void elinotpohue$invalidateLoadedPackRecord(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		CachedPackManager.invalidateLoadedPacks();
	}

	@Inject(method = "reloadResources()Ljava/util/concurrent/CompletableFuture;", at = @At("RETURN"))
	private void elinotpohue$recordLoadedPacks(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		CompletableFuture<Void> future = cir.getReturnValue();

		if (future != null) {
			cir.setReturnValue(future.thenRun(CachedPackManager::recordLoadedPacks));
		}
	}
}
