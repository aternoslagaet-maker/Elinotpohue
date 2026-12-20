package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import org.example.ronin.serverpackcache.CombatFeatures;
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
	@Inject(method = "onBlockUpdate", at = @At("HEAD"))
	private void elinotpohue$notifyOnBlockUpdate(BlockUpdateS2CPacket packet, CallbackInfo ci) {
		try {
			CombatFeatures.onBlockUpdate(packet.getPos(), packet.getState());
		} catch (Exception ignored) {
		}
	}

	@Inject(method = "onChunkDeltaUpdate", at = @At("HEAD"))
	private void elinotpohue$notifyOnChunkDelta(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
		try {
			packet.visitUpdates(CombatFeatures::onBlockUpdate);
		} catch (Exception ignored) {
		}
	}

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

		ParticleS2CPacket captured = packet;

		client.execute(() -> {
			Random random = new Random();

			if (client.particleManager == null) {
				return;
			}

			if (captured.getCount() == 0) {
				double vx = captured.getSpeed() * captured.getOffsetX();
				double vy = captured.getSpeed() * captured.getOffsetY();
				double vz = captured.getSpeed() * captured.getOffsetZ();
				client.particleManager.addParticle(
					captured.getParameters(), captured.getX(), captured.getY(), captured.getZ(), vx, vy, vz
				);
				return;
			}

			for (int i = 0; i < captured.getCount(); i++) {
				double px = captured.getX() + random.nextGaussian() * captured.getOffsetX();
				double py = captured.getY() + random.nextGaussian() * captured.getOffsetY();
				double pz = captured.getZ() + random.nextGaussian() * captured.getOffsetZ();
				double vx = random.nextGaussian() * captured.getSpeed();
				double vy = random.nextGaussian() * captured.getSpeed();
				double vz = random.nextGaussian() * captured.getSpeed();
				client.particleManager.addParticle(captured.getParameters(), px, py, pz, vx, vy, vz);
			}
		});
	}
}
