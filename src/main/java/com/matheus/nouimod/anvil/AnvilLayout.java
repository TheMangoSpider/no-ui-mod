package com.matheus.nouimod.anvil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Where an anvil's 2 items lie on its top, so clicks (server) and drawing (client) agree.
 *
 * <p>The top is 10 pixels wide and 16 long; the long way runs left to right for whoever placed
 * it. The item to work on lies on the left, the material, book or second item on the right,
 * like the anvil screen.
 */
public final class AnvilLayout {
	/** One texture pixel, in blocks. */
	private static final double PX = 1.0 / 16.0;
	/** Slot centres along the top, in pixels from the middle: left, right. */
	public static final float[] SLOT_ALONG_PIXELS = {-4.5F, 4.5F};
	public static final float SLOT_PIXELS = 4.5F;

	private AnvilLayout() {
	}

	/** Left to right along the top, for whoever placed it. */
	public static Direction along(final BlockState state) {
		return state.getValue(AnvilBlock.FACING);
	}

	/** Toward whoever placed it. */
	public static Direction toward(final BlockState state) {
		return state.getValue(AnvilBlock.FACING).getClockWise();
	}

	/** Which slot (0 left, 1 right) a click on the top landed on, or -1 if it landed around them. */
	public static int slotAt(final BlockState state, final BlockPos pos, final BlockHitResult hit) {
		if (hit.getDirection() != Direction.UP) {
			return -1;
		}
		Vec3 fromCentre = hit.getLocation().subtract(Vec3.atCenterOf(pos));
		double along = fromCentre.dot(Vec3.atLowerCornerOf(along(state).getUnitVec3i())) / PX;
		double across = fromCentre.dot(Vec3.atLowerCornerOf(toward(state).getUnitVec3i())) / PX;
		double half = SLOT_PIXELS / 2.0 + 0.25;
		if (Math.abs(across) > half) {
			return -1;
		}
		for (int slot = 0; slot < 2; slot++) {
			if (Math.abs(along - SLOT_ALONG_PIXELS[slot]) <= half) {
				return slot;
			}
		}
		return -1;
	}
}
