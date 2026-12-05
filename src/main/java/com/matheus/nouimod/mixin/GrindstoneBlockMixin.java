package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.grindstone.GrindstoneBlockEntity;
import com.matheus.nouimod.grindstone.GrindstoneInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla grindstones get a block entity to hold the items on them, and take clicks instead of
 * opening a screen. See {@link GrindstoneInteractions}.
 */
@Mixin(GrindstoneBlock.class)
public abstract class GrindstoneBlockMixin extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock {
	protected GrindstoneBlockMixin(final Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new GrindstoneBlockEntity(pos, state);
	}

	/** Replaces opening the grindstone screen. */
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$clickWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult,
		final CallbackInfoReturnable<InteractionResult> cir
	) {
		if (SwitchedOff.off(Machine.GRINDSTONE)) {
			if (SwitchedOff.giveBack(level, pos, player)) {
				cir.setReturnValue(InteractionResult.SUCCESS);
			}
			return; // vanilla
		}
		cir.setReturnValue(GrindstoneInteractions.useWithoutItem(state, level, pos, player));
	}

	/** Vanilla grindstones don't handle clicks with an item at all; we add it to put items on. */
	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.GRINDSTONE)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS
				: super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
		}
		return GrindstoneInteractions.useItemOn(itemStack, level, pos, player);
	}
}
