package org.example.ronin.mixin;

import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.example.ronin.serverpackcache.AutoFishing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundSystem.class)
public class SoundSystemMixin {
	@Inject(
		method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;",
		at = @At("HEAD")
	)
	private void elinotpohue$bobberSplash(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
		AutoFishing.onSound(sound);
	}
}
