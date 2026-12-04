package com.matheus.nouimod.chest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where a chest's items stand while its lid is open, and which one the player is looking at.
 * Used by the server (to know which stack a click takes) and the client (to draw them), so
 * both always agree.
 *
 * <p>The items stand upright on the dark square inside the chest, facing out of its front,
 * in 3 rows of 9 like cards in a box. Slot 0-8 is the back row, which fills first, so the box
 * looks fuller as it fills up. Back rows stand a little higher so they peek over the front
 * ones. In a double chest each half shows its own 27 slots, so together they make 3 rows of 18.
 * Ender chests work the same, showing the looking player's own ender chest items.
 *
 * <p>Positions are in a frame centred on the block: "across" toward the viewer's right,
 * "up", and "out" of the chest's front.
 */
public final class ChestLayout {
	public static final int COLUMNS = 9;
	public static final int ROWS = 3;
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** Items are 3.2 pixels wide, so neighbours overlap, like a fanned-out hand of cards. */
	public static final float ITEM_SCALE = 3.2F * PX;
	/**
	 * Each item's clickable square is this much bigger than the item on every side, so a click
	 * that just misses still grabs it.
	 */
	private static final float HIT_PADDING = 0.7F * PX;

	/** The top of the chest's base, where the items stand: 10 pixels up, i.e. 2 above the centre. */
	private static final float FLOOR = 2.0F * PX;
	/** How far each row stands out of the front: back, middle, front. The dark square spans -5 to 5. */
	private static final float[] ROW_OUT = {-3.5F * PX, 0.0F, 3.5F * PX};
	/** How much higher each row stands, so the back ones peek over the front ones. */
	private static final float[] ROW_LIFT = {2.2F * PX, 1.1F * PX, 0.0F};
	/**
	 * Each column sits this much further out than the one to its left, so overlapping items
	 * never share a depth (which would make them flicker into each other). More than an item's
	 * thickness (0.15 pixels).
	 */
	private static final float COLUMN_STAGGER = 0.2F * PX;

	private ChestLayout() {
	}

	/** Which way the front faces. Chests and ender chests share this property. */
	public static Direction facing(final BlockState state) {
		return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
	}

	/** The viewer's right when looking at the chest's front. */
	public static Direction right(final BlockState state) {
		return facing(state).getCounterClockWise();
	}

	/** True for half of a double chest (ender chests are always single). */
	private static boolean isDouble(final BlockState state) {
		return state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
	}

	/**
	 * A slot's centre as {across, up, out}, in blocks from the middle of the block.
	 * The dark square is 10 pixels wide (-5 to 5) on a single chest; on each half of a double
	 * chest it runs 13 pixels, from its 2-pixel rim right up to the middle of the double chest.
	 */
	public static float[] slotOffset(final BlockState state, final int slot) {
		float from = -5.0F * PX;
		float to = 5.0F * PX;
		if (isDouble(state)) {
			if (ChestBlock.getConnectedDirection(state) == right(state)) {
				to = 8.0F * PX;
			} else {
				from = -8.0F * PX;
			}
		}
		int row = slot / COLUMNS;
		int column = slot % COLUMNS;
		float across = from + (column + 0.5F) * (to - from) / COLUMNS;
		float up = FLOOR + ROW_LIFT[row] + ITEM_SCALE / 2.0F;
		float out = ROW_OUT[row] + column * COLUMN_STAGGER;
		return new float[] {across, up, out};
	}

	/** A slot's centre in the world. */
	public static Vec3 slotCentre(final BlockState state, final BlockPos pos, final int slot) {
		float[] offset = slotOffset(state, slot);
		Vec3 right = Vec3.atLowerCornerOf(right(state).getUnitVec3i());
		Vec3 out = Vec3.atLowerCornerOf(facing(state).getUnitVec3i());
		return Vec3.atCenterOf(pos).add(right.scale(offset[0])).add(0.0, offset[1], 0.0).add(out.scale(offset[2]));
	}

	/** A spot in a chest: which half, and which of its 27 slots. */
	public record Hit(BlockPos pos, int slot) {
	}

	/**
	 * Where a chest's items are kept: the block entity for a normal chest, the player's own
	 * inventory for an ender chest. Null if there's nothing there.
	 */
	@FunctionalInterface
	public interface Contents {
		@Nullable Container at(BlockPos half);
	}

	/**
	 * The nearest non-empty item the player's line of sight passes through, in this chest and
	 * (for a double chest) its other half, or null. Items are treated as flat squares facing
	 * out of the front, the way they're drawn, padded a little to be easy to hit.
	 */
	public static @Nullable Hit lookedAt(
		final Level level, final BlockPos pos, final BlockState state, final Vec3 eye, final Vec3 look, final double reach, final Contents contents
	) {
		Hit best = null;
		double bestDistance = reach;
		double halfSize = ITEM_SCALE / 2.0 + HIT_PADDING;
		for (BlockPos half : halves(pos, state)) {
			BlockState halfState = level.getBlockState(half);
			Container items = contents.at(half);
			if (halfState.getBlock() != state.getBlock() || items == null) {
				continue;
			}
			Vec3 right = Vec3.atLowerCornerOf(right(halfState).getUnitVec3i());
			Vec3 out = Vec3.atLowerCornerOf(facing(halfState).getUnitVec3i());
			double facingAmount = look.dot(out);
			if (Math.abs(facingAmount) < 1.0E-6) {
				continue; // looking exactly side-on: can't pass through any of them
			}
			for (int slot = 0; slot < Math.min(COLUMNS * ROWS, items.getContainerSize()); slot++) {
				if (items.getItem(slot).isEmpty()) {
					continue;
				}
				Vec3 centre = slotCentre(halfState, half, slot);
				double distance = centre.subtract(eye).dot(out) / facingAmount;
				if (distance < 0.0 || distance >= bestDistance) {
					continue;
				}
				Vec3 fromCentre = eye.add(look.scale(distance)).subtract(centre);
				if (Math.abs(fromCentre.dot(right)) <= halfSize && Math.abs(fromCentre.y) <= halfSize) {
					best = new Hit(half, slot);
					bestDistance = distance;
				}
			}
		}
		return best;
	}

	/**
	 * Whether the player's line of sight goes into the space where the items stand (above the
	 * dark square, up to the top of the tallest row), in this chest or its other half. A click
	 * there that misses every item does nothing, instead of closing the lid by accident.
	 */
	public static boolean looksInside(final Level level, final BlockPos pos, final BlockState state, final Vec3 eye, final Vec3 look, final double reach) {
		Vec3 end = eye.add(look.scale(reach));
		for (BlockPos half : halves(pos, state)) {
			BlockState halfState = level.getBlockState(half);
			if (halfState.getBlock() != state.getBlock()) {
				continue;
			}
			// The inside, as a box in world space. Its corners are the corners of the dark square
			// (via slot positions, which already know where a double chest's square ends).
			double inset = 5.0 * PX;
			double bottom = half.getY() + 0.5 + FLOOR;
			double top = bottom + ROW_LIFT[0] + ITEM_SCALE + HIT_PADDING;
			Direction right = right(halfState);
			Direction out = facing(halfState);
			float[] first = slotOffset(halfState, 0);
			float[] last = slotOffset(halfState, COLUMNS - 1);
			double columnHalfGap = (last[0] - first[0]) / (COLUMNS - 1) / 2.0;
			double fromAcross = first[0] - columnHalfGap;
			double toAcross = last[0] + columnHalfGap;
			Vec3 centre = Vec3.atCenterOf(half);
			Vec3 cornerA = centre.add(Vec3.atLowerCornerOf(right.getUnitVec3i()).scale(fromAcross)).add(Vec3.atLowerCornerOf(out.getUnitVec3i()).scale(-inset));
			Vec3 cornerB = centre.add(Vec3.atLowerCornerOf(right.getUnitVec3i()).scale(toAcross)).add(Vec3.atLowerCornerOf(out.getUnitVec3i()).scale(inset));
			AABB inside = new AABB(cornerA.x, bottom, cornerA.z, cornerB.x, top, cornerB.z);
			if (inside.contains(eye) || inside.clip(eye, end).isPresent()) {
				return true;
			}
		}
		return false;
	}

	/** This chest, plus its other half if it's a double chest. The left half (as seen from the front) comes first. */
	public static BlockPos[] halves(final BlockPos pos, final BlockState state) {
		if (!isDouble(state)) {
			return new BlockPos[] {pos};
		}
		BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
		boolean otherIsOnRight = ChestBlock.getConnectedDirection(state) == right(state);
		return otherIsOnRight ? new BlockPos[] {pos, other} : new BlockPos[] {other, pos};
	}
}
