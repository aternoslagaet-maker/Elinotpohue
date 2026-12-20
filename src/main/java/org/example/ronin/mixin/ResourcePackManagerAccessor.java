package org.example.ronin.mixin;

import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ResourcePackManager.class)
public interface ResourcePackManagerAccessor {
	@Accessor("enabled")
	List<ResourcePackProfile> elinotpohue$getEnabledList();

	@Accessor("enabled")
	void elinotpohue$setEnabledList(List<ResourcePackProfile> profiles);
}
