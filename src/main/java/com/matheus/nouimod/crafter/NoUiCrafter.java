package com.matheus.nouimod.crafter;

import net.minecraft.world.item.ItemStack;

/**
 * Added to every crafter by {@code CrafterBlockEntityMixin}: what its grid would make, worked
 * out on the server (the client doesn't have the recipes) and sent along with its items, for
 * the hologram.
 */
public interface NoUiCrafter {
	ItemStack nouimod$getPreview();
}
