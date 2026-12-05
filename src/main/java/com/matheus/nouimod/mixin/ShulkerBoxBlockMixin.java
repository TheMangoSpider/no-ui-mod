package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.chest.ChestInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shulker boxes work like chests (see {@link ChestInteractions}): clicking lifts the lid, and
 * the items stand inside.
 */
@Mixin(ShulkerBoxBlock.class)
public abstract class ShulkerBoxBlockMixin extends BaseEntityBlock {
	protected ShulkerBoxBlockMixin(final Properties properties) {
		super(properties);
	}

	/** Vanilla's check that nothing is in the way of the lid. */
	@Shadow
	private static boolean canOpen(final BlockState state, final Level level, final BlockPos pos, final ShulkerBoxBlockEntity blockEntity) {
		throw new AssertionError();
	}

	/** Replaces opening the shulker box screen. */
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$clickWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult,
		final CallbackInfoReturnable<InteractionResult> cir
	) {
		if (SwitchedOff.off(Machine.SHULKER_BOX)) {
			if (SwitchedOff.giveBack(level, pos, player)) {
				cir.setReturnValue(InteractionResult.SUCCESS);
			}
			return; // vanilla
		}
		boolean canOpen = level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity shulker && canOpen(state, level, pos, shulker);
		cir.setReturnValue(ChestInteractions.useShulkerWithoutItem((ShulkerBoxBlock) (Object) this, state, level, pos, player, canOpen));
	}

	/** Vanilla shulker boxes don't handle clicks with an item at all; we add it to put items in. */
	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.SHULKER_BOX)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS
				: super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
		}
		return ChestInteractions.useShulkerItemOn(itemStack, state, level, pos, player);
	}
}
