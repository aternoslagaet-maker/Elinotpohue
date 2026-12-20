package org.example.ronin.mixin;

import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerResourcePackLoader.class)
public interface ServerResourcePackLoaderAccessor {
	@Accessor("manager")
	ServerResourcePackManager elinotpohue$getManager();

	@Accessor("packStateChangeCallback")
	PackStateChangeCallback elinotpohue$getPackStateChangeCallback();

	@Accessor("packStateChangeCallback")
	void elinotpohue$setPackStateChangeCallback(PackStateChangeCallback callback);
}
