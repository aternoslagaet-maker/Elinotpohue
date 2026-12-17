package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;

/**
 * Isometric "3D" preview drawn with plain GUI textured quads: every cube face is
 * an axis-aligned texture region sheared onto its parallelogram by a 2D affine
 * matrix, so no custom render pipeline is needed. Used by the texture editor and
 * the local skin changer.
 */
public final class IsoSkinPreview {
	private static final float COS = 0.8660254F;
	private static final float SIN = 0.5F;

	private IsoSkinPreview() {
	}

	/** Single-texture cube (block face style); size is the projected width. */
	public static void renderCube(DrawContext context, Identifier texture, int texW, int texH,
			int centerX, int centerY, float size) {
		float perTexel = size / (2.0F * COS * Math.max(1, texW));
		float originX = centerX - size / 2.0F;
		float originY = centerY - perTexel * Math.max(1, texH) / 2.0F;

		face(context, texture, originX, originY, COS * perTexel, -SIN * perTexel, COS * perTexel, SIN * perTexel, 0, 0, texW, texH);
		face(context, texture, originX, originY, COS * perTexel, -SIN * perTexel, 0.0F, perTexel, 0, 0, texW, texH);
		face(context, texture, originX + COS * perTexel * texW, originY - SIN * perTexel * texW,
				COS * perTexel, SIN * perTexel, 0.0F, perTexel, 0, 0, texW, texH);
	}

	/**
	 * Isometric player from a 64x64 skin layout: legs, arms, body, head and hat
	 * layer, each drawn as three visible faces (front, side, top).
	 */
	public static void renderPlayer(DrawContext context, Identifier texture, int centerX, int topY, float unit) {
		float originX = centerX - 3.47F * unit;
		float originY = topY + 7.0F * unit;

		box(context, texture, originX, originY, unit, -4, 20, 0, 4, 12, 4, 0, 16);
		box(context, texture, originX, originY, unit, 0, 20, 0, 4, 12, 4, 16, 48);
		box(context, texture, originX, originY, unit, -8, 8, 0, 4, 12, 4, 40, 16);
		box(context, texture, originX, originY, unit, 4, 8, 0, 4, 12, 4, 32, 48);
		box(context, texture, originX, originY, unit, -4, 8, 0, 8, 12, 4, 16, 16);
		box(context, texture, originX, originY, unit, -4, 0, -2, 8, 8, 8, 0, 0);
		box(context, texture, originX, originY, unit, -4, 0, -2, 8, 8, 8, 32, 0);
	}

	private static void box(DrawContext context, Identifier texture, float originX, float originY, float unit,
			int x0, int y0, int z0, int w, int h, int d, int u, int v) {
		float sx = originX + COS * unit * (x0 + z0);
		float sy = originY + SIN * unit * (z0 - x0) + unit * y0;

		face(context, texture, sx, sy, COS * unit, -SIN * unit, 0.0F, unit, u + d, v + d, w, h);

		float rx = originX + COS * unit * (x0 + w + z0);
		float ry = originY + SIN * unit * (z0 - (x0 + w)) + unit * y0;

		face(context, texture, rx, ry, COS * unit, SIN * unit, 0.0F, unit, u + d + w, v + d, d, h);

		face(context, texture, sx, sy, COS * unit, -SIN * unit, COS * unit, SIN * unit, u + d, v, w, d);
	}

	private static void face(DrawContext context, Identifier texture, float originX, float originY,
			float exX, float exY, float eyX, float eyY, int u, int v, int w, int h) {
		var matrices = context.getMatrices();

		matrices.pushMatrix();
		matrices.mul(new Matrix3x2f(exX, exY, eyX, eyY, originX, originY));
		context.drawTexture(RenderPipelines.GUI_TEXTURED, texture, 0, 0, u, v, w, h, w, h);
		matrices.popMatrix();
	}
}
