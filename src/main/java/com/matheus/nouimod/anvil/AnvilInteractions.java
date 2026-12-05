package com.matheus.nouimod.anvil;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What clicking an anvil does, instead of opening its screen. Called from {@code AnvilBlockMixin}.
 * <ul>
 *   <li>Right-click a slot on top with an item: put the stack there (left = the item to work
 *       on, right = material, book or second item). Around the slots: left if it's empty.</li>
 *   <li>Right-click a slot with an empty hand: take it back.</li>
 *   <li>Right-click the top around the slots, or a side, with an empty hand: use the anvil.</li>
 *   <li>Right-click the readout's name line (client side) to type a new name; it arrives here
 *       as a {@link Rename}.</li>
 * </ul>
 */
public final class AnvilInteractions {
	private AnvilInteractions() {
	}

	/** The name typed on an anvil's name line, sent from the client. */
	public record Rename(BlockPos pos, String name) implements CustomPacketPayload {
		public static final Type<Rename> TYPE = new Type<>(NoUiMod.id("anvil_rename"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Rename> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Rename::pos,
			ByteBufCodecs.stringUtf8(AnvilMenu.MAX_NAME_LENGTH), Rename::name,
			Rename::new
		);

		@Override
		public Type<Rename> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Rename.TYPE, Rename.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Rename.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			// Only for an anvil they're close enough to use.
			if (SwitchedOff.off(Machine.ANVIL) || player.distanceToSqr(Vec3.atCenterOf(payload.pos())) > 8.0 * 8.0) {
				return;
			}
			if (player.level().getBlockEntity(payload.pos()) instanceof AnvilBlockEntity anvil) {
				anvil.rename(player.level(), payload.name(), player);
			}
		});
	}

	public static InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof AnvilBlockEntity anvil) {
			int slot = AnvilLayout.slotAt(state, pos, hit);
			if (slot >= 0 && !anvil.getItem(slot).isEmpty()) {
				anvil.take(serverLevel, slot, player);
			} else if (slot < 0) {
				anvil.work(serverLevel, player);
			}
		}
		return InteractionResult.SUCCESS;
	}

	public static InteractionResult useItemOn(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		int slot = AnvilLayout.slotAt(state, pos, hit);
		if (slot < 0 && hit.getDirection() != net.minecraft.core.Direction.UP) {
			return InteractionResult.PASS; // a side: act like a normal block (e.g. place a block against it)
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof AnvilBlockEntity anvil) {
			anvil.insert(serverLevel, slot, stack, player);
		}
		return InteractionResult.SUCCESS;
	}
}
