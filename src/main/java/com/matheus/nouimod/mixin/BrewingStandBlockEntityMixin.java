package com.matheus.nouimod.mixin;

import com.matheus.nouimod.brewing.NoUiBrewing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sends a brewing stand's items, fuel and brewing state to nearby players, so the client can
 * draw the fuel on the rod, the floating ingredient and the bottles' names. Vanilla only tells
 * the client through the screen, which never opens now.
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandBlockEntityMixin extends BaseContainerBlockEntity implements NoUiBrewing {
	@Shadow
	private NonNullList<ItemStack> items;
	@Shadow
	private int brewTime;
	@Shadow
	private int totalBrewTime;
	@Shadow
	private int fuel;
	@Shadow
	private int totalFuel;

	/** Server: what was last sent, so a brew ticking down doesn't send every tick. */
	@Unique
	private int nouimod$lastSent;
	/** Client: when the current brew finishes (game time), worked out when an update arrives. */
	@Unique
	private long nouimod$brewEndsAt;

	protected BrewingStandBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
		super(type, pos, state);
	}

	/** Client: how far the ingredient has dissolved (eased), and when it was last worked out. */
	@Unique
	private float nouimod$dissolve;
	@Unique
	private float nouimod$dissolveTime = Float.NaN;

	@Override
	public float nouimod$fuelLeft() {
		if (this.fuel > 0 && this.totalFuel > 0) {
			return Math.min(1.0F, (float) this.fuel / this.totalFuel);
		}
		// Vanilla only burns the next powder when a brew starts; until then the stored powder is the fuel.
		return this.items.get(4).isEmpty() ? 0.0F : 1.0F;
	}

	@Override
	public float nouimod$easeDissolve(final float target, final float time) {
		float elapsed = Float.isNaN(this.nouimod$dissolveTime) ? 1000.0F : Math.max(0.0F, time - this.nouimod$dissolveTime);
		this.nouimod$dissolveTime = time;
		// About 90% of the way there in 10 ticks.
		float step = 1.0F - (float) Math.pow(0.8, elapsed);
		this.nouimod$dissolve += (target - this.nouimod$dissolve) * step;
		return this.nouimod$dissolve;
	}

	@Override
	public float nouimod$brewProgress(final float partialTicks) {
		if (this.brewTime <= 0 || this.totalBrewTime <= 0 || this.level == null) {
			return -1.0F;
		}
		float left = this.nouimod$brewEndsAt - (this.level.getGameTime() + partialTicks);
		return Math.clamp(1.0F - left / this.totalBrewTime, 0.0F, 1.0F);
	}

	/** Changes from players and hoppers. */
	@Override
	public void setChanged() {
		super.setChanged();
		this.nouimod$sendIfChanged();
	}

	/**
	 * Brewing starting, fuel burning and potions finishing happen in vanilla's tick, which marks
	 * the stand changed without going through {@link #setChanged()}; check after it.
	 */
	@Inject(method = "serverTick", at = @At("TAIL"))
	private static void nouimod$afterTick(
		final ServerLevel level, final BlockPos pos, final BlockState state, final BrewingStandBlockEntity stand, final CallbackInfo ci
	) {
		((BrewingStandBlockEntityMixin) (Object) stand).nouimod$sendIfChanged();
	}

	/**
	 * Sends the stand out when something the client draws changed (not every tick while
	 * brewing: the countdown the client works out itself).
	 */
	@Unique
	private void nouimod$sendIfChanged() {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return;
		}
		int signature = ItemStack.hashStackList(this.items);
		for (ItemStack stack : this.items) {
			signature = 31 * signature + stack.getCount();
		}
		signature = 31 * (31 * (31 * signature + this.fuel) + this.totalFuel) + (this.brewTime > 0 ? this.totalBrewTime : -1);
		if (signature != this.nouimod$lastSent) {
			this.nouimod$lastSent = signature;
			serverLevel.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** Its saved data: the items, brew time and fuel. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		return this.saveCustomOnly(registries);
	}

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void nouimod$load(final ValueInput input, final CallbackInfo ci) {
		if (this.level != null && this.level.isClientSide()) {
			this.nouimod$brewEndsAt = this.level.getGameTime() + this.brewTime;
		}
	}
}
