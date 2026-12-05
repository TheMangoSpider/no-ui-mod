package com.matheus.nouimod.beacon;

import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Added to vanilla beacons by {@code BeaconBlockEntityMixin}: the payment lying on the beacon,
 * whose it is, and the powers picked in the readout but not paid for yet. Saved with the beacon
 * and sent to clients with its other data. See {@link BeaconInteractions}.
 */
public interface NoUiBeacon {
	ItemStack nouimod$payment();

	void nouimod$setPayment(ItemStack payment, @Nullable UUID owner);

	/** Who put the payment on: only they can pick powers, pay, or take it back. */
	@Nullable UUID nouimod$owner();

	@Nullable Holder<MobEffect> nouimod$pendingPrimary();

	@Nullable Holder<MobEffect> nouimod$pendingSecondary();

	void nouimod$setPending(@Nullable Holder<MobEffect> primary, @Nullable Holder<MobEffect> secondary);

	/** How many pyramid layers it stands on (0-4). Also known on the client. */
	int nouimod$levels();

	@Nullable Holder<MobEffect> nouimod$primary();

	@Nullable Holder<MobEffect> nouimod$secondary();

	/** Server only: sets the beacon's powers, like the vanilla screen's confirm button. */
	void nouimod$setPowers(@Nullable Holder<MobEffect> primary, @Nullable Holder<MobEffect> secondary);

	/** Server only: saves and sends everything to nearby players. */
	void nouimod$changed();
}
