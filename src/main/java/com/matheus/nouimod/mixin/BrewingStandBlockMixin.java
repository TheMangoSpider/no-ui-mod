package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.brewing.BrewingInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Brewing stands take clicks instead of opening a screen. Most clicks are sent by the client
 * (see {@link BrewingInteractions}); these are for clicks that land on the block itself anyway.
 */
@Mixin(BrewingStandBlock.class)
public abstract class BrewingStandBlockMixin extends BaseEntityBlock {
	protected BrewingStandBlockMixin(final Properties properties) {
		super(properties);
	}

	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$clickWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult,
		final CallbackInfoReturnable<InteractionResult> cir
	) {
		if (SwitchedOff.off(Machine.BREWING_STAND)) {
			if (SwitchedOff.giveBack(level, pos, player)) {
				cir.setReturnValue(InteractionResult.SUCCESS);
			}
			return; // vanilla
		}
		cir.setReturnValue(BrewingInteractions.useOnBlock(level, pos, player));
	}

	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.BREWING_STAND)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS
				: super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
		}
		return itemStack.isEmpty() ? InteractionResult.TRY_WITH_EMPTY_HAND : BrewingInteractions.useOnBlock(level, pos, player);
	}
}
