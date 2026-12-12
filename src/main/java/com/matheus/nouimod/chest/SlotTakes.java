package com.matheus.nouimod.chest;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Taking a stack from a block container by naming its slot, sent by the client while you hold
 * right-click and sweep across the items ({@code SlideToTake}). A normal click lets the server
 * work out the item from where you're looking, but while sweeping fast the server's idea of
 * your aim lags behind your screen and can land on a gap; the client knows exactly which item
 * it showed under your crosshair. This side checks you're in reach and the container is open.
 */
public final class SlotTakes {
	private SlotTakes() {
	}

	/** Take the stack in {@code slot} of the container at {@code pos}; with {@code all}, every stack of that item. */
	public record TakeAt(BlockPos pos, int slot, boolean all) implements CustomPacketPayload {
		public static final Type<TakeAt> TYPE = new Type<>(NoUiMod.id("take_at"));
		public static final StreamCodec<RegistryFriendlyByteBuf, TakeAt> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, TakeAt::pos,
			ByteBufCodecs.VAR_INT, TakeAt::slot,
			ByteBufCodecs.BOOL, TakeAt::all,
			TakeAt::new
		);

		@Override
		public Type<TakeAt> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(TakeAt.TYPE, TakeAt.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TakeAt.TYPE, (payload, context) -> take(context.player(), payload));
	}

	private static void take(final ServerPlayer player, final TakeAt payload) {
		BlockPos pos = payload.pos();
		if (player.isSpectator() || !player.isWithinBlockInteractionRange(pos, 2.0)) {
			return;
		}
		Machine machine = switch (player.level().getBlockEntity(pos)) {
			case EnderChestBlockEntity ignored -> Machine.ENDER_CHEST;
			case ChestBlockEntity ignored -> Machine.CHEST;
			case ShulkerBoxBlockEntity ignored -> Machine.SHULKER_BOX;
			case BarrelBlockEntity ignored -> Machine.BARREL;
			case HopperBlockEntity ignored -> Machine.HOPPER;
			case DispenserBlockEntity ignored -> Machine.DISPENSER;
			case null, default -> null;
		};
		if (machine == null || SwitchedOff.off(machine)) {
			return;
		}
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(pos);
		BlockEntity blockEntity = level.getBlockEntity(pos);
		Container items;
		List<Container> group = new ArrayList<>();
		if (blockEntity instanceof EnderChestBlockEntity && blockEntity instanceof NoUiChest lid) {
			if (!lid.nouimod$isLidOpen()) {
				return;
			}
			items = player.getEnderChestInventory();
			group.add(items);
		} else if (blockEntity instanceof ChestBlockEntity chest && chest instanceof NoUiChest lid) {
			if (!lid.nouimod$isLidOpen()) {
				return;
			}
			items = chest;
			for (BlockPos half : ChestLayout.halves(pos, state)) {
				if (level.getBlockEntity(half) instanceof ChestBlockEntity halfChest && !group.contains(halfChest)) {
					group.add(halfChest);
				}
			}
		} else if (blockEntity instanceof ShulkerBoxBlockEntity shulker && shulker instanceof NoUiChest lid) {
			if (!lid.nouimod$isLidOpen()) {
				return;
			}
			items = shulker;
			group.add(items);
		} else if (blockEntity instanceof BarrelBlockEntity barrel) {
			if (!state.getValue(BarrelBlock.OPEN)) {
				return;
			}
			items = barrel;
			group.add(items);
		} else if (blockEntity instanceof HopperBlockEntity || blockEntity instanceof DispenserBlockEntity) {
			RandomizableContainerBlockEntity container = (RandomizableContainerBlockEntity) blockEntity;
			container.unpackLootTable(player);
			items = container;
			group.add(items);
		} else {
			return;
		}
		int slot = payload.slot();
		if (slot < 0 || slot >= items.getContainerSize() || items.getItem(slot).isEmpty()) {
			return;
		}
		if (payload.all() && NoUiConfig.on(Machine.SNEAK_TAKE_ALL)) {
			ChestInteractions.takeAllLike(level, pos, group, items.getItem(slot), player);
			return;
		}
		ItemStack taken = items.removeItemNoUpdate(slot);
		items.setChanged();
		ChestInteractions.addToMainInventory(player, taken);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
	}
}
