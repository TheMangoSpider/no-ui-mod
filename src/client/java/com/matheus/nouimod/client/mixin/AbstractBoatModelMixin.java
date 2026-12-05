package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.vehicle.VehicleChestState;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.boat.AbstractBoatModel;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides a chest boat's own chest (whose lid can't open) while we draw a real, opening chest in
 * its place. The same model is used for every boat of a kind, so this is decided per boat, each
 * time it's set up for drawing.
 */
@Mixin(AbstractBoatModel.class)
public abstract class AbstractBoatModelMixin {
	@Unique
	private static final String[] NOUIMOD$CHEST_PARTS = {"chest_bottom", "chest_lid", "chest_lock"};

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/BoatRenderState;)V", at = @At("TAIL"))
	private void nouimod$hideChest(final BoatRenderState state, final CallbackInfo ci) {
		ModelPart root = ((Model<?>) (Object) this).root();
		boolean hide = ((VehicleChestState) state).nouimod$vehicleChest().show;
		for (String part : NOUIMOD$CHEST_PARTS) {
			if (root.hasChild(part)) {
				root.getChild(part).visible = !hide;
			}
		}
	}
}
