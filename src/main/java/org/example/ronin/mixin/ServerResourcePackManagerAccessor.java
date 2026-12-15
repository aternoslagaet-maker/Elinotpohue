package org.example.ronin.mixin;

import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(ServerResourcePackManager.class)
public interface ServerResourcePackManagerAccessor {
	@Accessor("packs")
	List<?> elinotpohue$getPacks();

	@Accessor("stateChangeCallback")
	PackStateChangeCallback elinotpohue$getStateChangeCallback();

	@Accessor("acceptanceStatus")
	ServerResourcePackManager.AcceptanceStatus elinotpohue$getAcceptanceStatus();

	@Accessor("acceptanceStatus")
	void elinotpohue$setAcceptanceStatus(ServerResourcePackManager.AcceptanceStatus status);

	@Invoker("onPackChanged")
	void elinotpohue$onPackChanged();
}
