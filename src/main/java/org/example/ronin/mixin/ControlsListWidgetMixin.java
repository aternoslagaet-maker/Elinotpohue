package org.example.ronin.mixin;

import net.minecraft.client.gui.screen.option.ControlsListWidget;
import org.example.ronin.serverpackcache.Stealth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ControlsListWidget.class)
public class ControlsListWidgetMixin {
	@Redirect(
		method = "<init>(Lnet/minecraft/client/gui/screen/option/KeybindsScreen;Lnet/minecraft/client/MinecraftClient;)V",
		at = @At(
			value = "INVOKE",
			target = "Lorg/apache/commons/lang3/ArrayUtils;clone([Ljava/lang/Object;)[Ljava/lang/Object;"
		)
	)
	private Object[] elinotpohue$hideModBinds(Object[] keys) {
		return Stealth.filterVisibleKeys(keys);
	}
}
