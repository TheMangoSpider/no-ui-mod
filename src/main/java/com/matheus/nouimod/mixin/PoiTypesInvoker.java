package com.matheus.nouimod.mixin;

import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets us call vanilla's private "these blocks count as this kind of point of interest" registration. */
@Mixin(PoiTypes.class)
public interface PoiTypesInvoker {
	@Invoker("registerBlockStates")
	static void nouimod$registerBlockStates(final Holder<PoiType> type, final Set<BlockState> states) {
		throw new AssertionError();
	}
}
