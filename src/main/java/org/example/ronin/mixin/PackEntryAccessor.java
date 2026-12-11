package org.example.ronin.mixin;

import com.google.common.hash.HashCode;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.net.URL;
import java.util.UUID;

@Mixin(targets = "net.minecraft.client.resource.server.ServerResourcePackManager$PackEntry")
public interface PackEntryAccessor {
	@Accessor("id")
	UUID elinotpohue$getId();

	@Accessor("url")
	URL elinotpohue$getUrl();

	@Accessor("hashCode")
	@Nullable
	HashCode elinotpohue$getHash();

	@Accessor("path")
	java.nio.file.Path elinotpohue$getPath();
}
