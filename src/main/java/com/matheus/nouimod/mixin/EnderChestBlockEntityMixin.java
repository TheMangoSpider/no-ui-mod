package com.matheus.nouimod.mixin;

import com.matheus.nouimod.chest.NoUiChest;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives every ender chest a clicked-open lid ({@link NoUiChest}), saved with it and sent to
 * nearby players. The items themselves aren't here: each player sees their own, which the
 * server sends them separately ({@code EnderChestSync}).
 */
@Mixin(EnderChestBlockEntity.class)
public abstract class EnderChestBlockEntityMixin extends BlockEntity implements NoUiChest {
	@Unique
	private static final Logger NOUIMOD$LOGGER = LogUtils.getLogger();
	@Unique
	private static final String NOUIMOD$LID_OPEN = "nouimod_lid_open";

	@Shadow
	@Final
	private ChestLidController chestLidController;

	@Unique
	private boolean nouimod$lidOpen;

	protected EnderChestBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
		super(type, pos, state);
	}

	@Override
	public boolean nouimod$isLidOpen() {
		return this.nouimod$lidOpen;
	}

	@Override
	public void nouimod$setLidOpen(final boolean open) {
		this.nouimod$lidOpen = open;
		this.setChanged();
		if (this.level instanceof ServerLevel serverLevel) {
			serverLevel.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
		}
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean(NOUIMOD$LID_OPEN, this.nouimod$lidOpen);
	}

	/** Also runs on the client when an update arrives, which is what swings the lid there. */
	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.nouimod$lidOpen = input.getBooleanOr(NOUIMOD$LID_OPEN, false);
		this.chestLidController.shouldBeOpen(this.nouimod$lidOpen);
	}

	/** Vanilla shuts the lid when the last player with the screen open leaves. Keep it open if it was clicked open. */
	@Inject(method = "triggerEvent", at = @At("RETURN"))
	private void nouimod$keepLidOpen(final int id, final int param, final CallbackInfoReturnable<Boolean> cir) {
		if (this.nouimod$lidOpen) {
			this.chestLidController.shouldBeOpen(true);
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: whether the lid is open. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), NOUIMOD$LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			output.putBoolean(NOUIMOD$LID_OPEN, this.nouimod$lidOpen);
			return output.buildResult();
		}
	}
}
