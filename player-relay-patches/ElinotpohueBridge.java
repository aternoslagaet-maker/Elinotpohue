package dev.hintsystem.playerrelay;

import dev.hintsystem.playerrelay.payload.PlayerInfoPayload;
import dev.hintsystem.playerrelay.payload.PlayerInventoryPayload;
import dev.hintsystem.playerrelay.payload.player.PlayerPositionData;
import dev.hintsystem.playerrelay.payload.player.PlayerStatsData;
import dev.hintsystem.playerrelay.payload.player.PlayerWorldData;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Small adapter used by the Elinotpohue mod: exposes the currently listed
 * relay players and on-demand inventory requests without touching internals.
 */
public final class ElinotpohueBridge {
    private ElinotpohueBridge() {}

    public record BridgePlayer(UUID uuid, String name, float health, int hunger,
                               double x, double y, double z, String dimension) {}

    public static List<BridgePlayer> listedPlayers() {
        Map<UUID, PlayerInfoPayload> players = ClientCore.getListedPlayers();
        List<BridgePlayer> result = new ArrayList<>();

        for (Map.Entry<UUID, PlayerInfoPayload> entry : players.entrySet()) {
            PlayerInfoPayload payload = entry.getValue();
            PlayerStatsData stats = payload.getComponentOrEmpty(PlayerStatsData.class);
            PlayerPositionData position = payload.getComponentOrEmpty(PlayerPositionData.class);
            PlayerWorldData world = payload.getComponentOrEmpty(PlayerWorldData.class);

            result.add(new BridgePlayer(entry.getKey(), payload.getName(),
                stats != null ? stats.health : 20.0f,
                stats != null ? (int) stats.hunger : 20,
                position != null && position.coords != null ? position.coords.x : 0.0,
                position != null && position.coords != null ? position.coords.y : 0.0,
                position != null && position.coords != null ? position.coords.z : 0.0,
                world != null && world.dimension != null ? world.dimension.identifier().toString() : ""));
        }

        return result;
    }

    public static CompletableFuture<ItemStack[]> requestInventory(UUID playerId) {
        return ClientCore.requestInventory(playerId, false).thenApply(payload ->
            payload == null ? null : payload.inventoryItems.toArray(new ItemStack[0]));
    }
}
