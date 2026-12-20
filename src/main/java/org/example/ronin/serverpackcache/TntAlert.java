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

	public static final String[] SOUND_NAMES = {"Наковальня", "Колокол", "Нота (высокая)", "Опыт", "Стекло"};

	private static final net.minecraft.sound.SoundEvent[] SOUNDS = {
		SoundEvents.BLOCK_ANVIL_FALL,
		SoundEvents.BLOCK_BELL_RESONATE,
		SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(),
		SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,
		SoundEvents.BLOCK_GLASS_BREAK
	};

	private TntAlert() {
	}

	public static void play(MinecraftClient client, BlockPos pos) {
		float volume = Math.max(0.0F, Math.min(2.0F, ModConfig.get().tntAlertVolume / 100.0F));

		if (volume <= 0.0F || client.getSoundManager() == null) {
			return;
		}

		WeightedSoundSet custom = client.getSoundManager().get(CUSTOM_ID);
		int index = Math.floorMod(ModConfig.get().tntAlertSound, SOUNDS.length);
		SoundEvent event = custom != null ? SoundEvent.of(CUSTOM_ID) : SOUNDS[index];
		client.getSoundManager().play(new PositionedSoundInstance(
			event, SoundCategory.MASTER, volume, 1.0F, Random.create(), pos
		));
	}
}
