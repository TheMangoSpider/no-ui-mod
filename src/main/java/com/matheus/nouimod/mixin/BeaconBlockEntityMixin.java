package com.matheus.nouimod.mixin;

import com.matheus.nouimod.beacon.BeaconInteractions;
import com.matheus.nouimod.beacon.NoUiBeacon;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.Containers;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla beacons hold a payment lying on them and the powers picked for it ({@link NoUiBeacon}).
 * Vanilla's update for clients is the beacon's saved data, so saving it here also sends it.
 */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconBlockEntityMixin extends BlockEntity implements NoUiBeacon {
	@Shadow
	private int levels;
	@Shadow
	private @Nullable Holder<MobEffect> primaryPower;
	@Shadow
	private @Nullable Holder<MobEffect> secondaryPower;

	@Unique
	private ItemStack nouimod$payment = ItemStack.EMPTY;
	@Unique
	private @Nullable UUID nouimod$owner;
	@Unique
	private @Nullable Holder<MobEffect> nouimod$pendingPrimary;
	@Unique
	private @Nullable Holder<MobEffect> nouimod$pendingSecondary;

	protected BeaconBlockEntityMixin(final BlockEntityType<?> type, final BlockPos pos, final BlockState state) {
		super(type, pos, state);
	}

	@Override
	public ItemStack nouimod$payment() {
		return this.nouimod$payment;
	}

	@Override
	public void nouimod$setPayment(final ItemStack payment, final @Nullable UUID owner) {
		this.nouimod$payment = payment;
		this.nouimod$owner = owner;
	}

	@Override
	public @Nullable UUID nouimod$owner() {
		return this.nouimod$owner;
	}

	@Override
	public @Nullable Holder<MobEffect> nouimod$pendingPrimary() {
		return this.nouimod$pendingPrimary;
	}

	@Override
	public @Nullable Holder<MobEffect> nouimod$pendingSecondary() {
		return this.nouimod$pendingSecondary;
	}

	@Override
	public void nouimod$setPending(final @Nullable Holder<MobEffect> primary, final @Nullable Holder<MobEffect> secondary) {
		this.nouimod$pendingPrimary = primary;
		this.nouimod$pendingSecondary = secondary;
	}

	@Override
	public int nouimod$levels() {
		return this.levels;
	}

	@Override
	public @Nullable Holder<MobEffect> nouimod$primary() {
		return this.primaryPower;
	}

	@Override
	public @Nullable Holder<MobEffect> nouimod$secondary() {
		return this.secondaryPower;
	}

	@Override
	public void nouimod$setPowers(final @Nullable Holder<MobEffect> primary, final @Nullable Holder<MobEffect> secondary) {
		this.primaryPower = primary;
		this.secondaryPower = secondary;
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
		output.store("NoUiPayment", ItemStack.OPTIONAL_CODEC, this.nouimod$payment);
		output.storeNullable("NoUiOwner", UUIDUtil.CODEC, this.nouimod$owner);
		output.storeNullable("NoUiPrimary", MobEffect.CODEC, this.nouimod$pendingPrimary);
		output.storeNullable("NoUiSecondary", MobEffect.CODEC, this.nouimod$pendingSecondary);
		// Clients work this out themselves only every few seconds; send it so the readout is right at once.
		output.putInt("NoUiLevels", this.levels);
	}

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void nouimod$load(final ValueInput input, final CallbackInfo ci) {
		this.nouimod$payment = input.read("NoUiPayment", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.nouimod$owner = input.read("NoUiOwner", UUIDUtil.CODEC).orElse(null);
		this.nouimod$pendingPrimary = input.read("NoUiPrimary", MobEffect.CODEC).orElse(null);
		this.nouimod$pendingSecondary = input.read("NoUiSecondary", MobEffect.CODEC).orElse(null);
		if (this.level != null && this.level.isClientSide()) {
			this.levels = input.getIntOr("NoUiLevels", this.levels);
		}
	}

	/** Gives the payment back to a player who walked away. */
	@Inject(method = "tick", at = @At("TAIL"))
	private static void nouimod$tick(final Level level, final BlockPos pos, final BlockState state, final BeaconBlockEntity beacon, final CallbackInfo ci) {
		BeaconInteractions.serverTick(level, pos, beacon);
	}

	/** If the beacon is broken, the payment pops off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.nouimod$payment);
		}
	}
}
