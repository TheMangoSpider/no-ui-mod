package com.matheus.nouimod.brewing;

/** Added to vanilla brewing stands by {@code BrewingStandBlockEntityMixin}, for drawing on the client. */
public interface NoUiBrewing {
	/** How much fuel is left in the stand (0 to 1): the rod's lit part. Stored blaze powder counts as full. */
	float nouimod$fuelLeft();

	/**
	 * Client: how far the floating ingredient has dissolved (0 to 1), easing toward {@code target}
	 * so it shrinks smoothly when brewing starts and grows back when it's done. {@code time} is
	 * game time in ticks.
	 */
	float nouimod$easeDissolve(float target, float time);

	/** How far along the current brew is (0 to 1), or -1 if it isn't brewing. */
	float nouimod$brewProgress(float partialTicks);
}
