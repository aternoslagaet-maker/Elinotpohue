package org.example.ronin.serverpackcache;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.TridentItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.example.ronin.mixin.PersistentProjectileAccessor;

public final class TrajectoryRenderer {
	private static final int STEPS = 200;
	private static final int COLOR_SELF = 0xFF55FF55;
	private static final int COLOR_TEAM = 0xFF55AAFF;
	private static final int COLOR_OTHER = 0xFFFF5555;

	private TrajectoryRenderer() {
	}

	public static void render(WorldRenderContext context) {
		ModConfig config = ModConfig.get();

		if (config.trajectoryMode == 0 || org.example.ronin.serverpackcache.Stealth.active()) {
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

			if (projectile instanceof PersistentProjectileEntity persistent && ((PersistentProjectileAccessor) persistent).elinotpohue$isInGround()) {
				continue;
			}

			Entity owner = projectile.getOwner();

			if (config.trajectoryMode == 1 && owner != self) {
				continue;
			}

			if (config.trajectoryMode == 2 && !(owner instanceof net.minecraft.entity.player.PlayerEntity player
					&& (self.isTeammate(player) || org.example.ronin.serverpackcache.Friends.isFriend(player)))) {
				continue;
			}

			int color = projectileColor(self, owner);
			Vec3d pos = projectile.getLerpedPos(tickProgress);
			Vec3d velocity = projectile.getVelocity();

			double[] physics = projectilePhysics(projectile);
			drawFlight(client, lines, entry, camera, projectile, pos, velocity, physics[0], physics[1], color, owner);
		}

		drawHeldPreviews(client, self, tickProgress, lines, entry, camera);
	}

	private static void drawHeldPreviews(MinecraftClient client, ClientPlayerEntity self, float tickProgress, VertexConsumer lines, MatrixStack.Entry entry, Vec3d camera) {
		ModConfig config = ModConfig.get();

		for (PlayerEntity player : client.world.getPlayers()) {
			boolean isSelf = player == self;

			if (config.trajectoryMode == 1 && !isSelf) {
				continue;
			}

			if (config.trajectoryMode == 2 && !isSelf
					&& !(self.isTeammate(player) || org.example.ronin.serverpackcache.Friends.isFriend(player))) {
				continue;
			}

			double[] shot = heldShotSpeed(player);

			if (shot == null) {
				continue;
			}

			Vec3d origin = player.getLerpedPos(tickProgress).add(0.0, player.getStandingEyeHeight(), 0.0);
			Vec3d velocity = player.getRotationVec(tickProgress).multiply(shot[0]);
			drawFlight(client, lines, entry, camera, player, origin, velocity, shot[2], shot[1],
				isSelf ? COLOR_SELF : COLOR_OTHER, player);
		}
	}

	private static double[] heldShotSpeed(PlayerEntity player) {
		ItemStack held = player.getMainHandStack();

		if (held.isEmpty()) {
			return null;
		}

		double speed;
		double gravity;
		double drag;

		if (held.isOf(Items.BOW) || looksLikeBow(held)) {
			float charge = 1.0F;

			if (player.isUsingItem() && player.getActiveHand() == Hand.MAIN_HAND) {
				charge = BowItem.getPullProgress(player.getItemUseTime());

				if (charge < 0.1F) {
					return null;
				}
			}

			speed = charge * 3.0;
			gravity = 0.05;
			drag = 0.99;
		} else if (held.isOf(Items.CROSSBOW) || looksLikeCrossbow(held)) {
			boolean loading = player.isUsingItem() && player.getActiveHand() == Hand.MAIN_HAND;

			if (!CrossbowItem.isCharged(held) && !loading) {
				return null;
			}

			speed = 3.15;
			gravity = 0.05;
			drag = 0.99;
		} else if (held.getItem() instanceof TridentItem) {
			speed = 2.5;
			gravity = 0.05;
			drag = 0.99;
		} else if (held.isOf(Items.SNOWBALL) || held.isOf(Items.EGG) || held.isOf(Items.ENDER_PEARL)) {
			speed = 1.5;
			gravity = 0.03;
			drag = 0.99;
		} else {
			return null;
		}

		return new double[]{speed, gravity, drag};
	}

	private static boolean looksLikeBow(ItemStack stack) {
		String id = net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).getPath();
		return !looksLikeCrossbow(stack) && (id.contains("bow") || id.contains("arquer") || id.contains("arche"));
	}

	private static boolean looksLikeCrossbow(ItemStack stack) {
		String id = net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).getPath();
		return id.contains("crossbow") || id.contains("arbalest") || id.contains("arbalet");
	}

	private static double[] projectilePhysics(ProjectileEntity projectile) {
		if (projectile instanceof PersistentProjectileEntity) {
			return new double[]{0.99, 0.05};
		}

		if (projectile instanceof ThrownEntity) {
			return new double[]{0.99, 0.03};
		}

		if (projectile instanceof ExplosiveProjectileEntity) {
			return new double[]{1.0, 0.0};
		}

		return new double[]{0.99, 0.03};
	}

	private static void drawFlight(MinecraftClient client, VertexConsumer lines, MatrixStack.Entry entry, Vec3d camera,
		Entity raycastEntity, Vec3d start, Vec3d velocity, double drag, double gravity, int baseColor, Entity owner) {
		java.util.List<Vec3d> points = new java.util.ArrayList<>();
		points.add(start);
		Vec3d pos = start;
		Vec3d vel = velocity;
		int playerHitIndex = -1;

		for (int i = 0; i < STEPS; i++) {
			vel = vel.multiply(drag).subtract(0.0, gravity, 0.0);
			Vec3d next = pos.add(vel);

			if (next.y < -64.0 || vel.lengthSquared() < 0.001) {
				break;
			}

			BlockHitResult blockHit = client.world.raycast(new RaycastContext(
				pos, next, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, raycastEntity
			));

			if (blockHit.getType() == HitResult.Type.BLOCK) {
				points.add(blockHit.getPos());
				break;
			}

			points.add(next);
			pos = next;

			if (playerHitIndex < 0) {
				for (PlayerEntity player : client.world.getPlayers()) {
					if (player == owner) {
						continue;
					}

					if (player.getBoundingBox().expand(0.1).contains(next)) {
						playerHitIndex = points.size() - 1;
						break;
					}
				}
			}
		}

		int color = playerHitIndex >= 0 ? 0xFFFF3333 : baseColor;

		for (int i = 1; i < points.size(); i++) {
			drawSegment(lines, entry, camera, points.get(i - 1), points.get(i), color);
		}
	}

	private static int projectileColor(ClientPlayerEntity self, Entity owner) {
		if (owner == self) {
			return COLOR_SELF;
		}

		if (owner instanceof net.minecraft.entity.player.PlayerEntity player && Friends.isFriend(player)) {
			return COLOR_TEAM;
		}

		if (owner instanceof net.minecraft.entity.player.PlayerEntity player && self.isTeammate(player)) {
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
