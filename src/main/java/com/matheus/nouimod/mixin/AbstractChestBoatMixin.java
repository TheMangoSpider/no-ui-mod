package com.matheus.nouimod.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.chest.NoUiVehicleChest;
import com.matheus.nouimod.chest.VehicleChests;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.entity.vehicle.boat.ChestRaft;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chest boats: the back half (the chest) is used like a chest, without a screen; the front half
 * is for getting in. See {@link VehicleChests}. Bamboo chest rafts too.
 */
@Mixin(AbstractChestBoat.class)
public abstract class AbstractChestBoatMixin extends AbstractBoat implements NoUiVehicleChest {
	/** Bit 4: lid open. Low 2 bits: which way the open chest faces. */
	@Unique
	private static final EntityDataAccessor<Byte> NOUIMOD$LID = SynchedEntityData.defineId(AbstractChestBoat.class, EntityDataSerializers.BYTE);
	@Unique
	private static final String NOUIMOD$LID_KEY = "nouimod_lid";

	/** Client: the swinging lid. */
	@Unique
	private final ChestLidController nouimod$lid = new ChestLidController();

	protected AbstractChestBoatMixin(final EntityType<? extends AbstractBoat> type, final Level level, final Supplier<Item> dropItem) {
		super(type, level, dropItem);
	}

	@Override
	protected void defineSynchedData(final SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(NOUIMOD$LID, (byte) 0);
	}

	@Override
	public boolean nouimod$isLidOpen() {
		return (this.entityData.get(NOUIMOD$LID) & 4) != 0;
	}

	@Override
	public Direction nouimod$chestFacing() {
		return Direction.from2DDataValue(this.entityData.get(NOUIMOD$LID) & 3);
	}

	@Override
	public void nouimod$setLid(final boolean open, final Direction facing) {
		this.entityData.set(NOUIMOD$LID, (byte) ((open ? 4 : 0) | facing.get2DDataValue()));
	}

	@Override
	public float nouimod$lidOpenness(final float partialTicks) {
		return this.nouimod$lid.getOpenness(partialTicks);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.nouimod$isOurs()) {
			return;
		}
		if (this.level().isClientSide()) {
			this.nouimod$lid.shouldBeOpen(this.nouimod$isLidOpen());
			this.nouimod$lid.tickLid();
		} else {
			VehicleChests.serverTick(this, this);
		}
	}

	@Inject(method = "interact", at = @At("HEAD"), cancellable = true)
	private void nouimod$interact(final Player player, final InteractionHand hand, final Vec3 location, final CallbackInfoReturnable<InteractionResult> cir) {
		if (!this.nouimod$isOurs()) {
			return;
		}
		if (SwitchedOff.off(Machine.CHEST_BOAT)) {
			if (this.nouimod$isLidOpen() && !this.level().isClientSide()) {
				this.nouimod$setLid(false, this.nouimod$chestFacing()); // vanilla's screen from now on
			}
			return;
		}
		if (VehicleChests.isBoatBackHalf(this, location)) {
			cir.setReturnValue(VehicleChests.use(this, this, player, hand));
		} else if (player.isSecondaryUseActive()) {
			// Vanilla opens the chest screen on a sneak-click; the chest is used from the back now.
			cir.setReturnValue(InteractionResult.PASS);
		}
		// Otherwise vanilla: get in.
	}

	@Unique
	private boolean nouimod$isOurs() {
		return (Object) this instanceof ChestBoat || (Object) this instanceof ChestRaft;
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void nouimod$saveLid(final ValueOutput output, final CallbackInfo ci) {
		output.putByte(NOUIMOD$LID_KEY, this.entityData.get(NOUIMOD$LID));
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void nouimod$loadLid(final ValueInput input, final CallbackInfo ci) {
		this.entityData.set(NOUIMOD$LID, input.getByteOr(NOUIMOD$LID_KEY, (byte) 0));
	}
}
