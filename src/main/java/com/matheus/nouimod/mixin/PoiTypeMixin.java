package com.matheus.nouimod.mixin;

import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A point of interest type's own list of blocks is fixed when vanilla creates it, so blocks we
 * add later (see {@code JobSites}) aren't in it. Also accept any block the game's lookup says
 * belongs to this type.
 */
@Mixin(PoiType.class)
public abstract class PoiTypeMixin {
	@Inject(method = "is", at = @At("HEAD"), cancellable = true)
	private void nouimod$alsoAddedBlocks(final BlockState state, final CallbackInfoReturnable<Boolean> cir) {
		if (PoiTypes.forState(state).map(type -> type.value() == (Object) this).orElse(false)) {
			cir.setReturnValue(true);
		}
	}
}
