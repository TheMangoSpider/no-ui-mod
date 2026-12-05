package com.matheus.nouimod.client.config;

import com.matheus.nouimod.config.ConfigSync;
import com.matheus.nouimod.config.NoUiConfig;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Uses a server's machine switches while connected to it, so what you see and click matches
 * what it does; back to your own on leaving. (In singleplayer your own are the server's.)
 */
public final class ClientConfigSync {
	private ClientConfigSync() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(ConfigSync.Switches.TYPE, (payload, context) -> {
			if (!context.client().hasSingleplayerServer()) {
				NoUiConfig.useServer(payload.on());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> NoUiConfig.useServer(null));
	}
}
