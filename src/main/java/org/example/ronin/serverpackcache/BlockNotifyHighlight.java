package org.example.ronin.serverpackcache;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Xray-style highlight for user-configured notify blocks: positions reported by
 * the block-update notifier are drawn as filled see-through boxes (no depth
 * test, via the text-background-see-through layer), so they remain visible
 * through walls. Entries expire automatically.
 */
public final class BlockNotifyHighlight {
	private static final long LINGER_MS = 20_000L;
	private static final int MAX_ENTRIES = 256;
	private static final int COLOR = 0x60FF4040;
	private static final Map<Long, Long> POSITIONS = new ConcurrentHashMap<>();

	private BlockNotifyHighlight() {
	}

	public static void add(BlockPos pos) {
		if (POSITIONS.size() >= MAX_ENTRIES) {
			POSITIONS.clear();
		}

		POSITIONS.put(pos.asLong(), System.currentTimeMillis() + LINGER_MS);
	}

	public static void clear() {
		POSITIONS.clear();
	}

	public static void render(WorldRenderContext context) {
		if (Stealth.active() || POSITIONS.isEmpty()) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client.player == null || client.world == null || context.consumers() == null) {
			return;
		}

		long now = System.currentTimeMillis();
		Iterator<Map.Entry<Long, Long>> it = POSITIONS.entrySet().iterator();

		while (it.hasNext()) {
			if (it.next().getValue() < now) {
				it.remove();
			}
		}

		if (POSITIONS.isEmpty()) {
			return;
		}

		Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
		MatrixStack.Entry entry = context.matrices().peek();
		VertexConsumer quads = context.consumers().getBuffer(RenderLayers.textBackgroundSeeThrough());

		for (long packed : POSITIONS.keySet()) {
			BlockPos pos = BlockPos.fromLong(packed);

			if (pos.getSquaredDistance(client.player.getBlockPos()) > 128.0 * 128.0) {
				continue;
			}

			box(quads, entry, camera,
				pos.getX() - 0.01, pos.getY() - 0.01, pos.getZ() - 0.01,
				pos.getX() + 1.01, pos.getY() + 1.01, pos.getZ() + 1.01,
				COLOR);
		}
	}

	private static void box(VertexConsumer quads, MatrixStack.Entry entry, Vec3d camera,
			double x0, double y0, double z0, double x1, double y1, double z1, int color) {
		quad(quads, entry, camera,
			x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, color);
		quad(quads, entry, camera,
			x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, color);
		quad(quads, entry, camera,
			x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, color);
		quad(quads, entry, camera,
			x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, color);
		quad(quads, entry, camera,
			x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, color);
		quad(quads, entry, camera,
			x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, color);
	}

	private static void quad(VertexConsumer quads, MatrixStack.Entry entry, Vec3d camera,
			double ax, double ay, double az,
			double bx, double by, double bz,
			double cx, double cy, double cz,
			double dx, double dy, double dz,
			int color) {
		vertex(quads, entry, camera, ax, ay, az, color);
		vertex(quads, entry, camera, bx, by, bz, color);
		vertex(quads, entry, camera, cx, cy, cz, color);
		vertex(quads, entry, camera, dx, dy, dz, color);
	}

	private static void vertex(VertexConsumer quads, MatrixStack.Entry entry, Vec3d camera,
			double x, double y, double z, int color) {
		quads.vertex(entry, (float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z))
			.color(color)
			.light(0xF000F0);
	}
}
