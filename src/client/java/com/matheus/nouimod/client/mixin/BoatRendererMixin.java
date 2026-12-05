package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.vehicle.VehicleChestDrawing;
import com.matheus.nouimod.client.vehicle.VehicleChestState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws a chest boat's open chest where its own chest sits (see {@link VehicleChestDrawing}).
 *
 * <p>Here the pose is in the boat model's space: blocks, x toward the bow, y down, z to the
 * boat's left. The boat's chest is a 12 pixel cube: x from -14 to -2 pixels, z from -6 to 6,
 * standing on y = 3. A placed chest is 14 pixels across its block, so the chest's "block" here
 * is scaled to 12/14, with its x to the boat's right and its z toward the stern (matching
 * {@code VehicleChests.boatChestFacing} on the server).
 */
@Mixin(BoatRenderer.class)
public abstract class BoatRendererMixin {
	@Unique
	private static final float NOUIMOD$SCALE = 12.0F / 14.0F;

	@Unique
	private VehicleChestDrawing.Resources nouimod$chestResources;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void nouimod$init(final EntityRendererProvider.Context context, final ModelLayerLocation layer, final CallbackInfo ci) {
		this.nouimod$chestResources = VehicleChestDrawing.Resources.create(context);
	}

	@Inject(method = "submitTypeAdditions", at = @At("TAIL"))
	private void nouimod$submitChest(
		final BoatRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector, final int lightCoords, final CallbackInfo ci
	) {
		VehicleChestDrawing chest = ((VehicleChestState) state).nouimod$vehicleChest();
		if (!chest.show) {
			return;
		}
		float s = NOUIMOD$SCALE;
		poseStack.pushPose();
		poseStack.translate(-0.5F, 3.0F / 16.0F, 0.0F); // the middle of the chest's floor
		// Block x -> the boat's right (model -z), block y -> up (model -y), block z -> the stern (model -x).
		poseStack.mulPose(new Matrix4f().set(new Matrix3f(new Vector3f(0.0F, 0.0F, -s), new Vector3f(0.0F, -s, 0.0F), new Vector3f(-s, 0.0F, 0.0F))));
		poseStack.translate(-0.5F, 0.0F, -0.5F);
		chest.submit(poseStack, collector, lightCoords, this.nouimod$chestResources);
		poseStack.popPose();
	}
}
