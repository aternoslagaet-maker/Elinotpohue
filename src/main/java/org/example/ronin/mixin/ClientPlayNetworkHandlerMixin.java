package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import org.example.ronin.serverpackcache.particles.ParticleItemFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Decides the fate of server-sent particles at the packet level, upstream of
 * every render/spawn-time culler (Helium and similar optimizers hook further
 * down the chain). Cancelled packets never reach the particle pipeline; forced
 * particles are pushed straight into the particle manager, bypassing the world
 * renderer where distance cullers sit.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
	@Inject(method = "onParticle", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$filterParticlePacket(ParticleS2CPacket packet, CallbackInfo ci) {
		ParticleItemFilter.Decision decision = ParticleItemFilter.decide(packet.getX(), packet.getY(), packet.getZ());

		if (decision == ParticleItemFilter.Decision.ALLOW) {
			return;
		}

		ci.cancel();

		if (decision != ParticleItemFilter.Decision.FORCE_SPAWN) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client == null || client.particleManager == null) {
			return;
		}

		Random random = new Random();

		if (packet.getCount() == 0) {
			double vx = packet.getSpeed() * packet.getOffsetX();
			double vy = packet.getSpeed() * packet.getOffsetY();
			double vz = packet.getSpeed() * packet.getOffsetZ();
			client.particleManager.addParticle(
				packet.getParameters(), packet.getX(), packet.getY(), packet.getZ(), vx, vy, vz
			);
			return;
		}

		for (int i = 0; i < packet.getCount(); i++) {
			double px = packet.getX() + random.nextGaussian() * packet.getOffsetX();
			double py = packet.getY() + random.nextGaussian() * packet.getOffsetY();
			double pz = packet.getZ() + random.nextGaussian() * packet.getOffsetZ();
			double vx = random.nextGaussian() * packet.getSpeed();
			double vy = random.nextGaussian() * packet.getSpeed();
			double vz = random.nextGaussian() * packet.getSpeed();
			client.particleManager.addParticle(packet.getParameters(), px, py, pz, vx, vy, vz);
		}
	}
}
