package com.matheus.nouimod.loom;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerPattern;

/**
 * What clicking a loom does, instead of opening its screen. Called from {@code LoomBlockMixin}.
 * <ul>
 *   <li>Holding a banner: lay it on top of the loom.</li>
 *   <li>Holding a dye with a banner on: every pattern you can add floats above the loom as a
 *       preview of your banner with it, in that dye's color (the client draws them). Click one
 *       to add it; it arrives here as an {@link Apply}. Place a pattern item (creeper charge,
 *       flower charge...) on the loom to select its patterns, like vanilla's reusable pattern slot.
 *       An off-hand pattern item still works when none is stored.</li>
 *   <li>Empty hand: take the banner back.</li>
 * </ul>
 */
public final class LoomInteractions {
	private LoomInteractions() {
	}

	/** Adding {@code pattern} to the banner on the loom at {@code pos}, with the dye in hand. */
	public record Apply(BlockPos pos, Holder<BannerPattern> pattern) implements CustomPacketPayload {
		public static final Type<Apply> TYPE = new Type<>(NoUiMod.id("loom_apply"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Apply::pos,
			BannerPattern.STREAM_CODEC, Apply::pattern,
			Apply::new
		);

		@Override
		public Type<Apply> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Apply.TYPE, Apply.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Apply.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			// The previews float above the loom, a little further than the block.
			if (SwitchedOff.off(Machine.LOOM) || player.isSpectator() || !player.isWithinBlockInteractionRange(payload.pos(), 3.0)) {
				return;
			}
			if (player.level().getBlockEntity(payload.pos()) instanceof LoomBlockEntity loom
				&& !loom.addPattern(player.level(), payload.pattern(), player.getMainHandItem(), player)) {
				fail(player.level(), payload.pos());
			}
		});
	}

	public static InteractionResult useWithoutItem(final Level level, final BlockPos pos, final Player player) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof LoomBlockEntity loom) {
			loom.take(serverLevel, player);
		}
		return InteractionResult.SUCCESS;
	}

	/** Like vanilla, where clicking a loom with anything opens it, you sneak to place a block against one. */
	public static InteractionResult useItemOn(final ItemStack stack, final Level level, final BlockPos pos, final Player player) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof LoomBlockEntity loom) {
			if (LoomBlockEntity.isPatternItem(stack)) {
				loom.putPatternItem(serverLevel, stack, player);
			} else if (LoomBlockEntity.isBanner(stack)) {
				loom.putBanner(serverLevel, stack, player);
			} else if (!LoomBlockEntity.isDye(stack) || loom.banner().isEmpty()) {
				// A dye on the block itself does nothing: you pick a pattern from the previews above.
				fail(serverLevel, pos);
			}
		}
		return InteractionResult.SUCCESS;
	}

	private static void fail(final ServerLevel level, final BlockPos pos) {
		level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
