package org.example.ronin.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.example.ronin.serverpackcache.ItemSizes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
	private static final ThreadLocal<Float> ELINOTPOHUE_SCALE = ThreadLocal.withInitial(() -> 1.0F);
	private static final ThreadLocal<Float> THIRD_PERSON_SCALE = ThreadLocal.withInitial(() -> 1.0F);

	@Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
	private void elinotpohue$scaleBegin(
		AbstractClientPlayerEntity player,
		float tickProgress,
		float pitch,
		Hand hand,
		float swingProgress,
		ItemStack item,
		float equipProgress,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		int light,
		CallbackInfo ci
	) {
		float scale = ItemSizes.heldScale(item);
		ELINOTPOHUE_SCALE.set(scale);

		if (scale != 1.0F) {
			matrices.push();
			matrices.scale(scale, scale, scale);
		}
	}

	@Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
	private void elinotpohue$scaleEnd(
		AbstractClientPlayerEntity player,
		float tickProgress,
		float pitch,
		Hand hand,
		float swingProgress,
		ItemStack item,
		float equipProgress,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		int light,
		CallbackInfo ci
	) {
		if (ELINOTPOHUE_SCALE.get() != 1.0F) {
			matrices.pop();
		}
	}

	@Inject(
		method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
		at = @At("HEAD")
	)
	private void elinotpohue$scaleThirdPerson(
		net.minecraft.entity.LivingEntity entity,
		ItemStack stack,
		net.minecraft.item.ItemDisplayContext renderMode,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		int light,
		CallbackInfo ci
	) {
		if (renderMode.isFirstPerson()) {
			THIRD_PERSON_SCALE.set(1.0F);
			return;
		}

		if (stack.isEmpty()) {
			THIRD_PERSON_SCALE.set(1.0F);
			return;
		}

		float context = entity == net.minecraft.client.MinecraftClient.getInstance().player
			? (float) org.example.ronin.serverpackcache.ModConfig.get().heldThirdPersonScale
			: (float) org.example.ronin.serverpackcache.ModConfig.get().heldOtherScale;
		float scale = org.example.ronin.serverpackcache.ItemSizes.heldScale(stack) * context;
		THIRD_PERSON_SCALE.set(scale);

		if (scale != 1.0F) {
			matrices.push();
			matrices.scale(scale, scale, scale);
		}
	}

	@Inject(
		method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
		at = @At("RETURN")
	)
	private void elinotpohue$scaleThirdPersonEnd(
		net.minecraft.entity.LivingEntity entity,
		ItemStack stack,
		net.minecraft.item.ItemDisplayContext renderMode,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		int light,
		CallbackInfo ci
	) {
		if (THIRD_PERSON_SCALE.get() != 1.0F) {
			matrices.pop();
		}
	}
}
