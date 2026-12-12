package com.matheus.nouimod.config;

/**
 * Everything the mod changes that can be switched off on its own (see {@link NoUiConfig}).
 * Switched off, a block works exactly like vanilla again: clicking it opens its screen.
 */
public enum Machine {
	// Storage
	CHEST("chest", Group.STORAGE),
	ENDER_CHEST("ender_chest", Group.STORAGE),
	SHULKER_BOX("shulker_box", Group.STORAGE),
	BARREL("barrel", Group.STORAGE),
	HOPPER("hopper", Group.STORAGE),
	DISPENSER("dispenser", Group.STORAGE),
	CHEST_BOAT("chest_boat", Group.STORAGE),
	CHEST_MINECART("chest_minecart", Group.STORAGE),
	// Workstations
	CRAFTING_STATION("crafting_station", Group.WORKSTATIONS),
	SMITHING_STATION("smithing_station", Group.WORKSTATIONS),
	SMELTERS("smelters", Group.WORKSTATIONS),
	CRAFTER("crafter", Group.WORKSTATIONS),
	ANVIL("anvil", Group.WORKSTATIONS),
	GRINDSTONE("grindstone", Group.WORKSTATIONS),
	STONECUTTER("stonecutter", Group.WORKSTATIONS),
	ENCHANTING_TABLE("enchanting_table", Group.WORKSTATIONS),
	CARTOGRAPHY_TABLE("cartography_table", Group.WORKSTATIONS),
	BEACON("beacon", Group.WORKSTATIONS),
	BREWING_STAND("brewing_stand", Group.WORKSTATIONS),
	LOOM("loom", Group.WORKSTATIONS),
	FLETCHING_TABLE("fletching_table", Group.WORKSTATIONS),
	// Shortcuts for taking items out of storage
	SNEAK_TAKE_ALL("sneak_take_all", Group.SHORTCUTS),
	SLIDE_TO_TAKE("slide_to_take", Group.SHORTCUTS);

	public enum Group {
		STORAGE, WORKSTATIONS, SHORTCUTS
	}

	/** Its name in the config file, and in the translation keys {@code config.nouimod.<key>}. */
	public final String key;
	public final Group group;

	Machine(final String key, final Group group) {
		this.key = key;
		this.group = group;
	}
}
