package org.example.ronin.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.AbstractMinecartEntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.MinecartEntityRenderState;
import net.minecraft.client.render.entity.state.TntMinecartEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.example.ronin.serverpackcache.ModConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractMinecartEntityRenderer.class)
public class TntMinecartEntityRendererMixin {
	@Inject(
		method = "render(Lnet/minecraft/client/render/entity/state/MinecartEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
		at = @At("TAIL")
	)
	private void elinotpohue$fuseTimer(MinecartEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
		ModConfig config = ModConfig.get();

		if (!config.tntTimerEnabled || org.example.ronin.serverpackcache.Stealth.active()
			|| !(state instanceof TntMinecartEntityRenderState tnt) || tnt.fuseTicks < 0.0F) {
			return;
		}

		float fuse = Math.max(0.0F, tnt.fuseTicks);
		queue.submitLabel(matrices, new Vec3d(0.0, 1.4, 0.0), 0, Text.literal(String.format("%.1f с", fuse / 20.0F)),
			true, state.light, state.squaredDistanceToCamera, camera);
	}
}
