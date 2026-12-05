package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.cartography.CartographyTableBlockEntity;
import com.matheus.nouimod.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla cartography tables get a block entity for the map laid on top, and take clicks
 * instead of opening a screen:
 * <ul>
 *   <li>a filled map: lay it on the table (swapping with the one there);</li>
 *   <li>paper, a glass pane or an empty map: zoom out, lock or copy the map on the table;</li>
 *   <li>empty hand: take the map back.</li>
 * </ul>
 */
@Mixin(CartographyTableBlock.class)
public abstract class CartographyTableBlockMixin extends Block implements EntityBlock {
	protected CartographyTableBlockMixin(final Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new CartographyTableBlockEntity(pos, state);
	}

	/** Sends the map's picture to nearby players (server only). */
	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(final Level level, final BlockState state, final BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModBlocks.CARTOGRAPHY_TABLE_ENTITY) {
			return null;
		}
		return (BlockEntityTicker<T>) (BlockEntityTicker<CartographyTableBlockEntity>) CartographyTableBlockEntity::serverTick;
	}

	/** Replaces opening the cartography screen. */
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$clickWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult,
		final CallbackInfoReturnable<InteractionResult> cir
	) {
		if (SwitchedOff.off(Machine.CARTOGRAPHY_TABLE)) {
			if (SwitchedOff.giveBack(level, pos, player)) {
				cir.setReturnValue(InteractionResult.SUCCESS);
			}
			return; // vanilla
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof CartographyTableBlockEntity table) {
			table.take(serverLevel, player);
		}
		cir.setReturnValue(InteractionResult.SUCCESS);
	}

	/** Like vanilla, where clicking a cartography table with anything opens it, you sneak to place a block against one. */
	@Override
	protected InteractionResult useItemOn(
		final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player,
		final InteractionHand hand, final BlockHitResult hitResult
	) {
		if (SwitchedOff.off(Machine.CARTOGRAPHY_TABLE)) {
			return SwitchedOff.giveBack(level, pos, player) ? InteractionResult.SUCCESS
				: super.useItemOn(stack, state, level, pos, player, hand, hitResult);
		}
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof CartographyTableBlockEntity table) {
			boolean done;
			if (stack.has(DataComponents.MAP_ID)) {
				table.putMap(serverLevel, stack, player);
				done = true;
			} else {
				done = table.work(serverLevel, stack, player);
			}
			if (!done) {
				level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			}
		}
		return InteractionResult.SUCCESS;
	}
}
