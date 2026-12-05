package com.matheus.nouimod.client;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.chest.SlotTakes;
import com.matheus.nouimod.chest.VehicleChests;
import com.matheus.nouimod.client.mixin.MinecraftAccessor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import org.jspecify.annotations.Nullable;

/**
 * Hold right-click with an empty hand and sweep across a container's items to grab each one as
 * your aim reaches it, instead of vanilla's one click every 0.2 seconds (like the Mouse Tweaks
 * mod does in inventory screens). Works with sneaking too (every stack of each item).
 *
 * <p>It starts as soon as you aim into a container while holding (the black area of a chest,
 * gaps between items included) and lasts until you let go. While sliding, only reaching a new
 * item clicks: staying on one spot, crossing gaps or sliding off the container never do, so it
 * can't close the chest on you.
 *
 * <p>Each grab names the exact slot shown under the crosshair ({@link SlotTakes.TakeAt},
 * {@link VehicleChests.Take}) instead of a normal click, because while sweeping fast the
 * server's idea of where you're looking lags behind and could land on a gap.
 */
public final class SlideToTake {
	/** While sliding, the right-click wait is held at least this high, so vanilla never repeats. */
	private static final int HOLD_DELAY = 2;

	private static boolean wasDown;
	private static boolean sliding;
	private static HoveredItem.@Nullable Key last;

	private SlideToTake() {
	}

	public static void init() {
		// Before vanilla handles the use key this tick.
		ClientTickEvents.START_CLIENT_TICK.register(SlideToTake::tick);
	}

	private static void tick(final Minecraft minecraft) {
		boolean down = minecraft.options.keyUse.isDown();
		boolean pressed = down && !wasDown;
		wasDown = down;
		if (!down || minecraft.player == null || minecraft.gui.screen() != null || !minecraft.player.getMainHandItem().isEmpty()
			|| !NoUiConfig.on(Machine.SLIDE_TO_TAKE)) {
			sliding = false;
			last = null;
			return;
		}
		HoveredItem.Key now = HoveredItem.current();
		if (pressed) {
			// Vanilla's own click takes this one.
			sliding = now != null;
			last = now;
			return;
		}
		if (!sliding) {
			if (now == null) {
				return;
			}
			// Aimed into a container mid-hold (say right after the click that opened it): start now.
			sliding = true;
			last = null;
		}
		MinecraftAccessor clicks = (MinecraftAccessor) minecraft;
		// Never vanilla's repeating click while sliding: only grabs below.
		clicks.nouimod$setRightClickDelay(Math.max(clicks.nouimod$getRightClickDelay(), HOLD_DELAY));
		if (now != null && now.slot() >= 0 && !now.equals(last)) {
			boolean all = minecraft.player.isShiftKeyDown() && NoUiConfig.on(Machine.SNEAK_TAKE_ALL);
			if (now.target() instanceof BlockPos pos) {
				ClientPlayNetworking.send(new SlotTakes.TakeAt(pos, now.slot(), all));
			} else if (now.target() instanceof Integer entityId) {
				ClientPlayNetworking.send(new VehicleChests.Take(entityId, now.slot(), all));
			}
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			last = now;
		}
	}
}
