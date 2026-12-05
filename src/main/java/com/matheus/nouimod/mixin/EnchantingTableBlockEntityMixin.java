package com.matheus.nouimod.mixin;

import com.matheus.nouimod.enchanting.EnchantingData;
import com.matheus.nouimod.enchanting.EnchantingTableAccess;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla enchanting tables hold an item on the book and lapis inside (see {@link EnchantingData}),
 * saved with the world and sent to nearby players.
 */
@Mixin(EnchantingTableBlockEntity.class)
public abstract class EnchantingTableBlockEntityMixin extends BlockEntity implements EnchantingTableAccess {
	@Unique
	private static final Logger NOUIMOD$LOGGER = LogUtils.getLogger();

	@Unique
	private final EnchantingData nouimod$data = new EnchantingData();

	protected EnchantingTableBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
		super(type, pos, state);
	}

	@Override
	public EnchantingData nouimod$data() {
		return this.nouimod$data;
	}

	@Override
	public void nouimod$changed() {
		this.setChanged();
		if (this.level != null) {
			this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
		}
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void nouimod$save(final ValueOutput output, final CallbackInfo ci) {
		this.nouimod$data.save(output);
	}

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void nouimod$load(final ValueInput input, final CallbackInfo ci) {
		this.nouimod$data.load(input);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), NOUIMOD$LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			this.nouimod$data.writeSync(output);
			return output.buildResult();
		}
	}

	/** If the table is broken, the item on the book and the lapis pop out. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.nouimod$data.item);
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.nouimod$data.lapis);
		}
	}
}
