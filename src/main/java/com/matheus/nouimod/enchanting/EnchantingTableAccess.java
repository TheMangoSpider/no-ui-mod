package com.matheus.nouimod.enchanting;

/** Implemented on vanilla enchanting table block entities by {@code EnchantingTableBlockEntityMixin}. */
public interface EnchantingTableAccess {
	EnchantingData nouimod$data();

	/** Saves and sends the data to nearby players. Server only. */
	void nouimod$changed();
}
