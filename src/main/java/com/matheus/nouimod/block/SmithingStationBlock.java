package com.matheus.nouimod.block;

import com.matheus.nouimod.block.entity.SmithingStationBlockEntity;
import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A smithing table with no screen. Its 3 slots lie in a line across the top, left to right
 * as seen by whoever placed it: template, the thing to upgrade (armor, tool...), and what to
 * add (ingot, trim material). What you'd get floats above as a hologram.
 * <ul>
 *   <li>Right-click a slot with an item: put one in. (If it doesn't go in that slot but fits
 *       another, it goes there.)</li>
 *   <li>Right-click a slot with an empty hand: take it back.</li>
 *   <li>Right-click the rest of the top (around the slots) or a side with an empty hand:
 *       smith what the hologram shows.</li>
 * </ul>
 */
public class SmithingStationBlock extends BaseEntityBlock {
	/** Points toward the player who placed it, so the slots read left to right for them. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

	/** One texture pixel, in blocks. */
	private static final double PX = 1.0 / 16.0;
	/** The 3 slots' centres across the top, in texture pixels from the middle; they're 4 pixels wide. */
	public static final float[] SLOT_ACROSS_PIXELS = {-4.25F, 0.0F, 4.25F};
	public static final float SLOT_PIXELS = 4.0F;

	public SmithingStationBlock(final Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(final BlockPlaceContext context) {
		return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(final BlockState state, final Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(final BlockState state, final Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new SmithingStationBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.SMITHING_STATION)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS : openVanillaScreen(player);
		}
		if (itemStack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (hitResult.getDirection() != Direction.UP) {
			return InteractionResult.PASS; // a side: act like a normal block (e.g. place a block against it)
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof SmithingStationBlockEntity station) {
			station.place(serverLevel, slotAt(state, pos, hitResult), itemStack, player);
		}
		return InteractionResult.SUCCESS;
	}

	/** Main hand empty. A slot: take it back. Around the slots, or a side: smith. */
	@Override
	protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult) {
		if (SwitchedOff.off(Machine.SMITHING_STATION)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS : openVanillaScreen(player);
		}
		if (!(level.getBlockEntity(pos) instanceof SmithingStationBlockEntity station)) {
			return InteractionResult.PASS;
		}
		int slot = hitResult.getDirection() == Direction.UP ? slotAt(state, pos, hitResult) : -1;
		if (slot >= 0 && !station.getItem(slot).isEmpty()) {
			if (level instanceof ServerLevel serverLevel) {
				station.take(serverLevel, slot, player);
			}
			return InteractionResult.SUCCESS;
		}

		if (slot >= 0 || !station.hasPreview()) {
			return InteractionResult.PASS; // an empty slot, or nothing to make
		}
		if (level instanceof ServerLevel serverLevel) {
			station.smith(serverLevel, player);
		}
		return InteractionResult.SUCCESS;
	}

	private static InteractionResult openVanillaScreen(final Player player) {
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.openMenu(new SimpleMenuProvider(
				(id, inventory, ignored) -> new SmithingMenu(id, inventory, ContainerLevelAccess.NULL),
				Component.translatable("container.upgrade")
			));
		}
		return InteractionResult.SUCCESS;
	}

	/** The viewer's right, for the player who placed it. */
	public static Direction rightOf(final Direction facing) {
		return facing.getOpposite().getClockWise();
	}

	/**
	 * Which slot (0 template, 1 base, 2 addition) a click on the top landed on, or -1 if it
	 * landed around them.
	 */
	public static int slotAt(final BlockState state, final BlockPos pos, final BlockHitResult hitResult) {
		Direction toward = state.getValue(FACING);
		Vec3 fromCentre = hitResult.getLocation().subtract(Vec3.atCenterOf(pos));
		double across = fromCentre.dot(Vec3.atLowerCornerOf(rightOf(toward).getUnitVec3i())) / PX;
		double down = fromCentre.dot(Vec3.atLowerCornerOf(toward.getUnitVec3i())) / PX;
		double half = SLOT_PIXELS / 2.0 + 0.25; // a hair bigger than the item, but not touching the next
		if (Math.abs(down) > half) {
			return -1;
		}
		for (int slot = 0; slot < 3; slot++) {
			if (Math.abs(across - SLOT_ACROSS_PIXELS[slot]) <= half) {
				return slot;
			}
		}
		return -1;
	}
}
