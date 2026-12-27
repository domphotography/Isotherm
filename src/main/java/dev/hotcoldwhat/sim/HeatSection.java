package dev.hotcoldwhat.sim;

import java.util.Arrays;

/**
 * Heat of one 16x16x16 chunk section. Values are deviations from the ambient temperature in °C, so an undisturbed
 * world is all zeros and needs no section at all.
 */
public final class HeatSection {
	public static final int SIZE = 16;
	public static final int VOLUME = 4096;

	public final int x;
	public final int y;
	public final int z;
	public final byte[] material = new byte[VOLUME];
	/** Per column: the lowest local y that is open to the sky (16 or more if none is). */
	public final int[] skyFrom = new int[256];
	public boolean hasSources;

	float[] current = new float[VOLUME];
	/** Holds the previous step's values between steps and the result while a step is running. */
	float[] other = new float[VOLUME];
	final HeatSection[] neighbours = new HeatSection[6];

	boolean awake;
	boolean inRange;
	boolean queued;
	boolean computed;
	int quietSteps;
	float maxDelta;
	float maxAbs;
	final float[] faceDelta = new float[6];
	final float[] faceAbs = new float[6];

	public HeatSection(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
		Arrays.fill(this.skyFrom, SIZE);
	}

	/** y is the major axis, so the vertical neighbour is 256 away. */
	public static int index(int x, int y, int z) {
		return (y & 15) << 8 | (z & 15) << 4 | x & 15;
	}

	/** Mean of the last two steps: convection works on alternating pairs of layers, which would make readings flicker. */
	public float get(int index) {
		return (this.current[index] + this.other[index]) * 0.5F;
	}

	public void set(int index, float deviation) {
		this.current[index] = deviation;
		this.other[index] = deviation;
	}

	public boolean isAwake() {
		return this.awake && this.inRange;
	}

	public boolean isInRange() {
		return this.inRange;
	}

	public float maxAbs() {
		float max = 0;
		for (int i = 0; i < VOLUME; i++) {
			max = Math.max(max, Math.abs(this.current[i]));
		}

		return max;
	}
}
