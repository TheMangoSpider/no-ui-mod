package com.matheus.nouimod.chest;

import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.Container;
import net.minecraft.world.phys.Vec3;

/**
 * Items shown flat on a block's surface, one per slot, for the lid-less containers (hoppers,
 * dispensers, droppers), whose items always show on whichever face points toward the viewer.
 * See {@link HopperLayout} and {@link DispenserLayout} for where they go.
 */
public final class Spots {
	private Spots() {
	}

	/**
	 * Where one item goes: its centre, which way it faces, which way its top points, its size
	 * in blocks, and the size of the square that counts as clicking it. {@code right}
	 * completes the frame (up x front).
	 */
	public record Spot(Vec3 centre, Direction right, Direction up, Direction front, float size, float hitSize) {
	}

	/** The face pointing most toward {@code eye}, as seen from {@code centre}. */
	public static Direction facingViewer(final Vec3 centre, final Vec3 eye) {
		return Direction.getApproximateNearest(eye.subtract(centre));
	}

	/**
	 * The non-empty item the player's line of sight passes through (the nearest, if several),
	 * or -1. Each item's clickable area is its {@link Spot#hitSize} square.
	 */
	public static int lookedAt(final Spot[] spots, final Vec3 eye, final Vec3 look, final double reach, final Container items) {
		int best = -1;
		double bestDistance = reach;
		for (int slot = 0; slot < spots.length && slot < items.getContainerSize(); slot++) {
			if (items.getItem(slot).isEmpty()) {
				continue;
			}
			Spot spot = spots[slot];
			Vec3 front = along(spot.front(), 1.0);
			double facingAmount = look.dot(front);
			if (Math.abs(facingAmount) < 1.0E-6) {
				continue;
			}
			double distance = spot.centre().subtract(eye).dot(front) / facingAmount;
			if (distance < 0.0 || distance >= bestDistance) {
				continue;
			}
			Vec3 fromCentre = eye.add(look.scale(distance)).subtract(spot.centre());
			double half = spot.hitSize() / 2.0;
			if (Math.abs(fromCentre.dot(along(spot.right(), 1.0))) <= half && Math.abs(fromCentre.dot(along(spot.up(), 1.0))) <= half) {
				best = slot;
				bestDistance = distance;
			}
		}
		return best;
	}

	/**
	 * Which way the tops of items lying on a top or bottom face should point so they read the
	 * right way up for someone at {@code eye}: away from them on a top face (they're looking
	 * down at it), toward them on a bottom face (they're looking up at it). Snaps to the nearest
	 * side; {@code fallback} if they're straight above or below.
	 */
	public static Direction uprightFor(final Direction face, final Vec3 centre, final Vec3 eye, final Direction fallback) {
		Vec3 away = centre.subtract(eye);
		if (away.x * away.x + away.z * away.z < 1.0E-4) {
			return fallback;
		}
		Direction awayFromViewer = Direction.getApproximateNearest(away.x, 0.0, away.z);
		return face == Direction.DOWN ? awayFromViewer.getOpposite() : awayFromViewer;
	}

	public static Vec3 along(final Direction direction, final double amount) {
		return Vec3.atLowerCornerOf(direction.getUnitVec3i()).scale(amount);
	}

	/** {@code a} x {@code b}, as a direction: with a = up and b = front, the viewer's right. */
	public static Direction cross(final Direction a, final Direction b) {
		Vec3i c = a.getUnitVec3i().cross(b.getUnitVec3i());
		return Direction.getNearest(c, Direction.EAST);
	}
}
