package com.matheus.nouimod.mixin;

import com.matheus.nouimod.chest.NoUiChest;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives every chest a clicked-open lid ({@link NoUiChest}), saved with the chest, and sends
 * its items and lid state to nearby players whenever they change, so the client can draw the
 * items standing inside the open chest.
 */
@Mixin(ChestBlockEntity.class)
public abstract class ChestBlockEntityMixin extends RandomizableContainerBlockEntity implements NoUiChest {
	@Unique
	private static final Logger NOUIMOD$LOGGER = LogUtils.getLogger();
	@Unique
	private static final String NOUIMOD$LID_OPEN = "nouimod_lid_open";

	@Shadow
	private NonNullList<ItemStack> items;
	@Shadow
	@Final
	private ChestLidController chestLidController;

	@Unique
	private boolean nouimod$lidOpen;

	protected ChestBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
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
	}

	// ---- Saving ----------------------------------------------------------------------------------

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void nouimod$saveLid(final ValueOutput output, final CallbackInfo ci) {
		output.putBoolean(NOUIMOD$LID_OPEN, this.nouimod$lidOpen);
	}

	/** Also runs on the client when an update arrives, which is what swings the lid there. */
	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void nouimod$loadLid(final ValueInput input, final CallbackInfo ci) {
		this.nouimod$lidOpen = input.getBooleanOr(NOUIMOD$LID_OPEN, false);
		this.chestLidController.shouldBeOpen(this.nouimod$lidOpen);
	}

	/**
	 * Vanilla shuts the lid when the last player with the screen open leaves (or a copper golem
	 * finishes with it). Keep it open if it was clicked open.
	 */
	@Inject(method = "triggerEvent", at = @At("RETURN"))
	private void nouimod$keepLidOpen(final int id, final int param, final CallbackInfoReturnable<Boolean> cir) {
		if (this.nouimod$lidOpen) {
			this.chestLidController.shouldBeOpen(true);
		}
	}

	/** Trapped chests give a redstone signal while open: count a clicked-open lid as one viewer. */
	@Inject(method = "getOpenCount", at = @At("RETURN"), cancellable = true)
	private static void nouimod$countOpenLid(final BlockGetter level, final BlockPos pos, final CallbackInfoReturnable<Integer> cir) {
		if (cir.getReturnValueI() == 0 && level.getBlockEntity(pos) instanceof NoUiChest lid && lid.nouimod$isLidOpen()) {
			cir.setReturnValue(1);
		}
	}

	// ---- Syncing to the client ------------------------------------------------------------------

	/** Every change to the items (players, hoppers, our clicks) comes through here: send it out. */
	@Override
	public void setChanged() {
		super.setChanged();
		if (this.level instanceof ServerLevel serverLevel) {
			serverLevel.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: the items and whether the lid is open. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), NOUIMOD$LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.items, true);
			output.putBoolean(NOUIMOD$LID_OPEN, this.nouimod$lidOpen);
			return output.buildResult();
		}
	}
}
