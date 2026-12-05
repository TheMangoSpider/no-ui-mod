package com.matheus.nouimod.mixin;

import com.matheus.nouimod.fletching.FletchingTableBlock;
import java.util.function.Function;
import net.minecraft.references.BlockItemId;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Vanilla's fletching table is a plain block with no class of its own, so there's nothing to
 * add arrows to. This makes vanilla create it as a {@link FletchingTableBlock} instead: same
 * id, same properties, same item, drops and villager job site, plus a block entity.
 */
@Mixin(Blocks.class)
public abstract class BlocksMixin {
	@Shadow
	private static Block register(final BlockItemId id, final Function<BlockBehaviour.Properties, Block> factory, final BlockBehaviour.Properties properties) {
		throw new AssertionError();
	}

	/** The only plain-block registration between the cartography table and the fletching table: the fletching table's. */
	@Redirect(
		method = "<clinit>",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Blocks;register(Lnet/minecraft/references/BlockItemId;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)Lnet/minecraft/world/level/block/Block;"
		),
		slice = @Slice(
			from = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/Blocks;CARTOGRAPHY_TABLE:Lnet/minecraft/world/level/block/Block;", opcode = org.objectweb.asm.Opcodes.PUTSTATIC),
			to = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/Blocks;FLETCHING_TABLE:Lnet/minecraft/world/level/block/Block;", opcode = org.objectweb.asm.Opcodes.PUTSTATIC)
		)
	)
	private static Block nouimod$fletchingTable(final BlockItemId id, final BlockBehaviour.Properties properties) {
		return register(id, FletchingTableBlock::new, properties);
	}
}
