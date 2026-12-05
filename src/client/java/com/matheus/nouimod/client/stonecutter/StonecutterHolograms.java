package com.matheus.nouimod.client.stonecutter;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where a stonecutter's result holograms float, and which one the player is aiming at.
 *
 * <p>The options float above the blade in rows, on an arc that curves around the viewer, each
 * facing them, read left to right and top to bottom in the same order as the vanilla screen.
 * The holograms are in the air, so the game itself doesn't know they're there: the renderer
 * works out which one is aimed at each frame, and a right-click on it is sent to the server
 * (see {@code MinecraftUseMixin}).
 */
public final class StonecutterHolograms {
	/** Width and height of one hologram, in blocks. */
	public static final float SIZE = 0.24F;
	/** Clickable size (a little bigger, so the gaps between them are small). */
	private static final float HIT_SIZE = 0.3F;
	/** Distance between neighbours, centre to centre. */
	private static final float SPACING = 0.31F;
	private static final int MAX_PER_ROW = 5;
	/** Height of the bottom row's centres above the block's bottom. */
	private static final float BOTTOM_ROW = 1.5F;
	/** How far the middle of the arc sits toward the viewer from the block's centre. */
	private static final float FORWARD = 0.1F;
	/** Radius of the arc; its centre is on the viewer's side. */
	private static final float RADIUS = 1.6F;

	/** One hologram: its centre, which way is its right, and which way it faces (its top is always up). */
	public record Spot(Vec3 centre, Vec3 right, Vec3 front) {
	}

	private StonecutterHolograms() {
	}

	/** Where {@code count} options go for a viewer at {@code eye}, in the world. */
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
		int perRow = (count + rows - 1) / rows; // spread evenly: 7 makes rows of 4 and 3, not 5 and 2
		// The arc's centre, on the viewer's side; the middle of each row is FORWARD from the block centre.
		double ox = centre.x + dx * (FORWARD + RADIUS);
		double oz = centre.z + dz * (FORWARD + RADIUS);
		double step = SPACING / RADIUS;
		for (int i = 0; i < count; i++) {
			int row = i / perRow;
			int inRow = Math.min(perRow, count - row * perRow);
			int column = i % perRow;
			double angle = (column - (inRow - 1) / 2.0) * step; // positive is to the viewer's right
			double cos = Math.cos(angle);
			double sin = Math.sin(angle);
			// The way from the hologram to the arc's centre (the toward-viewer direction, turned).
			double fx = dx * cos - dz * sin;
			double fz = dx * sin + dz * cos;
			double y = centre.y + BOTTOM_ROW + (rows - 1 - row) * SPACING;
			Vec3 at = new Vec3(ox - fx * RADIUS, y, oz - fz * RADIUS);
			spots.add(new Spot(at, new Vec3(fz, 0.0, -fx), new Vec3(fx, 0.0, fz)));
		}
		return spots;
	}

	/** The hologram the line of sight passes through, and how far away it is; or null. */
	public static @Nullable Aim aimedAt(final List<Spot> spots, final Vec3 eye, final Vec3 look, final double reach) {
		Aim best = null;
		double half = HIT_SIZE / 2.0;
		for (int i = 0; i < spots.size(); i++) {
			Spot spot = spots.get(i);
			double facing = look.dot(spot.front());
			if (facing > -1.0E-6) {
				continue; // seen from behind or edge-on
			}
			double distance = spot.centre().subtract(eye).dot(spot.front()) / facing;
			if (distance < 0.0 || distance > reach || (best != null && distance >= best.distance())) {
				continue;
			}
			Vec3 fromCentre = eye.add(look.scale(distance)).subtract(spot.centre());
			if (Math.abs(fromCentre.dot(spot.right())) <= half && Math.abs(fromCentre.y) <= half) {
				best = new Aim(i, distance);
			}
		}
		return best;
	}

	public record Aim(int index, double distance) {
	}

	// ---- Which hologram is aimed at, for the click (set by the renderer every frame) ------------

	private static @Nullable BlockPos hoveredPos;
	private static int hoveredIndex = -1;
	private static double hoveredDistance;
	private static long hoveredAt = Long.MIN_VALUE;

	/** Called by the renderer while the player aims at one of a stonecutter's holograms. */
	public static void setHovered(final BlockPos pos, final int index, final double distance) {
		long now = gameTime();
		// Two stonecutters' holograms lined up: the nearer one wins.
		if (hoveredPos != null && !hoveredPos.equals(pos) && now - hoveredAt <= 1 && distance > hoveredDistance) {
			return;
		}
		hoveredPos = pos.immutable();
		hoveredIndex = index;
		hoveredDistance = distance;
		hoveredAt = now;
	}

	/** Called by the renderer when the player aims away from a stonecutter's holograms. */
	public static void clearHovered(final BlockPos pos) {
		if (pos.equals(hoveredPos)) {
			hoveredPos = null;
			hoveredIndex = -1;
		}
	}

	/** The stonecutter whose hologram the player is aiming at right now, or null. */
	public static @Nullable BlockPos hoveredPos() {
		// The renderer only sets it while it's drawing those holograms, so ignore a stale one.
		return gameTime() - hoveredAt <= 1 ? hoveredPos : null;
	}

	public static int hoveredIndex() {
		return hoveredIndex;
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
