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
 * live server pack content at its RETURN keeps the loader's content-based
 * reload suppression accurate for the startup load, joins, F3+T and pack
 * screen changes alike; the HEAD invalidation keeps the record honest when a
 * reload fails before completion.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Inject(
		method = "reloadResources(ZLnet/minecraft/client/MinecraftClient$LoadingContext;)Ljava/util/concurrent/CompletableFuture;",
		at = @At("HEAD")
	)
	private void elinotpohue$invalidateLoadedPackRecord(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		CachedPackManager.invalidateLoadedPacks();
	}

	@Inject(
		method = "reloadResources(ZLnet/minecraft/client/MinecraftClient$LoadingContext;)Ljava/util/concurrent/CompletableFuture;",
		at = @At("RETURN"),
		cancellable = true
	)
	private void elinotpohue$recordLoadedPacks(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		CompletableFuture<Void> future = cir.getReturnValue();

		if (future != null) {
			cir.setReturnValue(future.thenRun(CachedPackManager::recordLoadedPacks));
		}
	}
}
