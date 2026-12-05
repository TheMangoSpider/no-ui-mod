package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.crafter.CrafterInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Crafters take clicks on their grid and front instead of opening a screen. See {@link CrafterInteractions}. */
@Mixin(CrafterBlock.class)
public abstract class CrafterBlockMixin extends BaseEntityBlock {
	protected CrafterBlockMixin(final Properties properties) {
		super(properties);
	}

	/** Replaces opening the crafter screen. */
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$clickWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult,
		final CallbackInfoReturnable<InteractionResult> cir
	) {
		if (SwitchedOff.off(Machine.CRAFTER)) {
			if (SwitchedOff.giveBack(level, pos, player)) {
				cir.setReturnValue(InteractionResult.SUCCESS);
			}
			return; // vanilla
		}
		cir.setReturnValue(CrafterInteractions.useWithoutItem(state, level, pos, player, hitResult));
	}

	/** Vanilla crafters don't handle clicks with an item at all; we add it to put items in and fill from a result. */
	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.CRAFTER)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS
				: super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
		}
		return CrafterInteractions.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
	}
}
