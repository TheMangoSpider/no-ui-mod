package com.matheus.nouimod.chest;

import net.minecraft.core.Direction;

/**
 * Added to chest boats and chest minecarts by their mixins: whether the chest's lid has been
 * clicked open, and which way the open chest faces (toward whoever opened it). Synced to
 * clients with the entity's own data. See {@link VehicleChests}.
 */
public interface NoUiVehicleChest {
	boolean nouimod$isLidOpen();

	/**
	 * Which way the chest faces. For a boat, in the boat's own terms (see
	 * {@link VehicleChests#boatChestFacing}), so it turns with the boat; for a minecart, in the
	 * world, since carts flip around on the rails.
	 */
	Direction nouimod$chestFacing();

	/** Server only: opens or closes the lid, sent to nearby players. */
	void nouimod$setLid(boolean open, Direction facing);

	/** Client only: how far open the lid is, 0 to 1, swinging like a chest's. */
	float nouimod$lidOpenness(float partialTicks);
}
