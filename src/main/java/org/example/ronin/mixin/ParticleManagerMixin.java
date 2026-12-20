package org.example.ronin.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;
import org.example.ronin.serverpackcache.particles.ParticleItemFilter;
import org.example.ronin.serverpackcache.particles.ParticleToggle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Runs after other mods' particle hooks (default priority 1000) so that
// FORCE_SPAWN/CANCEL override their decisions at the same injection point.
@Mixin(value = ParticleManager.class, priority = 2000)
public abstract class ParticleManagerMixin {
	@Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$filterParticles(ParticleEffect parameters, double x, double y, double z, double velocityX, double velocityY, double velocityZ, CallbackInfoReturnable<Particle> cir) {
		ParticleItemFilter.Decision decision = ParticleItemFilter.decide(x, y, z);

		if (decision == ParticleItemFilter.Decision.FORCE_SPAWN) {
			Particle particle = ((ParticleManagerInvoker) this).elinotpohue$createParticle(parameters, x, y, z, velocityX, velocityY, velocityZ);

			if (particle != null) {
				ParticleToggle.runWithBypass(() -> ((ParticleManager) (Object) this).addParticle(particle));
			}

			cir.setReturnValue(particle);
			return;
		}

		if (ParticleToggle.isOff() || ParticleToggle.densitySkips()) {
			cir.setReturnValue(null);
			return;
		}

		if (decision == ParticleItemFilter.Decision.CANCEL) {
			cir.setReturnValue(null);
		}
	}

	@Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$filterParticleObject(Particle particle, CallbackInfo ci) {
		if (!ParticleToggle.bypass() && ParticleToggle.isOff()) {
			ci.cancel();
		}
	}

	@Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;)V", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$filterEmitter(Entity entity, ParticleEffect parameters, CallbackInfo ci) {
		if (ParticleToggle.isOff()) {
			ci.cancel();
		}
	}

	@Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;I)V", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$filterEmitterWithMaxAge(Entity entity, ParticleEffect parameters, int maxAge, CallbackInfo ci) {
		if (ParticleToggle.isOff()) {
			ci.cancel();
		}
	}
}
