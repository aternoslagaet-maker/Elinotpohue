package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.example.ronin.serverpackcache.ModConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * "Прогноз брони" as a world-space label above the crosshair-targeted
 * player: one line per armor piece with remaining durability, plus the
 * summed armor value.
 */
@Mixin(LivingEntityRenderer.class)
public class PlayerArmorLabelMixin {
	private static final EquipmentSlot[] ARMOR = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	@Inject(
		method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
		at = @At("TAIL")
	)
	private void elinotpohue$armorLabel(
		LivingEntityRenderState state,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		CameraRenderState camera,
		CallbackInfo ci
	) {
		ModConfig config = ModConfig.get();

		if (!config.armorPreviewEnabled || state.invisible || !(state instanceof PlayerEntityRenderState)
			|| org.example.ronin.serverpackcache.Stealth.active()) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client.targetedEntity == client.player || !(client.targetedEntity instanceof PlayerEntity target)) {
			return;
		}

		String name = state.displayName != null ? state.displayName.getString() : null;

		if (name == null || !name.equals(target.getName().getString())
			|| Math.abs(state.x - target.getX()) > 1.0
			|| Math.abs(state.z - target.getZ()) > 1.0
			|| Math.abs(state.y - target.getY()) > 2.0) {
			return;
		}

		List<Text> lines = new ArrayList<>();
		lines.add(Text.literal("Броня: " + target.getArmor()));

		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = target.getEquippedStack(slot);

			if (stack.isEmpty()) {
				continue;
			}

			int max = stack.getOrDefault(DataComponentTypes.MAX_DAMAGE, 0);
			int damage = stack.getOrDefault(DataComponentTypes.DAMAGE, 0);

			if (max > 0) {
				int percent = Math.max(0, Math.round((max - damage) * 100.0F / max));
				lines.add(Text.literal(stack.getName().getString() + " " + percent + "%"));
			} else {
				lines.add(stack.getName());
			}
		}

		if (lines.size() == 1) {
			return;
		}

		float baseY = state.height + 0.4F;

		for (int i = 0; i < lines.size(); i++) {
			float offsetY = baseY + (lines.size() - 1 - i) * 0.28F;
			queue.submitLabel(matrices, new Vec3d(0.0, offsetY, 0.0), 0, lines.get(i),
				true, state.light, state.squaredDistanceToCamera, camera);
		}
	}
}
