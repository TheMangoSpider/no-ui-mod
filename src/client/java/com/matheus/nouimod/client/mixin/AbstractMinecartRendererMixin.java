package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.vehicle.VehicleChestDrawing;
import com.matheus.nouimod.client.vehicle.VehicleChestState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.AbstractMinecartRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chest minecarts: while the lid is open, draws a real, opening chest (with its items) instead
 * of the cart's fixed chest block. The pose where a cart draws its block is exactly a block
 * space, so the chest goes there as is (see {@link VehicleChestDrawing}).
 */
@Mixin(AbstractMinecartRenderer.class)
public abstract class AbstractMinecartRendererMixin {
	@Unique
	private VehicleChestDrawing.Resources nouimod$chestResources;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void nouimod$init(final EntityRendererProvider.Context context, final ModelLayerLocation layer, final CallbackInfo ci) {
		this.nouimod$chestResources = VehicleChestDrawing.Resources.create(context);
	}

	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;F)V",
		at = @At("TAIL")
	)
	private void nouimod$extractChest(final AbstractMinecart cart, final MinecartRenderState state, final float partialTicks, final CallbackInfo ci) {
		((VehicleChestState) state).nouimod$vehicleChest().extract(cart, partialTicks);
	}

	@Inject(method = "submitMinecartContents", at = @At("HEAD"), cancellable = true)
	private void nouimod$submitChest(
		final MinecartRenderState state, final BlockModelRenderState block, final PoseStack poseStack, final SubmitNodeCollector collector,
		final int lightCoords, final CallbackInfo ci
	) {
		VehicleChestDrawing chest = ((VehicleChestState) state).nouimod$vehicleChest();
		if (chest.show) {
			chest.submit(poseStack, collector, lightCoords, this.nouimod$chestResources);
			ci.cancel();
		}
	}
}
