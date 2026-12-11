package org.example.ronin.mixin;

import net.minecraft.client.resource.server.ServerResourcePackManager;
import net.minecraft.util.Downloader;
import org.example.ronin.serverpackcache.ServerPackInterceptor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

@Mixin(ServerResourcePackManager.class)
public abstract class ServerResourcePackManagerMixin {
	@Inject(method = "onDownload", at = @At("TAIL"))
	private void elinotpohue$cacheDownloadedPacks(Collection<?> packs, Downloader.DownloadResult result, CallbackInfo ci) {
		ServerPackInterceptor.cacheVanillaDownload((Collection<Object>) packs, result);
	}
}

