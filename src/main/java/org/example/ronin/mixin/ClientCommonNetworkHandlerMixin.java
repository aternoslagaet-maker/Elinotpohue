package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import org.example.ronin.serverpackcache.ServerPackInterceptor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonNetworkHandler.class)
public abstract class ClientCommonNetworkHandlerMixin {
	@Shadow
	@Final
	protected MinecraftClient client;

	@Shadow
	@Final
	protected ClientConnection connection;

	@Shadow
	@Final
	@Nullable
	protected ServerInfo serverInfo;

	@Inject(method = "onResourcePackSend", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$interceptResourcePack(ResourcePackSendS2CPacket packet, CallbackInfo ci) {
		if (ServerPackInterceptor.intercept(this.client, this.serverInfo, this.connection, packet)) {
			ci.cancel();
		}
	}
}
