package org.example.ronin.serverpackcache;

import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackPosition;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.resource.ResourcePackProfile.InsertionPosition;
import net.minecraft.resource.ResourcePackSource;
import org.example.ronin.mixin.ResourcePackManagerAccessor;

import java.util.ArrayList;
import java.util.List;

/**
 * Resource lookups scan the pack stack from the end, so the last pack in the
 * enabled list wins. Server packs are pushed by the server and land on top of
 * everything, which blocks the user's own client packs from overriding them.
 * When serverPackBottom is on, server-source profiles (base pack, overlays,
 * editor overlays — their relative order is preserved) are moved below the
 * user's client packs, right above the fixed vanilla pack.
 */
public final class PackOrdering {
	private PackOrdering() {
	}

	public static void apply(ResourcePackManager manager) {
		if (!ModConfig.get().serverPackBottom || manager == null) {
			return;
		}

		try {
			ResourcePackManagerAccessor accessor = (ResourcePackManagerAccessor) manager;
			List<ResourcePackProfile> enabled = accessor.elinotpohue$getEnabledList();

			if (enabled == null || enabled.isEmpty()) {
				return;
			}

			List<ResourcePackProfile> servers = new ArrayList<>();
			List<ResourcePackProfile> others = new ArrayList<>();

			for (ResourcePackProfile profile : enabled) {
				if (profile.getSource() == ResourcePackSource.SERVER) {
					servers.add(profile);
				} else {
					others.add(profile);
				}
			}

			if (servers.isEmpty()) {
				return;
			}

			int fixedBottom = 0;

			while (fixedBottom < others.size()) {
				ResourcePackPosition position = others.get(fixedBottom).getPosition();

				if (position.fixedPosition() && position.defaultPosition() == InsertionPosition.BOTTOM) {
					fixedBottom++;
				} else {
					break;
				}
			}

			List<ResourcePackProfile> reordered = new ArrayList<>(others.size() + servers.size());
			reordered.addAll(others.subList(0, fixedBottom));
			reordered.addAll(servers);
			reordered.addAll(others.subList(fixedBottom, others.size()));

			if (!reordered.equals(enabled)) {
				accessor.elinotpohue$setEnabledList(reordered);
				ElinotpohueLogger.LOGGER.info("Moved {} server pack(s) below client packs in the resource pack stack", servers.size());
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to reorder server packs", e);
		}
	}
}
