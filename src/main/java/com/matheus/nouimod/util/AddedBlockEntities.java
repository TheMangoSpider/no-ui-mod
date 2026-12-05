package com.matheus.nouimod.util;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Helpers for the block entities we add to vanilla blocks that don't normally have one
 * (anvils, grindstones, stonecutters, cartography tables).
 */
public final class AddedBlockEntities {
	private AddedBlockEntities() {
	}

	/**
	 * Call after loading new data. A block placed before the mod (or before anything was put on
	 * it) only gets its block entity on the client once data for it arrives, which is after the
	 * game already worked out which block entities to draw around there, so ours would stay
	 * invisible. Redrawing the spot makes the game pick it up.
	 */
	public static void redrawOnClient(final BlockEntity blockEntity) {
		Level level = blockEntity.getLevel();
		if (level != null && level.isClientSide()) {
			level.sendBlockUpdated(blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity.getBlockState(), 0);
		}
	}
}
