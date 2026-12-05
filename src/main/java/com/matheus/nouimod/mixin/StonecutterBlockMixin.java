package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.stonecutter.StonecutterBlockEntity;
import com.matheus.nouimod.stonecutter.StonecutterInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla stonecutters get a block entity to hold the stack on the blade, and take clicks
 * instead of opening a screen. See {@link StonecutterInteractions}.
 */
@Mixin(StonecutterBlock.class)
public abstract class StonecutterBlockMixin extends Block implements EntityBlock {
	protected StonecutterBlockMixin(final Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new StonecutterBlockEntity(pos, state);
	}

	/** Replaces opening the stonecutter screen. */
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$clickWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult,
		final CallbackInfoReturnable<InteractionResult> cir
	) {
		if (SwitchedOff.off(Machine.STONECUTTER)) {
			if (SwitchedOff.giveBack(level, pos, player)) {
				cir.setReturnValue(InteractionResult.SUCCESS);
			}
			return; // vanilla
		}
		cir.setReturnValue(StonecutterInteractions.useWithoutItem(level, pos, player));
	}

	/** Vanilla stonecutters don't handle clicks with an item at all; we add it to put stacks on. */
	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.STONECUTTER)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS
				: super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
		}
		return StonecutterInteractions.useItemOn(itemStack, level, pos, player);
	}
}
