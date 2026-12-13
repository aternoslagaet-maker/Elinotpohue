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
}
