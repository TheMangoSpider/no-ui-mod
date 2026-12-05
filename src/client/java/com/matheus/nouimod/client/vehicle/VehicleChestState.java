package com.matheus.nouimod.client.vehicle;

/** Added to boats' and minecarts' render states by mixins: the open chest to draw, if any. */
public interface VehicleChestState {
	VehicleChestDrawing nouimod$vehicleChest();
}
