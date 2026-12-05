package com.matheus.nouimod.grindstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

/**
 * Where a grindstone's 2 items show, and which one the player is looking at. Used by the
 * server (for clicks) and the client (for drawing), so both always agree.
 *
 * <p>Like a dispenser, the items go on whichever part faces the viewer most, all the way
 * around: on the grey stone wheel (its rim, front, back, top and bottom) or, from the sides,
 * on the wooden pivot and leg. The grindstone can stand on the floor, hang on a wall or from
 * the ceiling; the spots are laid out on the model and turned the same way the game turns it.
 * The first slot is the upper one as you see it.
 */
public final class GrindstoneLayout {
	public static final int SLOTS = 2;
	/** Items sit this far off the surface (in pixels), so they don't flicker into it. */
	private static final float LIFT = 1.0F / 32.0F;

	private GrindstoneLayout() {
	}

	/**
	 * Where one item goes, in the world: its centre, which way it faces, which way its top
	 * points, its size and clickable size (in blocks). {@code right} completes the frame.
	 */
	public record Spot(Vec3 centre, Direction right, Direction up, Direction front, float size, float hitSize) {
	}

	/**
	 * One face of the model to show the items on (grindstone standing on the floor, facing
	 * north): its outward direction, and the 2 item centres and sizes, in model pixels.
	 */
	private record ModelFace(Direction normal, float[] first, float firstSize, float[] second, float secondSize) {
	}

	/** The wheel spans x 4-12, y 4-16, z 2-14; the pivots and legs stick out at x 2-4 and 12-14. */
	private static final ModelFace[] FACES = {
		// The wheel's rim: front, back, top and bottom, 8 pixels wide and 12 long.
		new ModelFace(Direction.NORTH, new float[] {8, 12.5F, 2}, 4.5F, new float[] {8, 7.5F, 2}, 4.5F),
		new ModelFace(Direction.SOUTH, new float[] {8, 12.5F, 14}, 4.5F, new float[] {8, 7.5F, 14}, 4.5F),
		new ModelFace(Direction.UP, new float[] {8, 16, 5}, 4.5F, new float[] {8, 16, 11}, 4.5F),
		new ModelFace(Direction.DOWN, new float[] {8, 4, 5}, 4.5F, new float[] {8, 4, 11}, 4.5F),
		// The sides: one on the wooden pivot (6 pixels square), one on the leg below it (4 wide).
		new ModelFace(Direction.EAST, new float[] {14, 10, 8}, 4.5F, new float[] {14, 3.5F, 8}, 3.5F),
		new ModelFace(Direction.WEST, new float[] {2, 10, 8}, 4.5F, new float[] {2, 3.5F, 8}, 3.5F),
	};

	/** Where both items go for a viewer at {@code eye}. Slot 0 is the upper one as they see it. */
	public static Spot[] spots(final BlockState state, final BlockPos pos, final Vec3 eye) {
		int xTurn = xRotation(state);
		int yTurn = yRotation(state);
		Vec3 corner = Vec3.atLowerCornerOf(pos);
		Vec3 toViewer = eye.subtract(Vec3.atCenterOf(pos));

		// The face pointing most toward the viewer.
		ModelFace best = FACES[0];
		Direction bestNormal = turn(best.normal(), xTurn, yTurn);
		for (ModelFace face : FACES) {
			Direction normal = turn(face.normal(), xTurn, yTurn);
			if (dot(normal, toViewer) > dot(bestNormal, toViewer)) {
				best = face;
				bestNormal = normal;
			}
		}

		// Upright for the viewer: on a side the tops point up; on a top or bottom, away from / toward them.
		Direction up = bestNormal.getAxis().isHorizontal() ? Direction.UP : uprightFor(bestNormal, toViewer);
		Direction right = Direction.getNearest(up.getUnitVec3i().cross(bestNormal.getUnitVec3i()), Direction.EAST);
		Vec3 lift = Vec3.atLowerCornerOf(bestNormal.getUnitVec3i()).scale(LIFT / 16.0);
		Vec3 a = corner.add(turn(best.first(), xTurn, yTurn)).add(lift);
		Vec3 b = corner.add(turn(best.second(), xTurn, yTurn)).add(lift);
		Spot first = new Spot(a, right, up, bestNormal, best.firstSize() / 16.0F, (best.firstSize() + 0.5F) / 16.0F);
		Spot second = new Spot(b, right, up, bestNormal, best.secondSize() / 16.0F, (best.secondSize() + 0.5F) / 16.0F);
		// Slot 0 is whichever is higher as the viewer sees it.
		Vec3 upVec = Vec3.atLowerCornerOf(up.getUnitVec3i());
		return a.dot(upVec) >= b.dot(upVec) ? new Spot[] {first, second} : new Spot[] {second, first};
	}

	/** The item the player's line of sight passes through, or -1. */
	public static int lookedAt(final Spot[] spots, final Vec3 eye, final Vec3 look, final double reach, final Container items) {
		int best = -1;
		double bestDistance = reach;
		for (int slot = 0; slot < spots.length; slot++) {
			if (items.getItem(slot).isEmpty()) {
				continue;
			}
			Spot spot = spots[slot];
			Vec3 front = Vec3.atLowerCornerOf(spot.front().getUnitVec3i());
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
			if (Math.abs(fromCentre.dot(Vec3.atLowerCornerOf(spot.right().getUnitVec3i()))) <= half
				&& Math.abs(fromCentre.dot(Vec3.atLowerCornerOf(spot.up().getUnitVec3i()))) <= half) {
				best = slot;
				bestDistance = distance;
			}
		}
		return best;
	}

	// ---- Turning the model the way the game does (see the grindstone's blockstate file) -------

	private static int xRotation(final BlockState state) {
		return switch (state.getValue(GrindstoneBlock.FACE)) {
			case FLOOR -> 0;
			case WALL -> 90;
			case CEILING -> 180;
		};
	}

	private static int yRotation(final BlockState state) {
		Direction facing = state.getValue(GrindstoneBlock.FACING);
		if (state.getValue(GrindstoneBlock.FACE) == AttachFace.CEILING) {
			facing = facing.getOpposite(); // upside down, so the turn is half a circle on
		}
		return switch (facing) {
			case EAST -> 90;
			case SOUTH -> 180;
			case WEST -> 270;
			default -> 0;
		};
	}

	/** A model point (in pixels) turned like the block, in blocks from the corner. */
	private static Vec3 turn(final float[] pixels, final int xTurn, final int yTurn) {
		double[] v = turn(pixels[0] - 8.0, pixels[1] - 8.0, pixels[2] - 8.0, xTurn, yTurn);
		return new Vec3(v[0] / 16.0 + 0.5, v[1] / 16.0 + 0.5, v[2] / 16.0 + 0.5);
	}

	private static Direction turn(final Direction direction, final int xTurn, final int yTurn) {
		double[] v = turn(direction.getStepX(), direction.getStepY(), direction.getStepZ(), xTurn, yTurn);
		return Direction.getNearest(new Vec3i((int) Math.round(v[0]), (int) Math.round(v[1]), (int) Math.round(v[2])), Direction.NORTH);
	}

	/**
	 * Blockstate rotations: first around x (each quarter turn takes up to north and north to
	 * down), then around y (each quarter turn takes north to east).
	 */
	private static double[] turn(final double x, final double y, final double z, final int xTurn, final int yTurn) {
		double px = x;
		double py = y;
		double pz = z;
		for (int i = 0; i < xTurn / 90; i++) {
			double ny = pz;
			double nz = -py;
			py = ny;
			pz = nz;
		}
		for (int i = 0; i < yTurn / 90; i++) {
			double nx = -pz;
			double nz = px;
			px = nx;
			pz = nz;
		}
		return new double[] {px, py, pz};
	}

	private static double dot(final Direction direction, final Vec3 v) {
		return direction.getStepX() * v.x + direction.getStepY() * v.y + direction.getStepZ() * v.z;
	}

	/** On a top face the item tops point away from the viewer; on a bottom face, toward them. */
	private static Direction uprightFor(final Direction face, final Vec3 toViewer) {
		if (toViewer.x * toViewer.x + toViewer.z * toViewer.z < 1.0E-4) {
			return Direction.NORTH;
		}
		Direction awayFromViewer = Direction.getApproximateNearest(-toViewer.x, 0.0, -toViewer.z);
		return face == Direction.DOWN ? awayFromViewer.getOpposite() : awayFromViewer;
	}
}
