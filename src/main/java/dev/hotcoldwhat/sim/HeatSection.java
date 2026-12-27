package dev.hotcoldwhat.sim;

import java.util.Arrays;
import org.jspecify.annotations.Nullable;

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

	/** Sums over the current averaging window and those of the window before; null while there is nothing to compare. */
	private float @Nullable [] windowSum;
	private float @Nullable [] windowBefore;
	private int windowSteps;
	/** Asleep although it was still fluctuating, because its averages had stopped changing. */
	boolean steady;
	/** Set at the end of a window: whether averages at each face have moved. */
	boolean windowClosed;
	final boolean[] faceDrift = new boolean[6];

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

	void resetWindow() {
		this.windowSum = null;
		this.windowBefore = null;
		this.windowSteps = 0;
		this.steady = false;
	}

	/** Adds the freshly computed step to the running average. Returns true if the average has stopped moving. */
	boolean average(float drift, int steps) {
		this.windowClosed = false;
		if (this.windowSum == null) {
			this.windowSum = new float[VOLUME];
		}

		float[] sum = this.windowSum;
		float[] now = this.other;
		for (int i = 0; i < VOLUME; i++) {
			sum[i] += now[i];
		}

		if (++this.windowSteps < steps) {
			return false;
		}

		float[] before = this.windowBefore;
		this.windowBefore = sum;
		this.windowSum = null;
		this.windowSteps = 0;
		if (before == null) {
			return false;
		}

		this.windowClosed = true;
		boolean calm = true;
		Arrays.fill(this.faceDrift, false);
		for (int i = 0; i < VOLUME; i++) {
			if (Math.abs(sum[i] - before[i]) > (drift + 0.03F * Math.abs(sum[i] / steps)) * steps) {
				calm = false;
				int x = i & 15;
				int y = i >> 8;
				int z = i >> 4 & 15;
				this.faceDrift[0] |= x == 0;
				this.faceDrift[1] |= x == 15;
				this.faceDrift[2] |= y == 0;
				this.faceDrift[3] |= y == 15;
				this.faceDrift[4] |= z == 0;
				this.faceDrift[5] |= z == 15;
			}
		}

		return calm;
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
