package com.matheus.nouimod.chest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where a hopper's 5 items are shown, and which one the player is looking at. Used by the
 * server (for clicks) and the client (for drawing), so both always agree.
 *
 * <p>Hoppers end up at all sorts of angles, so the items go on whichever part of the hopper's
 * bowl faces the viewer most:
 * <ul>
 *   <li>From above: lying in the bowl like the five on a die (four corners and the middle).</li>
 *   <li>From the side: in a row along the outside of the nearest wall of the bowl.</li>
 *   <li>From below: around the ring under the bowl, spaced evenly around the middle box like
 *       numbers on a clock, slot 1 first at the top as you see it and going round.</li>
 * </ul>
 * The bowl is the same whichever way the spout points. On top and underneath, the items turn to
 * read the right way up from where you are.
 */
public final class HopperLayout {
	public static final int SLOTS = 5;
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** The middle of the bowl: the point we measure "which face is the viewer looking at" from. */
	private static final Vec3 BOWL_CENTRE = new Vec3(0.5, 13.0 * PX, 0.5);

	/** Big enough to fill the bowl, so a full hopper looks full; the corners just overlap the middle one. */
	private static final float TOP_SIZE = 4.5F * PX;
	/** The bowl's floor, inside the walls. */
	private static final float TOP_FLOOR = 11.0F * PX;
	/** The die pattern on the 12-pixel floor: {across, up-the-item} offsets from the middle. */
	private static final float[][] DIE_FIVE = {
		{-3.75F * PX, 3.75F * PX}, {3.75F * PX, 3.75F * PX}, {0.0F, 0.0F}, {-3.75F * PX, -3.75F * PX}, {3.75F * PX, -3.75F * PX}
	};
	/** The middle item sits a hair higher than the corners it overlaps, so they don't flicker into each other. */
	private static final float TOP_MIDDLE_LIFT = 0.2F * PX;

	private static final float SIDE_SIZE = 3.0F * PX;
	/** The outside walls span 10 to 16 pixels up; items sit in the middle. */
	private static final float SIDE_HEIGHT = 13.0F * PX;
	/** Spacing along a wall: 5 items 3 pixels apart, filling 15 of its 16 pixels. */
	private static final float SIDE_SPACING = 3.0F * PX;

	/** As wide as the ring under the bowl (and a touch more), so they're easy to see and grab from far below. */
	private static final float BOTTOM_SIZE = 4.2F * PX;
	/** The underside of the bowl. */
	private static final float BOTTOM_HEIGHT = 10.0F * PX;
	/** The ring under the bowl runs from 4 to 8 pixels out from the middle; items sit halfway. */
	private static final float RING_RADIUS = 6.0F * PX;

	/** Items sit this far off the surface, so they don't flicker into it. */
	private static final float LIFT = PX / 32.0F;

	private HopperLayout() {
	}

	/** The face the viewer at {@code eye} is looking at most: the one pointing most toward them. */
	public static Direction facingViewer(final BlockPos pos, final Vec3 eye) {
		return Spots.facingViewer(Vec3.atLowerCornerOf(pos).add(BOWL_CENTRE), eye);
	}

	/** Where all 5 items go for a viewer at {@code eye}. */
	public static Spots.Spot[] spots(final BlockState state, final BlockPos pos, final Vec3 eye) {
		Direction toward = facingViewer(pos, eye);
		Direction spout = state.getValue(HopperBlock.FACING);
		Direction fallback = spout.getAxis().isHorizontal() ? spout : Direction.NORTH;
		Direction itemTop = toward.getAxis().isHorizontal() ? fallback : Spots.uprightFor(toward, Vec3.atLowerCornerOf(pos).add(BOWL_CENTRE), eye, fallback);
		Vec3 corner = Vec3.atLowerCornerOf(pos);
		Spots.Spot[] spots = new Spots.Spot[SLOTS];

		if (toward == Direction.UP) {
			Direction right = Spots.cross(itemTop, Direction.UP);
			for (int slot = 0; slot < SLOTS; slot++) {
				float lift = LIFT + (slot == 2 ? TOP_MIDDLE_LIFT : 0.0F);
				Vec3 centre = corner.add(0.5, TOP_FLOOR + lift, 0.5)
					.add(Spots.along(right, DIE_FIVE[slot][0]))
					.add(Spots.along(itemTop, DIE_FIVE[slot][1]));
				spots[slot] = new Spots.Spot(centre, right, itemTop, Direction.UP, TOP_SIZE, TOP_SIZE + 0.5F * PX);
			}
		} else if (toward == Direction.DOWN) {
			Direction right = Spots.cross(itemTop, Direction.DOWN);
			for (int slot = 0; slot < SLOTS; slot++) {
				// Around the square ring, starting in the middle of the spout's side: a fifth of the way round each time.
				Vec3 onRing = ringPoint(itemTop, slot / (float) SLOTS);
				Vec3 centre = corner.add(0.5, BOTTOM_HEIGHT - LIFT, 0.5).add(onRing);
				// The items are far apart down here, so each gets a big grab area: easy to hit from far below.
				spots[slot] = new Spots.Spot(centre, right, itemTop, Direction.DOWN, BOTTOM_SIZE, BOTTOM_SIZE + 3.0F * PX);
			}
		} else {
			// A side: the wall facing the viewer. Left to right as they see it.
			Direction right = Spots.cross(Direction.UP, toward);
			for (int slot = 0; slot < SLOTS; slot++) {
				Vec3 centre = corner.add(0.5, SIDE_HEIGHT, 0.5)
					.add(Spots.along(toward, 0.5F + LIFT))
					.add(Spots.along(right, (slot - 2) * SIDE_SPACING));
				spots[slot] = new Spots.Spot(centre, right, Direction.UP, toward, SIDE_SIZE, SIDE_SIZE + 0.5F * PX);
			}
		}
		return spots;
	}

	/**
	 * A point on the square ring under the bowl, {@code fraction} of the way round it (clockwise
	 * seen from above), starting from the middle of the {@code start} side.
	 */
	private static Vec3 ringPoint(final Direction start, final float fraction) {
		// Walk the square's perimeter (side 2r): measured from the middle of the start side.
		float side = 2.0F * RING_RADIUS;
		float distance = fraction * 4.0F * side + side / 2.0F; // from the start side's left end
		Direction edge = start;
		while (distance > side) {
			distance -= side;
			edge = edge.getClockWise();
		}
		// Along this edge, from its left end (seen from above, facing out) to its right end.
		Direction alongEdge = edge.getClockWise();
		return Spots.along(edge, RING_RADIUS).add(Spots.along(alongEdge, distance - RING_RADIUS));
	}

}
