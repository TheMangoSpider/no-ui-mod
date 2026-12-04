package com.matheus.nouimod.client.mixin;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets us read the game's armor/equipment model list, which is a private field.
 * We need it to draw armor results with their real 3D worn model.
 */
@Mixin(EntityRenderDispatcher.class)
public interface EntityRenderDispatcherAccessor {
	@Accessor("equipmentAssets")
	EquipmentAssetManager nouimod$getEquipmentAssets();
}
