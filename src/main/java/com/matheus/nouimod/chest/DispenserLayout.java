package com.matheus.nouimod.chest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where a dispenser's or dropper's 9 items are shown: lying flat in a 3 by 3 grid (like the
 * screen's) on whichever face points most toward the viewer. Which way it shoots doesn't
 * matter for putting items in, so every face works the same. Row 1 is the top row as you see it:
 * on the top and bottom faces the grid turns to read the right way up from where you are.
 */
public final class DispenserLayout {
	public static final int SLOTS = 9;
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** The grid covers all but a 1-pixel rim: 3 cells of 4.67 pixels. */
	private static final float CELL = 14.0F / 3.0F * PX;
	/** Items fill most of their cell, leaving a small gap between them. */
	private static final float SIZE = 4.0F * PX;
	/** Items sit this far off the surface, so they don't flicker into it. */
	private static final float LIFT = PX / 32.0F;

	private DispenserLayout() {
	}

	/** Where all 9 items go for a viewer at {@code eye}. */
	public static Spots.Spot[] spots(final BlockState state, final BlockPos pos, final Vec3 eye) {
		Vec3 centre = Vec3.atCenterOf(pos);
		Direction front = Spots.facingViewer(centre, eye);
		Direction shoots = state.getValue(DispenserBlock.FACING);
		Direction fallback = shoots.getAxis().isHorizontal() ? shoots : Direction.NORTH;
		Direction up = front.getAxis().isHorizontal() ? Direction.UP : Spots.uprightFor(front, centre, eye, fallback);
		Direction right = Spots.cross(up, front);
		Spots.Spot[] spots = new Spots.Spot[SLOTS];
		for (int slot = 0; slot < SLOTS; slot++) {
			int row = slot / 3;
			int column = slot % 3;
			Vec3 at = centre
				.add(Spots.along(front, 0.5 + LIFT))
				.add(Spots.along(right, (column - 1) * CELL))
				.add(Spots.along(up, (1 - row) * CELL));
			// The whole cell counts as clicking the item.
			spots[slot] = new Spots.Spot(at, right, up, front, SIZE, CELL);
		}
		return spots;
	}
}
