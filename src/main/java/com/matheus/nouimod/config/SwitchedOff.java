package com.matheus.nouimod.config;

import com.matheus.nouimod.anvil.AnvilBlockEntity;
import com.matheus.nouimod.beacon.NoUiBeacon;
import com.matheus.nouimod.cartography.CartographyTableBlockEntity;
import com.matheus.nouimod.chest.NoUiChest;
import com.matheus.nouimod.enchanting.EnchantingData;
import com.matheus.nouimod.enchanting.EnchantingTableAccess;
import com.matheus.nouimod.fletching.FletchingTableBlockEntity;
import com.matheus.nouimod.grindstone.GrindstoneBlockEntity;
import com.matheus.nouimod.loom.LoomBlockEntity;
import com.matheus.nouimod.stonecutter.StonecutterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * What happens when a switched-off machine is clicked, before vanilla takes over: anything
 * still lying on it from when it was on is handed back (that click does nothing else), and a
 * chest-like lid we opened is put back in vanilla's hands.
 */
public final class SwitchedOff {
	private SwitchedOff() {
	}

	/** Whether {@code machine} is switched off. */
	public static boolean off(final Machine machine) {
		return !NoUiConfig.on(machine);
	}

	/**
	 * Hands back whatever the mod kept on the block at {@code pos}. Returns true if there was
	 * anything (then the click is used up; otherwise vanilla handles it).
	 */
	public static boolean giveBack(final Level level, final BlockPos pos, final Player player) {
		BlockEntity blockEntity = level.getBlockEntity(pos);
		if (blockEntity instanceof NoUiChest lid && lid.nouimod$isLidOpen() && !level.isClientSide()) {
			lid.nouimod$setLidOpen(false); // vanilla opens and closes it from now on
		}
		boolean had = switch (blockEntity) {
			case AnvilBlockEntity anvil -> !anvil.getItem(0).isEmpty() || !anvil.getItem(1).isEmpty();
			case GrindstoneBlockEntity grindstone -> !grindstone.items().isEmpty();
			case StonecutterBlockEntity stonecutter -> !stonecutter.input().isEmpty();
			case CartographyTableBlockEntity table -> !table.map().isEmpty();
			case LoomBlockEntity loom -> !loom.banner().isEmpty();
			case FletchingTableBlockEntity table -> !table.arrows().isEmpty();
			case EnchantingTableAccess table -> !table.nouimod$data().item.isEmpty() || !table.nouimod$data().lapis.isEmpty();
			case NoUiBeacon beacon -> !beacon.nouimod$payment().isEmpty();
			case null, default -> false;
		};
		if (!had || !(level instanceof ServerLevel serverLevel)) {
			return had;
		}
		switch (blockEntity) {
			case AnvilBlockEntity anvil -> {
				for (int slot = 0; slot < 2; slot++) {
					if (!anvil.getItem(slot).isEmpty()) {
						anvil.take(serverLevel, slot, player);
					}
				}
			}
			case GrindstoneBlockEntity grindstone -> {
				for (int slot = 0; slot < grindstone.items().getContainerSize(); slot++) {
					if (!grindstone.items().getItem(slot).isEmpty()) {
						grindstone.take(serverLevel, slot, player);
					}
				}
			}
			case StonecutterBlockEntity stonecutter -> stonecutter.take(serverLevel, player);
			case CartographyTableBlockEntity table -> table.take(serverLevel, player);
			case LoomBlockEntity loom -> loom.take(serverLevel, player);
			case FletchingTableBlockEntity table -> table.take(serverLevel, player);
			case EnchantingTableAccess table -> {
				EnchantingData data = table.nouimod$data();
				give(data.item, player);
				give(data.lapis, player);
				data.item = ItemStack.EMPTY;
				data.lapis = ItemStack.EMPTY;
				data.owner = null;
				data.clearOffers();
				table.nouimod$changed();
			}
			case NoUiBeacon beacon -> {
				give(beacon.nouimod$payment(), player);
				beacon.nouimod$setPayment(ItemStack.EMPTY, null);
				beacon.nouimod$changed();
			}
			default -> {
			}
		}
		return true;
	}

	private static void give(final ItemStack stack, final Player player) {
		if (!stack.isEmpty()) {
			player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
		}
	}
}
