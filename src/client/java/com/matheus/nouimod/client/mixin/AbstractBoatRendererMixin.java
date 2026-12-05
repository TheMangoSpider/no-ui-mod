package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.vehicle.VehicleChestState;
import net.minecraft.client.renderer.entity.AbstractBoatRenderer;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Snapshots a chest boat's open chest, for drawing (see {@code BoatRendererMixin}). */
@Mixin(AbstractBoatRenderer.class)
public abstract class AbstractBoatRendererMixin {
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;Lnet/minecraft/client/renderer/entity/state/BoatRenderState;F)V",
		at = @At("TAIL")
	)
	private void nouimod$extractChest(final AbstractBoat boat, final BoatRenderState state, final float partialTicks, final CallbackInfo ci) {
		((VehicleChestState) state).nouimod$vehicleChest().extract(boat, partialTicks);
	}
}
