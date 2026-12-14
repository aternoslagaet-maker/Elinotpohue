package org.example.ronin.serverpackcache;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.util.math.Vec3d;

public final class TrajectoryRenderer {
	private static final int STEPS = 40;
	private static final int COLOR_SELF = 0xFF55FF55;
	private static final int COLOR_TEAM = 0xFF55AAFF;
	private static final int COLOR_OTHER = 0xFFFF5555;

	private TrajectoryRenderer() {
	}

	public static void render(WorldRenderContext context) {
		ModConfig config = ModConfig.get();

		if (config.trajectoryMode == 0) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity self = client.player;

		if (self == null || client.world == null) {
			return;
		}

		float tickProgress = client.getRenderTickCounter().getTickProgress(false);
		Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
		MatrixStack.Entry entry = context.matrices().peek();
		VertexConsumer lines = context.consumers().getBuffer(RenderLayers.LINES);

		for (Entity entity : client.world.getEntities()) {
			if (!(entity instanceof ProjectileEntity projectile)
				|| projectile instanceof FishingBobberEntity
				|| projectile instanceof FireworkRocketEntity
				|| projectile.isRemoved()) {
				continue;
			}

			Entity owner = projectile.getOwner();

			if (config.trajectoryMode == 1 && owner != self) {
				continue;
			}

			if (config.trajectoryMode == 2 && !(owner instanceof PlayerEntity player && self.isTeammate(player))) {
				continue;
			}

			int color = projectileColor(self, owner);
			Vec3d pos = projectile.getLerpedPos(tickProgress);
			Vec3d velocity = projectile.getVelocity();

			double drag;
			double gravity;

			if (projectile instanceof PersistentProjectileEntity) {
				drag = 0.99;
				gravity = 0.05;
			} else if (projectile instanceof ThrownEntity) {
				drag = 0.99;
				gravity = 0.03;
			} else if (projectile instanceof ExplosiveProjectileEntity) {
				drag = 1.0;
				gravity = 0.0;
			} else {
				drag = 0.99;
				gravity = 0.03;
			}

			for (int i = 0; i < STEPS; i++) {
				velocity = velocity.multiply(drag).subtract(0.0, gravity, 0.0);
				Vec3d next = pos.add(velocity);

				if (next.y < client.world.getBottomY() || velocity.lengthSquared() < 0.001) {
					break;
				}

				drawSegment(lines, entry, camera, pos, next, color);
				pos = next;
			}
		}
	}

	private static int projectileColor(ClientPlayerEntity self, Entity owner) {
		if (owner == self) {
			return COLOR_SELF;
		}

		if (owner instanceof PlayerEntity player && self.isTeammate(player)) {
			return COLOR_TEAM;
		}

		return COLOR_OTHER;
	}

	private static void drawSegment(VertexConsumer lines, MatrixStack.Entry entry, Vec3d camera, Vec3d from, Vec3d to, int color) {
		float dx = (float) (to.x - from.x);
		float dy = (float) (to.y - from.y);
		float dz = (float) (to.z - from.z);
		float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

		if (length < 1.0E-4F) {
			return;
		}

		float nx = dx / length;
		float ny = dy / length;
		float nz = dz / length;

		lines.vertex(entry, (float) (from.x - camera.x), (float) (from.y - camera.y), (float) (from.z - camera.z))
			.color(color)
			.normal(entry, nx, ny, nz)
			.lineWidth(2.0F);
		lines.vertex(entry, (float) (to.x - camera.x), (float) (to.y - camera.y), (float) (to.z - camera.z))
			.color(color)
			.normal(entry, nx, ny, nz)
			.lineWidth(2.0F);
	}
}
