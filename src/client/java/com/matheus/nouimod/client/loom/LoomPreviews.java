package com.matheus.nouimod.client.loom;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where a loom's pattern previews float, and which one the player is aiming at. Like the
 * stonecutter's: rows on an arc curving around the viewer, each facing them, in vanilla's loom
 * order, read left to right and top to bottom. They're in the air, so the renderer works out
 * which one is aimed at each frame and {@code MinecraftUseMixin} sends the click.
 */
public final class LoomPreviews {
	/** A preview banner's size, in blocks (a banner's flag is twice as tall as wide). */
	public static final float WIDTH = 0.14F;
	public static final float HEIGHT = 0.28F;
	private static final float SPACING = 0.17F;
	private static final float ROW_SPACING = 0.33F;
	private static final int MAX_PER_ROW = 10;
	/** Height of the bottom row's centres above the loom's bottom. */
	private static final float BOTTOM_ROW = 1.55F;
	private static final float FORWARD = 0.1F;
	private static final float RADIUS = 1.6F;
	/** The clickable area is this much bigger than the preview on each side. */
	private static final float HIT_PADDING = 0.015F;

	/** One preview: its centre, which way is its right, and which way it faces (its top is up). */
	public record Spot(Vec3 centre, Vec3 right, Vec3 front) {
	}

	/** A pattern being aimed at, on one loom. */
	public record Aim(BlockPos pos, Holder<BannerPattern> pattern) {
	}

	private static @Nullable Aim aim;
	private static long aimedAt = Long.MIN_VALUE;

	private LoomPreviews() {
	}

	/** Where {@code count} previews go for a viewer at {@code eye}. */
	public static List<Spot> spots(final BlockPos pos, final int count, final Vec3 eye) {
		List<Spot> spots = new ArrayList<>(count);
		if (count == 0) {
			return spots;
		}
		Vec3 centre = Vec3.atBottomCenterOf(pos);
		double dx = eye.x - centre.x;
		double dz = eye.z - centre.z;
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0E-4) {
			dx = 0.0;
			dz = 1.0;
		} else {
			dx /= length;
			dz /= length;
		}
		int rows = (count + MAX_PER_ROW - 1) / MAX_PER_ROW;
		int perRow = (count + rows - 1) / rows;
		double ox = centre.x + dx * (FORWARD + RADIUS);
		double oz = centre.z + dz * (FORWARD + RADIUS);
		double step = SPACING / RADIUS;
		for (int i = 0; i < count; i++) {
			int row = i / perRow;
			int inRow = Math.min(perRow, count - row * perRow);
			int column = i % perRow;
			double angle = (column - (inRow - 1) / 2.0) * step; // positive is to the viewer's right
			double fx = dx * Math.cos(angle) - dz * Math.sin(angle);
			double fz = dx * Math.sin(angle) + dz * Math.cos(angle);
			double y = centre.y + BOTTOM_ROW + (rows - 1 - row) * ROW_SPACING;
			spots.add(new Spot(new Vec3(ox - fx * RADIUS, y, oz - fz * RADIUS), new Vec3(fz, 0.0, -fx), new Vec3(fx, 0.0, fz)));
		}
		return spots;
	}

	/** The preview the line of sight passes through, and how far away: {index, distance}, or null. */
	public static double @Nullable [] aimedAt(final List<Spot> spots, final Vec3 eye, final Vec3 look, final double reach) {
		double[] best = null;
		for (int i = 0; i < spots.size(); i++) {
			Spot spot = spots.get(i);
			double facing = look.dot(spot.front());
			if (facing > -1.0E-6) {
				continue;
			}
			double distance = spot.centre().subtract(eye).dot(spot.front()) / facing;
			if (distance < 0.0 || distance > reach || (best != null && distance >= best[1])) {
				continue;
			}
			Vec3 fromCentre = eye.add(look.scale(distance)).subtract(spot.centre());
			if (Math.abs(fromCentre.dot(spot.right())) <= WIDTH / 2.0 + HIT_PADDING && Math.abs(fromCentre.y) <= HEIGHT / 2.0 + HIT_PADDING) {
				best = new double[] {i, distance};
			}
		}
		return best;
	}

	// ---- What's aimed at, for the click -----------------------------------------------------------

	public static void set(final Aim newAim) {
		aim = newAim;
		aimedAt = gameTime();
	}

	public static void clear(final BlockPos pos) {
		if (aim != null && aim.pos().equals(pos)) {
			aim = null;
		}
	}

	public static @Nullable Aim current() {
		return gameTime() - aimedAt <= 1 ? aim : null;
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
