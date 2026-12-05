package com.matheus.nouimod.grindstone;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What clicking a grindstone does, instead of opening its screen. Called from {@code GrindstoneBlockMixin}.
 * <ul>
 *   <li>Holding an item: put it on (a tool, armor, or anything enchanted; one at a time).</li>
 *   <li>Empty hand: grind what's on it, if that makes something.</li>
 *   <li>Empty hand, if there's nothing to grind (or sneaking): take back the item you're looking at.</li>
 * </ul>
 */
public final class GrindstoneInteractions {
	private GrindstoneInteractions() {
	}

	public static InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof GrindstoneBlockEntity grindstone) {
			if (!player.isSecondaryUseActive() && grindstone.canGrind(serverLevel, player)) {
				grindstone.grind(serverLevel, player);
			} else {
				Vec3 eye = player.getEyePosition();
				int slot = GrindstoneLayout.lookedAt(
					GrindstoneLayout.spots(state, pos, eye), eye, player.getViewVector(1.0F), player.blockInteractionRange() + 1.0, grindstone.items()
				);
				if (slot >= 0) {
					grindstone.take(serverLevel, slot, player);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** Like vanilla, where clicking a grindstone with anything opens it, you sneak to place a block against one. */
	public static InteractionResult useItemOn(final ItemStack stack, final Level level, final BlockPos pos, final Player player) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof GrindstoneBlockEntity grindstone) {
			grindstone.insert(serverLevel, stack, player);
		}
		return InteractionResult.SUCCESS;
	}
}
