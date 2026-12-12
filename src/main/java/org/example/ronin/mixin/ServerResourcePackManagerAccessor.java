package org.example.ronin.mixin;

import com.google.common.hash.HashCode;
import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.UUID;

@Mixin(ServerResourcePackManager.class)
public interface ServerResourcePackManagerAccessor {
	@Accessor("packs")
	List<?> elinotpohue$getPacks();

	@Accessor("stateChangeCallback")
	PackStateChangeCallback elinotpohue$getStateChangeCallback();

	@Accessor("acceptanceStatus")
	ServerResourcePackManager.AcceptanceStatus elinotpohue$getAcceptanceStatus();

	@Invoker("onPackChanged")
	void elinotpohue$onPackChanged();

	static boolean elinotpohue$hasLivePack(ServerResourcePackManager manager, UUID id) {
		for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
			PackEntryAccessor entry = (PackEntryAccessor) entryObj;

			if (entry.elinotpohue$getId().equals(id) && !entry.elinotpohue$isDiscarded()) {
				return true;
			}
		}

		return false;
	}

	static void elinotpohue$reportAccepted(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onStateChanged(id, PackStateChangeCallback.State.ACCEPTED);
	}

	static void elinotpohue$reportDownloaded(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onStateChanged(id, PackStateChangeCallback.State.DOWNLOADED);
	}

	static void elinotpohue$reportApplied(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onFinish(id, PackStateChangeCallback.FinishState.APPLIED);
	}

	static void elinotpohue$reportDownloadFailed(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onFinish(id, PackStateChangeCallback.FinishState.DOWNLOAD_FAILED);
	}

	static void elinotpohue$reportDeclined(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onFinish(id, PackStateChangeCallback.FinishState.DECLINED);
	}

	static boolean elinotpohue$isDeclined(ServerResourcePackManager manager) {
		return ((ServerResourcePackManagerAccessor) manager).elinotpohue$getAcceptanceStatus() == ServerResourcePackManager.AcceptanceStatus.DECLINED;
	}
}
