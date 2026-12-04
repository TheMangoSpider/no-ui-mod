package com.matheus.nouimod.crafter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Where a crafter's 9 cells are on its grid face, so clicks (server) and drawing (client) agree.
 *
 * <p>The grid is the red 3 by 3 on the crafter's "top" texture, which turns with the crafter
 * (it can face any way). The top of that texture points away from the crafter's front (its
 * mouth), so for whoever placed it the grid reads like the crafting screen: cell 0 is the top
 * left, as seen with the mouth toward you.
 */
public final class CrafterLayout {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** The grid on the texture spans pixels 3 to 13: 3 cells of 3.33 pixels. */
	public static final float CELL = 10.0F / 3.0F * PX;
	private static final float GRID_HALF = 5.0F * PX;

	private CrafterLayout() {
	}

	/**
	 * The grid face's frame: {@code normal} out of the grid face, {@code up} toward cell row 0,
	 * {@code right} toward cell column 2.
	 */
	public record Frame(Direction right, Direction up, Direction normal, Direction front) {
	}

	public static Frame frame(final BlockState state) {
		FrontAndTop orientation = state.getValue(BlockStateProperties.ORIENTATION);
		Direction normal = orientation.top();
		Direction up = orientation.front().getOpposite();
		Vec3i right = up.getUnitVec3i().cross(normal.getUnitVec3i());
		return new Frame(Direction.getNearest(right, Direction.EAST), up, normal, orientation.front());
	}

	/** A cell's centre as {across, up} on the grid face, in blocks from its middle. */
	public static float[] cellOffset(final int cell) {
		return new float[] {(cell % 3 - 1) * CELL, (1 - cell / 3) * CELL};
	}

	/** Which cell (0-8) a click on the grid face landed in, or -1 if it missed the grid or wasn't on that face. */
	public static int cellAt(final BlockState state, final BlockPos pos, final BlockHitResult hit) {
		Frame frame = frame(state);
		if (hit.getDirection() != frame.normal()) {
			return -1;
		}
		Vec3 fromCentre = hit.getLocation().subtract(Vec3.atCenterOf(pos));
		double across = fromCentre.dot(Vec3.atLowerCornerOf(frame.right().getUnitVec3i()));
		double up = fromCentre.dot(Vec3.atLowerCornerOf(frame.up().getUnitVec3i()));
		if (Math.abs(across) > GRID_HALF || Math.abs(up) > GRID_HALF) {
			return -1;
		}
		int column = Math.max(0, Math.min(2, (int) Math.floor((across + GRID_HALF) / CELL)));
		int row = Math.max(0, Math.min(2, (int) Math.floor((GRID_HALF - up) / CELL)));
		return row * 3 + column;
	}
}
