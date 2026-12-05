package com.matheus.nouimod.enchanting;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import java.util.Objects;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * What clicking an enchanting table does, instead of opening its screen. Called from
 * {@code EnchantingTableBlockMixin}.
 * <ul>
 *   <li>Holding lapis: put it in the table, where it stays.</li>
 *   <li>Holding something enchantable: lay it on the book (yours until you take it back).</li>
 *   <li>Empty hand: take your item back; if there's none, take the lapis.</li>
 *   <li>Clicking one of the 3 offers in the readout above it (client side): enchant. It arrives
 *       here as an {@link Enchant}.</li>
 *   <li>Walk away and your item comes back to you by itself.</li>
 * </ul>
 * Offers and enchanting are worked out by a throwaway vanilla enchanting menu, so costs, hints,
 * bookshelves and results are exactly vanilla's.
 */
public final class EnchantingInteractions {
	/**
	 * How far (in blocks, from the table's middle) the owner can go before their item comes back
	 * to them. Just past arm's reach, so you can put an item on from as far as you can click.
	 */
	private static final double RETURN_DISTANCE = 5.5;
	/** Ticks between checks (owner still nearby, offers still right with the bookshelves). */
	private static final int CHECK_INTERVAL = 10;

	private EnchantingInteractions() {
	}

	/** A click on offer {@code option} (0-2) in a table's readout, sent from the client. */
	public record Enchant(BlockPos pos, int option) implements CustomPacketPayload {
		public static final Type<Enchant> TYPE = new Type<>(NoUiMod.id("enchant"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Enchant> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Enchant::pos,
			ByteBufCodecs.VAR_INT, Enchant::option,
			Enchant::new
		);

		@Override
		public Type<Enchant> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Enchant.TYPE, Enchant.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Enchant.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			double reach = player.blockInteractionRange() + 2.0;
			if (SwitchedOff.off(Machine.ENCHANTING_TABLE) || player.isSpectator() || payload.option() < 0 || payload.option() >= EnchantingData.OPTIONS
				|| player.distanceToSqr(Vec3.atCenterOf(payload.pos())) > reach * reach) {
				return;
			}
			if (player.level().getBlockEntity(payload.pos()) instanceof EnchantingTableAccess table) {
				enchant(player.level(), payload.pos(), table, player, payload.option());
			}
		});
	}

	// ---- Clicks ---------------------------------------------------------------------------------

	public static InteractionResult useWithoutItem(final Level level, final BlockPos pos, final Player player) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof EnchantingTableAccess table) {
			EnchantingData data = table.nouimod$data();
			if (!data.item.isEmpty() && player.getUUID().equals(data.owner)) {
				giveBack(data.item, player);
				clearItem(data);
				sound(serverLevel, pos, true);
				table.nouimod$changed();
			} else if (!data.lapis.isEmpty()) {
				giveBack(data.lapis, player);
				data.lapis = ItemStack.EMPTY;
				sound(serverLevel, pos, true);
				refresh(serverLevel, pos, table);
				table.nouimod$changed();
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** Like vanilla, where clicking an enchanting table with anything opens it, you sneak to place a block against one. */
	public static InteractionResult useItemOn(final ItemStack stack, final Level level, final BlockPos pos, final Player player) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof EnchantingTableAccess table) {
			EnchantingData data = table.nouimod$data();
			if (stack.is(Items.LAPIS_LAZULI)) {
				int room = data.lapis.isEmpty() ? stack.getMaxStackSize() : data.lapis.getMaxStackSize() - data.lapis.getCount();
				if (room <= 0) {
					fail(serverLevel, pos);
				} else {
					ItemStack added = stack.consumeAndReturn(room, player);
					if (data.lapis.isEmpty()) {
						data.lapis = added;
					} else {
						data.lapis.grow(added.getCount());
					}
					sound(serverLevel, pos, false);
					refresh(serverLevel, pos, table);
					table.nouimod$changed();
				}
			} else if (stack.isEnchantable() && (data.item.isEmpty() || player.getUUID().equals(data.owner))) {
				if (!data.item.isEmpty()) {
					giveBack(data.item, player); // swap
				}
				data.item = stack.consumeAndReturn(1, player);
				data.owner = player.getUUID();
				sound(serverLevel, pos, false);
				refresh(serverLevel, pos, table);
				table.nouimod$changed();
			} else {
				fail(serverLevel, pos);
			}
		}
		return InteractionResult.SUCCESS;
	}

	private static void enchant(final ServerLevel level, final BlockPos pos, final EnchantingTableAccess table, final ServerPlayer player, final int option) {
		EnchantingData data = table.nouimod$data();
		if (data.item.isEmpty() || !player.getUUID().equals(data.owner)) {
			return;
		}
		EnchantmentMenu menu = vanillaMenu(level, pos, player, data);
		// Checks levels and lapis, enchants, takes the cost, plays the sound, like the screen's buttons.
		if (!menu.clickMenuButton(player, option)) {
			fail(level, pos);
			return;
		}
		data.item = menu.getSlot(0).getItem().copy();
		data.lapis = menu.getSlot(1).getItem().copy();
		refresh(level, pos, table);
		table.nouimod$changed();
	}

	// ---- Ticking (server) -----------------------------------------------------------------------

	/** Gives the item back once its owner walks away, and keeps the offers up to date. */
	public static void serverTick(final Level level, final BlockPos pos, final BlockEntity blockEntity) {
		if (!(level instanceof ServerLevel serverLevel) || !(blockEntity instanceof EnchantingTableAccess table)
			|| Math.floorMod(level.getGameTime() + pos.hashCode(), CHECK_INTERVAL) != 0) {
			return;
		}
		EnchantingData data = table.nouimod$data();
		if (data.item.isEmpty()) {
			return;
		}
		ServerPlayer owner = data.owner == null ? null : serverLevel.getServer().getPlayerList().getPlayer(data.owner);
		boolean nearby = owner != null && owner.level() == level
			&& owner.distanceToSqr(Vec3.atCenterOf(pos)) <= RETURN_DISTANCE * RETURN_DISTANCE;
		if (nearby) {
			if (refresh(serverLevel, pos, table)) {
				table.nouimod$changed(); // bookshelves added or taken away
			}
			return;
		}
		if (owner != null) {
			giveBack(data.item, owner);
		} else {
			// Owner left the game: it pops off onto the table.
			Containers.dropItemStack(level, pos.getX(), pos.getY() + 0.8, pos.getZ(), data.item);
		}
		clearItem(data);
		sound(serverLevel, pos, true);
		table.nouimod$changed();
	}

	// ---- Helpers --------------------------------------------------------------------------------

	/**
	 * Works out the 3 offers again, the way the vanilla screen would for the item's owner.
	 * Returns whether they changed.
	 */
	private static boolean refresh(final ServerLevel level, final BlockPos pos, final EnchantingTableAccess table) {
		EnchantingData data = table.nouimod$data();
		EnchantingData.Offer[] before = data.offers.clone();
		ServerPlayer owner = data.owner == null ? null : level.getServer().getPlayerList().getPlayer(data.owner);
		if (data.item.isEmpty() || owner == null) {
			data.clearOffers();
		} else {
			EnchantmentMenu menu = vanillaMenu(level, pos, owner, data);
			IdMap<Holder<Enchantment>> ids = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
			for (int i = 0; i < EnchantingData.OPTIONS; i++) {
				Holder<Enchantment> clue = menu.enchantClue[i] >= 0 ? ids.byId(menu.enchantClue[i]) : null;
				Optional<ResourceKey<Enchantment>> key = clue == null ? Optional.empty() : clue.unwrapKey();
				data.offers[i] = new EnchantingData.Offer(menu.costs[i], key, menu.levelClue[i]);
			}
		}
		for (int i = 0; i < EnchantingData.OPTIONS; i++) {
			if (!Objects.equals(before[i], data.offers[i])) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A throwaway vanilla enchanting menu holding the table's item and lapis, which works out
	 * the offers (counting bookshelves). It's never shown, and never closed (closing would hand
	 * its items to the player).
	 */
	private static EnchantmentMenu vanillaMenu(final ServerLevel level, final BlockPos pos, final Player player, final EnchantingData data) {
		EnchantmentMenu menu = new EnchantmentMenu(0, player.getInventory(), ContainerLevelAccess.create(level, pos));
		menu.getSlot(1).set(data.lapis.copy());
		menu.getSlot(0).set(data.item.copy());
		return menu;
	}

	private static void clearItem(final EnchantingData data) {
		data.item = ItemStack.EMPTY;
		data.owner = null;
		data.clearOffers();
	}

	private static void giveBack(final ItemStack stack, final Player player) {
		player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
	}

	private static void sound(final ServerLevel level, final BlockPos pos, final boolean removed) {
		level.playSound(null, pos, removed ? SoundEvents.ITEM_FRAME_REMOVE_ITEM : SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	private static void fail(final ServerLevel level, final BlockPos pos) {
		level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
