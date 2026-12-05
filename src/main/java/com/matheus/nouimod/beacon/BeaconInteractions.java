package com.matheus.nouimod.beacon;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What clicking a beacon does, instead of opening its screen. Called from {@code BeaconBlockMixin}.
 * <ul>
 *   <li>Holding a payment (iron, gold, emerald, diamond or netherite): lay it on the side of
 *       the beacon facing you. A readout of the powers appears above (the client draws it).</li>
 *   <li>Clicking a power in the readout (client side): picks it, or unpicks it. It arrives here
 *       as a {@link Select}.</li>
 *   <li>Empty hand on the payment: take it back. Anywhere else on the beacon: pay, and the
 *       picked powers start, like the vanilla screen's confirm button.</li>
 *   <li>Walk away and the payment comes back to you by itself.</li>
 * </ul>
 */
public final class BeaconInteractions {
	/** Pyramid layers needed for a secondary power. */
	public static final int SECONDARY_LEVELS = 4;
	/** The payment's size on the side of the beacon, in blocks. */
	public static final float PAYMENT_SIZE = 0.5F;
	/** How far (from the beacon's middle) the owner can go before the payment comes back to them. */
	private static final double RETURN_DISTANCE = 5.5;
	private static final int CHECK_INTERVAL = 10;

	private BeaconInteractions() {
	}

	/** A click on a power in the readout: {@code secondary} says which column. */
	public record Select(BlockPos pos, boolean secondary, Holder<MobEffect> effect) implements CustomPacketPayload {
		public static final Type<Select> TYPE = new Type<>(NoUiMod.id("beacon_select"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Select> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Select::pos,
			ByteBufCodecs.BOOL, Select::secondary,
			MobEffect.STREAM_CODEC, Select::effect,
			Select::new
		);

		@Override
		public Type<Select> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Select.TYPE, Select.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Select.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (SwitchedOff.off(Machine.BEACON) || player.isSpectator() || !player.isWithinBlockInteractionRange(payload.pos(), 4.0)) {
				return; // the readout floats above, a little further than the block
			}
			if (player.level().getBlockEntity(payload.pos()) instanceof NoUiBeacon beacon) {
				select(player.level(), payload.pos(), beacon, player, payload.secondary(), payload.effect());
			}
		});
	}

	// ---- What's on offer (shared with the client's readout) -------------------------------------

	/** The primary powers, weakest tier first: speed and haste, resistance and jump boost, strength. */
	public static List<Holder<MobEffect>> primaryOptions() {
		List<Holder<MobEffect>> options = new ArrayList<>();
		for (int tier = 0; tier < BeaconBlockEntity.BEACON_EFFECTS.size() && tier < SECONDARY_LEVELS - 1; tier++) {
			options.addAll(BeaconBlockEntity.BEACON_EFFECTS.get(tier));
		}
		return options;
	}

	/** Pyramid layers a primary power needs. */
	public static int requiredLevels(final Holder<MobEffect> effect) {
		for (int tier = 0; tier < BeaconBlockEntity.BEACON_EFFECTS.size(); tier++) {
			if (BeaconBlockEntity.BEACON_EFFECTS.get(tier).contains(effect)) {
				return tier + 1;
			}
		}
		return Integer.MAX_VALUE;
	}

	/** The secondary powers: the picked primary at level II (if one's picked), and regeneration. */
	public static List<Holder<MobEffect>> secondaryOptions(final @Nullable Holder<MobEffect> pendingPrimary) {
		List<Holder<MobEffect>> options = new ArrayList<>();
		if (pendingPrimary != null) {
			options.add(pendingPrimary);
		}
		options.add(MobEffects.REGENERATION);
		return options;
	}

	/** The side of the beacon the payment lies on for a viewer at {@code eye}. */
	public static Direction paymentSide(final BlockPos pos, final Vec3 eye) {
		Vec3 toViewer = eye.subtract(Vec3.atCenterOf(pos));
		return Direction.getApproximateNearest(toViewer.x, 0.0, toViewer.z);
	}

	/** Whether a click on the beacon at {@code hit} landed on the payment. */
	private static boolean onPayment(final BlockPos pos, final Player player, final BlockHitResult hit) {
		Direction side = paymentSide(pos, player.getEyePosition());
		if (hit.getDirection() != side) {
			return false;
		}
		Vec3 fromMiddle = hit.getLocation().subtract(Vec3.atCenterOf(pos));
		double across = Math.abs(side.getAxis() == Direction.Axis.X ? fromMiddle.z : fromMiddle.x);
		double half = PAYMENT_SIZE / 2.0 + 1.0 / 32.0;
		return across <= half && Math.abs(fromMiddle.y) <= half;
	}

	// ---- Clicks (server) -------------------------------------------------------------------------

	public static InteractionResult useItemOn(final ItemStack stack, final Level level, final BlockPos pos, final Player player) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof NoUiBeacon beacon) {
			boolean ownPayment = beacon.nouimod$payment().isEmpty() || player.getUUID().equals(beacon.nouimod$owner());
			if (!stack.is(ItemTags.BEACON_PAYMENT_ITEMS) || !ownPayment) {
				fail(serverLevel, pos);
			} else {
				if (beacon.nouimod$payment().isEmpty()) {
					// Start from what it's doing now, like the vanilla screen.
					beacon.nouimod$setPending(beacon.nouimod$primary(), beacon.nouimod$secondary());
				} else {
					giveBack(beacon.nouimod$payment(), player); // swap
				}
				beacon.nouimod$setPayment(stack.consumeAndReturn(1, player), player.getUUID());
				serverLevel.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
				beacon.nouimod$changed();
			}
		}
		return InteractionResult.SUCCESS;
	}

	public static InteractionResult useWithoutItem(final Level level, final BlockPos pos, final Player player, final BlockHitResult hit) {
		if (!(level instanceof ServerLevel serverLevel) || !(level.getBlockEntity(pos) instanceof NoUiBeacon beacon)) {
			return InteractionResult.SUCCESS;
		}
		if (beacon.nouimod$payment().isEmpty() || !player.getUUID().equals(beacon.nouimod$owner())) {
			return InteractionResult.SUCCESS;
		}
		if (onPayment(pos, player, hit)) {
			giveBack(beacon.nouimod$payment(), player);
			beacon.nouimod$setPayment(ItemStack.EMPTY, null);
			serverLevel.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
			beacon.nouimod$changed();
		} else {
			confirm(serverLevel, pos, beacon);
		}
		return InteractionResult.SUCCESS;
	}

	/** Pays and starts the picked powers, if they're allowed with this many layers. */
	private static void confirm(final ServerLevel level, final BlockPos pos, final NoUiBeacon beacon) {
		Holder<MobEffect> primary = beacon.nouimod$pendingPrimary();
		Holder<MobEffect> secondary = beacon.nouimod$pendingSecondary();
		int levels = beacon.nouimod$levels();
		boolean primaryOk = primary != null && requiredLevels(primary) <= levels;
		boolean secondaryOk = secondary == null
			|| (levels >= SECONDARY_LEVELS && (secondary.equals(primary) || secondary.equals(MobEffects.REGENERATION)));
		if (levels <= 0 || !primaryOk || !secondaryOk) {
			fail(level, pos);
			return;
		}
		beacon.nouimod$setPowers(primary, secondary);
		beacon.nouimod$setPayment(ItemStack.EMPTY, null);
		BeaconBlockEntity.playSound(level, pos, SoundEvents.BEACON_POWER_SELECT);
		beacon.nouimod$changed();
	}

	/** Picks a power in one column, or unpicks it if it's already picked. */
	private static void select(
		final ServerLevel level, final BlockPos pos, final NoUiBeacon beacon, final Player player, final boolean secondary, final Holder<MobEffect> effect
	) {
		if (beacon.nouimod$payment().isEmpty() || !player.getUUID().equals(beacon.nouimod$owner())) {
			return;
		}
		Holder<MobEffect> primary = beacon.nouimod$pendingPrimary();
		Holder<MobEffect> second = beacon.nouimod$pendingSecondary();
		int levels = beacon.nouimod$levels();
		if (!secondary) {
			if (!primaryOptions().contains(effect) || requiredLevels(effect) > levels) {
				fail(level, pos);
				return;
			}
			Holder<MobEffect> newPrimary = effect.equals(primary) ? null : effect;
			// "Primary II" was the old primary; it doesn't carry over to a new one.
			if (second != null && second.equals(primary)) {
				second = null;
			}
			beacon.nouimod$setPending(newPrimary, second);
		} else {
			if (!secondaryOptions(primary).contains(effect) || levels < SECONDARY_LEVELS) {
				fail(level, pos);
				return;
			}
			beacon.nouimod$setPending(primary, effect.equals(second) ? null : effect);
		}
		level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.4F, 1.0F);
		beacon.nouimod$changed();
	}

	// ---- Ticking (server) ------------------------------------------------------------------------

	/** Gives the payment back once its owner walks away. */
	public static void serverTick(final Level level, final BlockPos pos, final BlockEntity blockEntity) {
		if (!(level instanceof ServerLevel serverLevel) || !(blockEntity instanceof NoUiBeacon beacon) || beacon.nouimod$payment().isEmpty()
			|| Math.floorMod(level.getGameTime() + pos.hashCode(), CHECK_INTERVAL) != 0) {
			return;
		}
		ServerPlayer owner = beacon.nouimod$owner() == null ? null : serverLevel.getServer().getPlayerList().getPlayer(beacon.nouimod$owner());
		if (owner != null && owner.level() == level && owner.distanceToSqr(Vec3.atCenterOf(pos)) <= RETURN_DISTANCE * RETURN_DISTANCE) {
			return;
		}
		if (owner != null) {
			giveBack(beacon.nouimod$payment(), owner);
		} else {
			Containers.dropItemStack(level, pos.getX(), pos.getY() + 1.0, pos.getZ(), beacon.nouimod$payment());
		}
		beacon.nouimod$setPayment(ItemStack.EMPTY, null);
		serverLevel.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		beacon.nouimod$changed();
	}

	private static void giveBack(final ItemStack stack, final Player player) {
		player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
	}

	private static void fail(final ServerLevel level, final BlockPos pos) {
		level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
