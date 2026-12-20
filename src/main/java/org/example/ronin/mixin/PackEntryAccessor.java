package org.example.ronin.mixin;

import com.google.common.hash.HashCode;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.net.URL;
import java.nio.file.Path;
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
	@Nullable
	Path elinotpohue$getPath();

	@Accessor("accepted")
	boolean elinotpohue$isAccepted();

	@Accessor("accepted")
	void elinotpohue$setAccepted(boolean accepted);

	@Invoker("isDiscarded")
	boolean elinotpohue$isDiscarded();
}
