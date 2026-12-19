package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * Any resource reload that does not go through the server pack loader (world
 * join, F3+T, pack screen changes) makes the recorded loaded-pack content
 * stale, so the next server pack reload must run for real.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Inject(method = "reloadResources()Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"))
	private void elinotpohue$invalidateLoadedPackRecord(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		CachedPackManager.invalidateLoadedPacks();
	}
}
