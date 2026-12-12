package org.example.ronin.mixin;

import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerResourcePackLoader.class)
public interface ServerResourcePackLoaderInvoker {
	@Invoker("reload")
	void elinotpohue$invokeReload(ReloadScheduler.ReloadContext context);
}
