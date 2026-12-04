package com.matheus.nouimod.mixin;

import com.matheus.nouimod.crafter.NoUiCrafter;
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
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sends a crafter's items, locked cells and what it would make (worked out here on the server)
 * to nearby players whenever anything changes, for drawing its grid and hologram.
 */
@Mixin(CrafterBlockEntity.class)
public abstract class CrafterBlockEntityMixin extends RandomizableContainerBlockEntity implements NoUiCrafter {
	@Unique
	private static final Logger NOUIMOD$LOGGER = LogUtils.getLogger();
	@Unique
	private static final String NOUIMOD$PREVIEW = "nouimod_preview";

	@Shadow
	private NonNullList<ItemStack> items;

	@Unique
	private ItemStack nouimod$preview = ItemStack.EMPTY;

	protected CrafterBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
		super(type, pos, state);
	}

	@Override
	public ItemStack nouimod$getPreview() {
		return this.nouimod$preview;
	}

	/** Every change (players, hoppers, crafting, locking a cell) comes through here: work out the result and send it all out. */
	@Override
	public void setChanged() {
		super.setChanged();
		if (this.level instanceof ServerLevel serverLevel) {
			serverLevel.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
		}
	}

	/** What the grid would make right now (server only: the client doesn't have the recipes). */
	@Unique
	private ItemStack nouimod$workOutPreview(final ServerLevel level) {
		CraftingInput input = ((CrafterBlockEntity) (Object) this).asCraftInput();
		return CrafterBlock.getPotentialResults(level, input).map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	/** On the client, picks up the result sent with an update. */
	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void nouimod$loadPreview(final ValueInput input, final CallbackInfo ci) {
		this.nouimod$preview = input.read(NOUIMOD$PREVIEW, ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: the items, which cells are locked (vanilla's own format), and the result. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		CrafterBlockEntity self = (CrafterBlockEntity) (Object) this;
		// Worked out fresh each time it's sent, so it's right after a reload too (it isn't saved).
		if (this.level instanceof ServerLevel serverLevel) {
			this.nouimod$preview = this.nouimod$workOutPreview(serverLevel);
		}
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), NOUIMOD$LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.items, true);
			int locked = 0;
			for (int cell = 0; cell < 9; cell++) {
				locked += self.isSlotDisabled(cell) ? 1 : 0;
			}
			int[] lockedCells = new int[locked];
			for (int cell = 0, i = 0; cell < 9; cell++) {
				if (self.isSlotDisabled(cell)) {
					lockedCells[i++] = cell;
				}
			}
			output.putIntArray("disabled_slots", lockedCells);
			output.store(NOUIMOD$PREVIEW, ItemStack.OPTIONAL_CODEC, this.nouimod$preview);
			return output.buildResult();
		}
	}
}
