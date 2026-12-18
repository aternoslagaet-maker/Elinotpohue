package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.example.ronin.serverpackcache.ItemSizes;
import org.example.ronin.serverpackcache.ModConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * All held-item scaling happens in the one public renderItem(...) choke point:
 * it is called for first-person (from renderFirstPersonItem with
 * FIRST_PERSON_* contexts) and for third-person/other players alike, so a
 * single scale here covers every view without double application.
 */
@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
	private static final ThreadLocal<Float> ELINOTPOHUE_SCALE = ThreadLocal.withInitial(() -> 1.0F);
	private static final ThreadLocal<Boolean> ELINOTPOHUE_OFFSET = ThreadLocal.withInitial(() -> Boolean.FALSE);

	@Inject(
		method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
		at = @At("HEAD")
	)
	private void elinotpohue$scaleBegin(
		net.minecraft.entity.LivingEntity entity,
		ItemStack stack,
		net.minecraft.item.ItemDisplayContext renderMode,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		int light,
		CallbackInfo ci
	) {
		ELINOTPOHUE_OFFSET.set(Boolean.FALSE);

		if (stack.isEmpty()) {
			ELINOTPOHUE_SCALE.set(1.0F);
			return;
		}

		float scale = ItemSizes.heldScale(stack, isMainHandContext(renderMode));

		if (!renderMode.isFirstPerson()) {
			float context = entity == MinecraftClient.getInstance().player
				? (float) ModConfig.get().heldThirdPersonScale
				: (float) ModConfig.get().heldOtherScale;
			scale *= context;
		}

		ELINOTPOHUE_SCALE.set(scale);

		if (renderMode.isFirstPerson()) {
			double[] offset = ItemSizes.heldOffset(stack, isMainHandContext(renderMode));

			if (offset != null && (offset[0] != 0.0 || offset[1] != 0.0 || offset[2] != 0.0)) {
				matrices.push();
				matrices.translate(offset[0], offset[1], offset[2]);
				ELINOTPOHUE_OFFSET.set(Boolean.TRUE);
			}
		}

		if (scale != 1.0F) {
			matrices.push();
			matrices.scale(scale, scale, scale);
		}
	}

	@Inject(
		method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
		at = @At("RETURN")
	)
	private void elinotpohue$scaleEnd(
		net.minecraft.entity.LivingEntity entity,
		ItemStack stack,
		net.minecraft.item.ItemDisplayContext renderMode,
		MatrixStack matrices,
		OrderedRenderCommandQueue queue,
		int light,
		CallbackInfo ci
	) {
		if (ELINOTPOHUE_SCALE.get() != 1.0F) {
			matrices.pop();
		}

		if (ELINOTPOHUE_OFFSET.get()) {
			matrices.pop();
			ELINOTPOHUE_OFFSET.set(Boolean.FALSE);
		}
	}

	private static boolean isMainHandContext(net.minecraft.item.ItemDisplayContext renderMode) {
		boolean right = renderMode == net.minecraft.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
			|| renderMode == net.minecraft.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		MinecraftClient client = MinecraftClient.getInstance();
		boolean mainArmRight = client != null && client.options.getMainArm().getValue() == net.minecraft.util.Arm.RIGHT;
		return right == mainArmRight;
	}
}
