package org.example.ronin.serverpackcache;

import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.example.ronin.mixin.PackEntryAccessor;
import org.example.ronin.mixin.ServerResourcePackManagerAccessor;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Static helpers over the ServerResourcePackManager mixin accessors. These
 * deliberately live outside the mixin interface: an interface mixin is only
 * treated as an accessor mixin when it contains no other methods at all.
 */
public final class ServerPackStates {
	private ServerPackStates() {
	}

	public static boolean hasLivePack(ServerResourcePackManager manager, UUID id) {
		return findEntry(manager, id) != null;
	}

	@Nullable
	public static PackEntryAccessor findEntry(ServerResourcePackManager manager, UUID id) {
		for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
			PackEntryAccessor entry = (PackEntryAccessor) entryObj;

			if (entry.elinotpohue$getId().equals(id) && !entry.elinotpohue$isDiscarded()) {
				return entry;
			}
		}

		return null;
	}

	public static void reportAccepted(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onStateChanged(id, PackStateChangeCallback.State.ACCEPTED);
	}

	public static void reportDownloaded(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onStateChanged(id, PackStateChangeCallback.State.DOWNLOADED);
	}

	public static void reportApplied(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onFinish(id, PackStateChangeCallback.FinishState.APPLIED);
	}

	public static void reportDownloadFailed(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onFinish(id, PackStateChangeCallback.FinishState.DOWNLOAD_FAILED);
	}

	public static void reportDeclined(ServerResourcePackManager manager, UUID id) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$getStateChangeCallback().onFinish(id, PackStateChangeCallback.FinishState.DECLINED);
	}

	public static boolean isDeclined(ServerResourcePackManager manager) {
		return ((ServerResourcePackManagerAccessor) manager).elinotpohue$getAcceptanceStatus() == ServerResourcePackManager.AcceptanceStatus.DECLINED;
	}

	/**
	 * Vanilla resets its acceptance status on disconnect via removeAll(); we
	 * cancel that to keep packs cached across sessions, so a DECLINED status
	 * would otherwise stick forever and silently reject every later pack.
	 * This restores the fresh-session PENDING state.
	 */
	public static void resetDeclined(ServerResourcePackManager manager) {
		if (isDeclined(manager)) {
			((ServerResourcePackManagerAccessor) manager).elinotpohue$setAcceptanceStatus(ServerResourcePackManager.AcceptanceStatus.PENDING);
		}
	}

	public static void firePackChanged(ServerResourcePackManager manager) {
		((ServerResourcePackManagerAccessor) manager).elinotpohue$onPackChanged();
	}
}
