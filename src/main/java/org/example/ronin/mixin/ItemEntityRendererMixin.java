package org.example.ronin.mixin;

import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import org.example.ronin.serverpackcache.ItemSizes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {
	@Inject(method = "updateRenderState", at = @At("TAIL"))
	private void elinotpohue$captureScale(ItemEntity entity, ItemEntityRenderState state, float tickProgress, CallbackInfo ci) {
		ItemSizes.capture(entity, state);
	}

	@Inject(
		method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
		at = @At("HEAD")
	)
	private void elinotpohue$applyScale(ItemEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
		float scale = ItemSizes.droppedScaleOf(state);

		if (scale != 1.0F) {
			matrices.scale(scale, scale, scale);
		}
	}
}
