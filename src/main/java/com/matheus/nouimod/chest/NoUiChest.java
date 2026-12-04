package com.matheus.nouimod.chest;

/**
 * Added to every vanilla chest (normal, trapped, copper) by {@code ChestBlockEntityMixin}:
 * whether its lid has been clicked open. While it's open, its items stand inside it.
 */
public interface NoUiChest {
	boolean nouimod$isLidOpen();

	/** Server only: saves and sends the new state to nearby players. */
	void nouimod$setLidOpen(boolean open);
}
