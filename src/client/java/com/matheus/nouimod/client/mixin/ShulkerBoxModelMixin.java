package com.matheus.nouimod.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A placed shulker box's lid rises a full block when open instead of half, so there's room to
 * see the items standing inside. (Only the placed box's model: shulker mobs use another one.)
 */
@Mixin(targets = "net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer$ShulkerBoxModel")
public abstract class ShulkerBoxModelMixin {
	/** Vanilla lifts the lid by {@code progress * 0.5} blocks. */
	@ModifyConstant(method = "setupAnim(Ljava/lang/Float;)V", constant = @Constant(floatValue = 0.5F))
	private float nouimod$liftLidFurther(final float vanillaHeight) {
		return 1.0F;
	}
}
