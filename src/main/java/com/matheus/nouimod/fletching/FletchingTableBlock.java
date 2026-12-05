package com.matheus.nouimod.fletching;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The vanilla fletching table (vanilla creates it as this; see {@code BlocksMixin}), finally
 * with a use: tipping arrows more cheaply than the crafting table.
 * <ul>
 *   <li>Arrows: lay them on the table (up to a stack).</li>
 *   <li>Glowstone dust: one dust makes one spectral arrow, for as many arrows and dust as you have.</li>
 *   <li>A potion (drinkable, splash or lingering, water too): each one tips two arrows.</li>
 *   <li>Empty hand: take the arrows back.</li>
 * </ul>
 * Like vanilla, where clicking it with anything does nothing, you sneak to place a block against it.
 */
public class FletchingTableBlock extends Block implements EntityBlock {
	public FletchingTableBlock(final Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new FletchingTableBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult) {
		if (SwitchedOff.off(Machine.FLETCHING_TABLE)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS : super.useWithoutItem(state, level, pos, player, hitResult);
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof FletchingTableBlockEntity table) {
			table.take(serverLevel, player);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useItemOn(
		final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (stack.isEmpty() || SwitchedOff.off(Machine.FLETCHING_TABLE)) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof FletchingTableBlockEntity table) {
			table.use(serverLevel, stack, player);
		}
		return InteractionResult.SUCCESS;
	}
}
