package com.matheus.nouimod.block;

import com.matheus.nouimod.block.entity.CraftingStationBlockEntity;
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
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * A crafting table with no screen. Controls:
 * <ul>
 *   <li>Right-click the top with an item: put one into the cell you clicked.</li>
 *   <li>Right-click the top with an empty hand: take that cell's items back.</li>
 *   <li>Right-click a side with an empty hand: craft what the hologram shows.</li>
 * </ul>
 */
public class CraftingStationBlock extends BaseEntityBlock {
	/** Points toward the player who placed it, so the grid reads the right way round for them. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

	public CraftingStationBlock(final Properties properties) {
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
		return new CraftingStationBlockEntity(pos, state);
	}

	/** Called for each hand that holds something (and for an empty main hand). */
	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack,
		final BlockState state,
		final Level level,
		final BlockPos pos,
		final Player player,
		final InteractionHand hand,
		final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.CRAFTING_STATION)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS : openVanillaScreen(player);
		}
		if (itemStack.isEmpty()) {
			// Empty hand: let useWithoutItem handle it (vanilla only does that for the main hand).
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (hitResult.getDirection() != Direction.UP) {
			// Holding something and clicking a side: act like a normal block (e.g. place a block against it).
			return InteractionResult.PASS;
		}
		if (!(level.getBlockEntity(pos) instanceof CraftingStationBlockEntity station)) {
			return InteractionResult.PASS;
		}

		int slot = cellAt(state, pos, hitResult);
		if (slot < 0 || !station.canPlace(slot, itemStack)) {
			// Cell holds something else (or is full). Swallow the click so we don't place a block on top.
			return InteractionResult.SUCCESS;
		}
		if (level instanceof ServerLevel serverLevel) {
			station.place(serverLevel, slot, itemStack, player);
		}
		return InteractionResult.SUCCESS;
	}

	/** Main hand empty. Top face: take items back. Any side: craft. */
	@Override
	protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult) {
		if (SwitchedOff.off(Machine.CRAFTING_STATION)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS : openVanillaScreen(player);
		}
		if (!(level.getBlockEntity(pos) instanceof CraftingStationBlockEntity station)) {
			return InteractionResult.PASS;
		}

		if (hitResult.getDirection() == Direction.UP) {
			int slot = cellAt(state, pos, hitResult);
			if (slot < 0 || station.getItem(slot).isEmpty()) {
				return InteractionResult.PASS;
			}
			if (level instanceof ServerLevel serverLevel) {
				station.take(serverLevel, slot, player);
			}
			return InteractionResult.SUCCESS;
		}

		if (!station.hasPreview()) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel) {
			station.craft(serverLevel, player);
		}
		return InteractionResult.SUCCESS;
	}

	private static InteractionResult openVanillaScreen(final Player player) {
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.openMenu(new SimpleMenuProvider(
				(id, inventory, ignored) -> new CraftingMenu(id, inventory, ContainerLevelAccess.NULL),
				Component.translatable("container.crafting")
			));
		}
		return InteractionResult.SUCCESS;
	}

	/**
	 * Which of the 9 cells (0-8, row by row) a click on the top face landed in, or -1 if it
	 * missed the grid drawn on the texture. Row 0 is the side away from the player who placed
	 * the table, column 0 is their left.
	 *
	 * <p>The crafting table texture's grid runs from pixel 3 to 13 of 16, with lines every
	 * 3 pixels, so the cell centres sit 3 pixels apart around the middle of the block.
	 */
	public static int cellAt(final BlockState state, final BlockPos pos, final BlockHitResult hitResult) {
		double dx = (hitResult.getLocation().x - pos.getX() - 0.5) * 16; // in texture pixels from the centre
		double dz = (hitResult.getLocation().z - pos.getZ() - 0.5) * 16;

		Direction toward = state.getValue(FACING);              // toward the player = down the recipe
		Direction right = toward.getOpposite().getClockWise();  // the player's right

		double down = dx * toward.getStepX() + dz * toward.getStepZ();
		double across = dx * right.getStepX() + dz * right.getStepZ();
		if (Math.abs(down) > GRID_HALF_PIXELS || Math.abs(across) > GRID_HALF_PIXELS) {
			return -1;
		}

		int row = clampCell((int) Math.floor((down + 4.5) / CELL_PIXELS));
		int col = clampCell((int) Math.floor((across + 4.5) / CELL_PIXELS));
		return row * 3 + col;
	}

	/** Distance between cell centres, in texture pixels. */
	public static final float CELL_PIXELS = 3.0F;
	/** Half the grid's width, in texture pixels (the grid spans pixels 3 to 13). */
	public static final float GRID_HALF_PIXELS = 5.0F;

	private static int clampCell(final int i) {
		return Math.max(0, Math.min(2, i));
	}
}
