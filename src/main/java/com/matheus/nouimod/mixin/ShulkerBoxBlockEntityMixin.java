package com.matheus.nouimod.mixin;

import com.matheus.nouimod.chest.NoUiShulker;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives every shulker box a clicked-open lid ({@link NoUiShulker}) and the way its items face,
 * both saved with it, and sends its items and lid state to nearby players whenever they change.
 *
 * <p>The lid itself is vanilla's: we just tell it there's one viewer while it's clicked open.
 * That also keeps vanilla's growing hitbox and pushing of entities out of the way as it opens.
 */
@Mixin(ShulkerBoxBlockEntity.class)
public abstract class ShulkerBoxBlockEntityMixin extends RandomizableContainerBlockEntity implements NoUiShulker {
	@Unique
	private static final Logger NOUIMOD$LOGGER = LogUtils.getLogger();
	@Unique
	private static final String NOUIMOD$LID_OPEN = "nouimod_lid_open";
	@Unique
	private static final String NOUIMOD$FRONT = "nouimod_front";

	@Shadow
	private NonNullList<ItemStack> itemStacks;
	@Shadow
	private int openCount;
	@Shadow
	private ShulkerBoxBlockEntity.AnimationStatus animationStatus;

	@Unique
	private boolean nouimod$lidOpen;
	@Unique
	private Direction nouimod$front = Direction.SOUTH;

	protected ShulkerBoxBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
		super(type, pos, state);
	}

	@Override
	public boolean nouimod$isLidOpen() {
		return this.nouimod$lidOpen;
	}

	@Override
	public void nouimod$setLidOpen(final boolean open) {
		this.nouimod$lidOpen = open;
		this.nouimod$applyLid();
		this.setChanged(); // saves, and sends it to clients (see setChanged below)
	}

	@Override
	public Direction nouimod$getFront() {
		return this.nouimod$front;
	}

	@Override
	public void nouimod$setFront(final Direction front) {
		this.nouimod$front = front;
	}

	/** Starts vanilla's lid opening or closing to match, if it isn't already. */
	@Unique
	private void nouimod$applyLid() {
		if (this.nouimod$lidOpen && this.openCount == 0) {
			this.openCount = 1;
			this.animationStatus = ShulkerBoxBlockEntity.AnimationStatus.OPENING;
		} else if (!this.nouimod$lidOpen && this.openCount > 0) {
			this.openCount = 0;
			this.animationStatus = ShulkerBoxBlockEntity.AnimationStatus.CLOSING;
		}
	}

	// ---- Saving ----------------------------------------------------------------------------------

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void nouimod$saveLid(final ValueOutput output, final CallbackInfo ci) {
		output.putBoolean(NOUIMOD$LID_OPEN, this.nouimod$lidOpen);
		output.putInt(NOUIMOD$FRONT, this.nouimod$front.get3DDataValue());
	}

	/** Also runs on the client when an update arrives, which is what lifts the lid there. */
	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void nouimod$loadLid(final ValueInput input, final CallbackInfo ci) {
		this.nouimod$lidOpen = input.getBooleanOr(NOUIMOD$LID_OPEN, false);
		this.nouimod$front = Direction.from3DDataValue(input.getIntOr(NOUIMOD$FRONT, Direction.SOUTH.get3DDataValue()));
		this.nouimod$applyLid();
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

	/** What the client receives: the items, whether the lid is open, and which way the items face. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), NOUIMOD$LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.itemStacks, true);
			output.putBoolean(NOUIMOD$LID_OPEN, this.nouimod$lidOpen);
			output.putInt(NOUIMOD$FRONT, this.nouimod$front.get3DDataValue());
			return output.buildResult();
		}
	}
}
