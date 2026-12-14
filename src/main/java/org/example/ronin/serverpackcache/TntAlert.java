package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

public final class TntAlert {
	public static final Identifier CUSTOM_ID = Identifier.of("elinotpohue", "tnt_alert");

	private TntAlert() {
	}

	public static void play(MinecraftClient client, BlockPos pos) {
		float volume = Math.max(0.0F, Math.min(2.0F, ModConfig.get().tntAlertVolume / 100.0F));

		if (volume <= 0.0F || client.getSoundManager() == null) {
			return;
		}

		WeightedSoundSet custom = client.getSoundManager().get(CUSTOM_ID);
		SoundEvent event = custom != null ? SoundEvent.of(CUSTOM_ID) : SoundEvents.BLOCK_ANVIL_FALL;
		client.getSoundManager().play(new PositionedSoundInstance(
			event, SoundCategory.MASTER, volume, 1.0F, Random.create(), pos
		));
	}
}
