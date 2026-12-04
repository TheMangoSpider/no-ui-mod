package com.matheus.nouimod.chest;

import net.minecraft.core.Direction;

/**
 * Added to every shulker box by {@code ShulkerBoxBlockEntityMixin}. A shulker box has no front,
 * so the items inside face whoever opened it, fixed at the moment it opened.
 */
public interface NoUiShulker extends NoUiChest {
	/** Which way the items face. */
	Direction nouimod$getFront();

	/** Server only; set just before opening. */
	void nouimod$setFront(Direction front);
}
