package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.vehicle.VehicleChestDrawing;
import com.matheus.nouimod.client.vehicle.VehicleChestState;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A minecart's per-frame snapshot carries its open chest, if it has one. */
@Mixin(MinecartRenderState.class)
public abstract class MinecartRenderStateMixin implements VehicleChestState {
	@Unique
	private final VehicleChestDrawing nouimod$vehicleChest = new VehicleChestDrawing();

	@Override
	public VehicleChestDrawing nouimod$vehicleChest() {
		return this.nouimod$vehicleChest;
	}
}
