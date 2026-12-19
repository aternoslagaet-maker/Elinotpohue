package org.example.ronin.mixin;

import net.minecraft.resource.ReloadableResourceManagerImpl;
import net.minecraft.resource.ResourceReload;
import org.example.ronin.serverpackcache.CachedPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bottom-of-the-stack hook: every real resource reload passes through
 * ReloadableResourceManagerImpl.reload exactly once (startup, joins, F3+T),
 * regardless of which entry point scheduled it. Recording the live server pack
 * content here is a second, entry-point-independent layer next to the
 * MinecraftClient.reloadResources hook.
 */
@Mixin(ReloadableResourceManagerImpl.class)
public abstract class ReloadableResourceManagerImplMixin {
	@Inject(
		method = "reload(Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;Ljava/util/concurrent/CompletableFuture;Ljava/util/List;)Lnet/minecraft/resource/ResourceReload;",
		at = @At("HEAD")
	)
	private void elinotpohue$recordLoadedPacks(CallbackInfoReturnable<ResourceReload> cir) {
		CachedPackManager.recordLoadedPacks();
	}
}
