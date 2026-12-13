package org.example.ronin.mixin;

import net.minecraft.client.render.entity.TntEntityRenderer;
import net.minecraft.client.render.entity.state.TntEntityRenderState;
import net.minecraft.entity.EntityAttachmentType;
import net.minecraft.entity.TntEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.example.ronin.serverpackcache.ModConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TntEntityRenderer.class)
public class TntEntityRendererMixin {
	@Inject(method = "updateRenderState", at = @At("TAIL"))
	private void elinotpohue$fuseTimer(TntEntity tntEntity, TntEntityRenderState state, float tickProgress, CallbackInfo ci) {
		if (!ModConfig.get().tntTimerEnabled) {
			return;
		}

		float fuse = Math.max(0.0F, state.fuse);
		state.displayName = Text.literal(String.format("%.1f с", fuse / 20.0F));
		Vec3d pos = tntEntity.getAttachments().getPointNullable(EntityAttachmentType.NAME_TAG, 0, tntEntity.getLerpedYaw(tickProgress));
		state.nameLabelPos = pos != null ? pos : Vec3d.ZERO;
	}
}
