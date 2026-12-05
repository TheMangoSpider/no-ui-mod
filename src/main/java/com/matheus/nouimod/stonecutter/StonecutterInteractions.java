package com.matheus.nouimod.stonecutter;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What clicking a stonecutter does, instead of opening its screen. Called from {@code StonecutterBlockMixin}.
 * <ul>
 *   <li>Holding an item: put the stack on the blade (same item tops it up, another swaps).</li>
 *   <li>Empty hand: take the stack back.</li>
 *   <li>Clicking one of the result holograms floating above it (client side): cut one, or the
 *       whole stack when sneaking. It arrives here as a {@link Cut}.</li>
 * </ul>
 */
public final class StonecutterInteractions {
	private StonecutterInteractions() {
	}

	/** A click on result hologram {@code index}, sent from the client. */
	public record Cut(BlockPos pos, int index, boolean all) implements CustomPacketPayload {
		public static final Type<Cut> TYPE = new Type<>(NoUiMod.id("stonecutter_cut"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Cut> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Cut::pos,
			ByteBufCodecs.VAR_INT, Cut::index,
			ByteBufCodecs.BOOL, Cut::all,
			Cut::new
		);

		@Override
		public Type<Cut> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Cut.TYPE, Cut.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Cut.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			// Only for a stonecutter they're close enough to use (the holograms float a bit above it).
			double reach = player.blockInteractionRange() + 2.0;
			if (SwitchedOff.off(Machine.STONECUTTER) || player.isSpectator() || player.distanceToSqr(Vec3.atCenterOf(payload.pos())) > reach * reach) {
				return;
			}
			if (player.level().getBlockEntity(payload.pos()) instanceof StonecutterBlockEntity stonecutter) {
				stonecutter.cut(player.level(), player, payload.index(), payload.all());
			}
		});
	}

	public static InteractionResult useWithoutItem(final Level level, final BlockPos pos, final Player player) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof StonecutterBlockEntity stonecutter) {
			stonecutter.take(serverLevel, player);
		}
		return InteractionResult.SUCCESS;
	}

	/** Like vanilla, where clicking a stonecutter with anything opens it, you sneak to place a block against one. */
	public static InteractionResult useItemOn(final ItemStack stack, final Level level, final BlockPos pos, final Player player) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof StonecutterBlockEntity stonecutter) {
			stonecutter.insert(serverLevel, stack, player);
		}
		return InteractionResult.SUCCESS;
	}
}
