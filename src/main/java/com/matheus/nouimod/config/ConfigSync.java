package com.matheus.nouimod.config;

import com.matheus.nouimod.NoUiMod;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sends the server's machine switches to each player who joins (see {@link NoUiConfig}). */
public final class ConfigSync {
	private ConfigSync() {
	}

	/** Which machines are on, by their config key. */
	public record Switches(Map<Machine, Boolean> on) implements CustomPacketPayload {
		public static final Type<Switches> TYPE = new Type<>(NoUiMod.id("config"));
		public static final StreamCodec<FriendlyByteBuf, Switches> CODEC = StreamCodec.of(
			(buffer, switches) -> {
				buffer.writeVarInt(switches.on().size());
				switches.on().forEach((machine, on) -> {
					buffer.writeUtf(machine.key);
					buffer.writeBoolean(on);
				});
			},
			buffer -> {
				Map<Machine, Boolean> on = new EnumMap<>(Machine.class);
				int count = buffer.readVarInt();
				for (int i = 0; i < count; i++) {
					String key = buffer.readUtf();
					boolean value = buffer.readBoolean();
					for (Machine machine : Machine.values()) {
						if (machine.key.equals(key)) {
							on.put(machine, value); // unknown keys (a newer server) are skipped
						}
					}
				}
				return new Switches(on);
			}
		);

		@Override
		public Type<Switches> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Switches.TYPE, Switches.CODEC);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (ServerPlayNetworking.canSend(handler.getPlayer(), Switches.TYPE)) {
				sender.sendPacket(new Switches(NoUiConfig.activeCopy()));
			}
		});
	}
}
