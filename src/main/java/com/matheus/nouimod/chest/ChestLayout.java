package com.matheus.nouimod.chest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.Container;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where an open chest's, ender chest's or barrel's items stand, and which one the player is
 * looking at. Used by the server (to know which stack a click takes) and the client (to draw
 * them), so both always agree.
 *
 * <p>The items stand upright in 3 rows of 9 like cards in a box, facing the viewer. Slot 0-8 is
 * the back row, which fills first, so the box looks fuller as it fills up. Back rows stand a
 * little higher so they peek over the front ones.
 * <ul>
 *   <li>Chests: on the dark square inside, facing out of the front. In a double chest each half
 *       shows its own 27 slots, so together they make 3 rows of 18. Ender chests are the same,
 *       showing the looking player's own items.</li>
 *   <li>Shulker boxes: standing on the base under the lifted lid, like a chest's, facing
 *       whoever opened the box (they have no front of their own).</li>
 *   <li>Barrels: lying flat on the open end in a 6 by 5 grid, like the crafting station's
 *       (27 slots fill 4 and a half rows, from the top left). On a sideways barrel the tops of
 *       the items point up; on one facing up or down, north.</li>
 * </ul>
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

	/** Where a chest's items stand: the top of its base, 10 pixels up, i.e. 2 above the centre. */
	private static final float CHEST_FLOOR = 2.0F * PX;
	/** Where a shulker box's items stand: on top of its base, which is the bottom half of the block. */
	private static final float SHULKER_FLOOR = 0.0F;
	/** Half the width of a shulker box's base the items cover: all but a 2-pixel rim. */
	private static final float SHULKER_HALF_WIDTH = 6.0F * PX;
	/** Where a barrel's items stand: on its open end, the block's surface. */
	private static final float BARREL_FLOOR = 8.0F * PX;
	/** Half the width of the dark square inside a chest, where the items stand. */
	private static final float HALF_WIDTH = 5.0F * PX;
	/** Half the width of a barrel's end that the grid covers: all but a 1-pixel rim. */
	private static final float BARREL_HALF_WIDTH = 7.0F * PX;
	public static final int BARREL_COLUMNS = 6;
	public static final int BARREL_ROWS = 5;
	/** Barrel items are 2.2 pixels wide: as big as fits in a grid cell (2.3 by 2.8 pixels) without touching. */
	private static final float BARREL_ITEM_SCALE = 2.2F * PX;
	/** How far each row stands toward the viewer: back, middle, front. */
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

	/**
	 * Which way the items are arranged, around the middle of the block.
	 *
	 * @param right  across the rows, to the viewer's right
	 * @param up     the way the items stand (their top points this way)
	 * @param front  the way the items face, toward the viewer
	 * @param floor  how far along {@code up} from the block's middle they stand
	 * @param from   where the rows start across, in blocks from the middle
	 * @param to     where the rows end across
	 * @param flat   true when the items lie flat on a face in a grid (barrels) instead of standing
	 *               in rows (chests); then {@code floor} is along {@code front}, and {@code up} is
	 *               just which way the tops of the items point
	 * @param itemScale   how wide each item is drawn, in blocks
	 * @param hitPadding  how much bigger than the item its clickable square is, on every side
	 */
	public record Frame(
		Direction right, Direction up, Direction front, float floor, float from, float to, boolean flat, float itemScale, float hitPadding
	) {
		/** A point given as {across, up, out} from the block's middle, in the world. */
		public Vec3 toWorld(final BlockPos pos, final double across, final double up, final double out) {
			return Vec3.atCenterOf(pos)
				.add(Vec3.atLowerCornerOf(this.right.getUnitVec3i()).scale(across))
				.add(Vec3.atLowerCornerOf(this.up.getUnitVec3i()).scale(up))
				.add(Vec3.atLowerCornerOf(this.front.getUnitVec3i()).scale(out));
		}
	}

	/** The frame for one block: fixed by which way it faces, and for a shulker box, who opened it. */
	public static Frame frame(final BlockGetter level, final BlockPos pos, final BlockState state) {
		if (state.getBlock() instanceof BarrelBlock) {
			return barrelFrame(state.getValue(BarrelBlock.FACING));
		}
		if (state.getBlock() instanceof ShulkerBoxBlock) {
			Direction up = state.getValue(ShulkerBoxBlock.FACING);
			Direction front = level.getBlockEntity(pos) instanceof NoUiShulker shulker ? shulker.nouimod$getFront() : defaultFront(up);
			if (front.getAxis() == up.getAxis()) {
				front = defaultFront(up);
			}
			Vec3i right = up.getUnitVec3i().cross(front.getUnitVec3i());
			return new Frame(
				Direction.getNearest(right, Direction.EAST), up, front, SHULKER_FLOOR, -SHULKER_HALF_WIDTH, SHULKER_HALF_WIDTH, false, ITEM_SCALE, HIT_PADDING
			);
		}
		Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
		if (!isDouble(state)) {
			return chestFrame(facing);
		}
		Direction right = facing.getCounterClockWise();
		// On each half of a double chest the dark square runs 13 pixels, from its 2-pixel rim
		// right up to the middle of the double chest.
		float from = -HALF_WIDTH;
		float to = HALF_WIDTH;
		if (isDouble(state)) {
			if (ChestBlock.getConnectedDirection(state) == right) {
				to = 8.0F * PX;
			} else {
				from = -8.0F * PX;
			}
		}
		return new Frame(right, Direction.UP, facing, CHEST_FLOOR, from, to, false, ITEM_SCALE, HIT_PADDING);
	}

	/**
	 * The frame for a single chest facing {@code facing}. Also used for the chests on chest boats
	 * and chest minecarts, drawn as a chest block (see {@code VehicleChests}).
	 */
	public static Frame chestFrame(final Direction facing) {
		return new Frame(facing.getCounterClockWise(), Direction.UP, facing, CHEST_FLOOR, -HALF_WIDTH, HALF_WIDTH, false, ITEM_SCALE, HIT_PADDING);
	}

	/**
	 * Which way items standing along {@code up} should face to face someone at {@code toViewer}
	 * (relative to the block's middle): the nearest side across {@code up}.
	 */
	public static Direction frontToward(final Direction up, final Vec3 toViewer) {
		Vec3 upAxis = Vec3.atLowerCornerOf(up.getUnitVec3i());
		Vec3 across = toViewer.subtract(upAxis.scale(toViewer.dot(upAxis)));
		return across.lengthSqr() < 1.0E-6 ? defaultFront(up) : Direction.getApproximateNearest(across);
	}

	private static Direction defaultFront(final Direction up) {
		return up.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
	}

	/** Items lie flat on the barrel's open end, facing out of it. */
	private static Frame barrelFrame(final Direction open) {
		Direction up = open.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
		Vec3i right = up.getUnitVec3i().cross(open.getUnitVec3i());
		// No hit padding: lookedAt makes the whole grid cell clickable instead.
		return new Frame(
			Direction.getNearest(right, Direction.EAST), up, open, BARREL_FLOOR, -BARREL_HALF_WIDTH, BARREL_HALF_WIDTH, true, BARREL_ITEM_SCALE, 0.0F
		);
	}

	/** True for half of a double chest (ender chests and barrels are always single). */
	private static boolean isDouble(final BlockState state) {
		return state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
	}

	/** A slot's centre as {across, up, out}, in blocks from the middle of the block. */
	public static float[] slotOffset(final Frame frame, final int slot) {
		if (frame.flat()) {
			int row = slot / BARREL_COLUMNS;
			int column = slot % BARREL_COLUMNS;
			float across = frame.from() + (column + 0.5F) * (frame.to() - frame.from()) / BARREL_COLUMNS;
			float up = BARREL_HALF_WIDTH - (row + 0.5F) * 2.0F * BARREL_HALF_WIDTH / BARREL_ROWS;
			return new float[] {across, up, frame.floor() + PX / 32.0F}; // just off the face
		}
		int row = slot / COLUMNS;
		int column = slot % COLUMNS;
		float across = frame.from() + (column + 0.5F) * (frame.to() - frame.from()) / COLUMNS;
		float up = frame.floor() + ROW_LIFT[row] + frame.itemScale() / 2.0F;
		float out = ROW_OUT[row] + column * COLUMN_STAGGER;
		return new float[] {across, up, out};
	}

	/** A spot in a chest: which half, and which of its 27 slots. */
	public record Hit(BlockPos pos, int slot) {
	}

	/**
	 * Where a chest's items are kept: the block entity for a normal chest or barrel, the
	 * player's own inventory for an ender chest. Null if there's nothing there.
	 */
	@FunctionalInterface
	public interface Contents {
		@Nullable Container at(BlockPos half);
	}

	/**
	 * The nearest non-empty item the player's line of sight passes through, in this block and
	 * (for a double chest) its other half, or null. Items are treated as flat squares facing
	 * the viewer, the way they're drawn, padded a little to be easy to hit.
	 */
	public static @Nullable Hit lookedAt(
		final Level level, final BlockPos pos, final BlockState state, final Vec3 eye, final Vec3 look, final double reach, final Contents contents
	) {
		Hit best = null;
		double bestDistance = reach;
		for (BlockPos half : halves(pos, state)) {
			BlockState halfState = level.getBlockState(half);
			Container items = contents.at(half);
			if (halfState.getBlock() != state.getBlock() || items == null) {
				continue;
			}
			double[] hit = slotHit(frame(level, half, halfState), half, items, eye, look, bestDistance);
			if (hit != null) {
				best = new Hit(half, (int) hit[0]);
				bestDistance = hit[1];
			}
		}
		return best;
	}

	/**
	 * The nearest non-empty item in one block's frame that the line of sight passes through,
	 * closer than {@code maxDistance}: {slot, distance}, or null. {@code half} is where the
	 * block is; for a chest drawn somewhere else (on a boat or minecart) pass
	 * {@link BlockPos#ZERO} and give the eye and look in that chest's own block space.
	 */
	public static double @Nullable [] slotHit(
		final Frame frame, final BlockPos half, final Container items, final Vec3 eye, final Vec3 look, final double maxDistance
	) {
		// A grid item's clickable area is its whole cell (cells don't overlap); a standing
		// item's is the item plus padding.
		double halfAcross = frame.flat() ? BARREL_HALF_WIDTH / BARREL_COLUMNS : frame.itemScale() / 2.0 + frame.hitPadding();
		double halfUp = frame.flat() ? BARREL_HALF_WIDTH / BARREL_ROWS : frame.itemScale() / 2.0 + frame.hitPadding();
		Vec3 right = Vec3.atLowerCornerOf(frame.right().getUnitVec3i());
		Vec3 up = Vec3.atLowerCornerOf(frame.up().getUnitVec3i());
		Vec3 front = Vec3.atLowerCornerOf(frame.front().getUnitVec3i());
		double facingAmount = look.dot(front);
		if (Math.abs(facingAmount) < 1.0E-6) {
			return null; // looking exactly side-on: can't pass through any of them
		}
		double[] best = null;
		double bestDistance = maxDistance;
		for (int slot = 0; slot < Math.min(COLUMNS * ROWS, items.getContainerSize()); slot++) {
			if (items.getItem(slot).isEmpty()) {
				continue;
			}
			float[] offset = slotOffset(frame, slot);
			Vec3 centre = frame.toWorld(half, offset[0], offset[1], offset[2]);
			double distance = centre.subtract(eye).dot(front) / facingAmount;
			if (distance < 0.0 || distance >= bestDistance) {
				continue;
			}
			Vec3 fromCentre = eye.add(look.scale(distance)).subtract(centre);
			if (Math.abs(fromCentre.dot(right)) <= halfAcross && Math.abs(fromCentre.dot(up)) <= halfUp) {
				best = new double[] {slot, distance};
				bestDistance = distance;
			}
		}
		return best;
	}

	/**
	 * Whether the player's line of sight goes into the space where the items stand (over the
	 * dark square or hole, up to the top of the tallest row), in this block or its other half.
	 * A click there that misses every item does nothing, instead of closing it by accident.
	 */
	public static boolean looksInside(final Level level, final BlockPos pos, final BlockState state, final Vec3 eye, final Vec3 look, final double reach) {
		Vec3 end = eye.add(look.scale(reach));
		for (BlockPos half : halves(pos, state)) {
			BlockState halfState = level.getBlockState(half);
			if (halfState.getBlock() != state.getBlock()) {
				continue;
			}
			if (looksInto(frame(level, half, halfState), half, eye, end)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether the line of sight from {@code eye} to {@code end} goes into the space where one
	 * block's items stand. Like {@link #slotHit}, {@code half} may be {@link BlockPos#ZERO} with
	 * the eye in a chest's own block space.
	 */
	public static boolean looksInto(final Frame frame, final BlockPos half, final Vec3 eye, final Vec3 end) {
		// The space is lined up with the block's axes, so two opposite corners make the box.
		AABB inside;
		if (frame.flat()) {
			// A thin slab over the part of the barrel's end the grid covers.
			inside = new AABB(
				frame.toWorld(half, frame.from(), -BARREL_HALF_WIDTH, frame.floor()),
				frame.toWorld(half, frame.to(), BARREL_HALF_WIDTH, frame.floor() + 2.0 * PX)
			);
		} else {
			double top = frame.floor() + ROW_LIFT[0] + frame.itemScale() + HIT_PADDING;
			inside = new AABB(
				frame.toWorld(half, frame.from(), frame.floor(), -HALF_WIDTH),
				frame.toWorld(half, frame.to(), top, HALF_WIDTH)
			);
		}
		return inside.contains(eye) || inside.clip(eye, end).isPresent();
	}

	/** This block, plus its other half if it's a double chest. The left half (as seen from the front) comes first. */
	public static BlockPos[] halves(final BlockPos pos, final BlockState state) {
		if (!isDouble(state)) {
			return new BlockPos[] {pos};
		}
		BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
		Direction right = state.getValue(BlockStateProperties.HORIZONTAL_FACING).getCounterClockWise();
		boolean otherIsOnRight = ChestBlock.getConnectedDirection(state) == right;
		return otherIsOnRight ? new BlockPos[] {pos, other} : new BlockPos[] {other, pos};
	}
}
