package dev.hotcoldwhat.sim;

import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/**
 * One time step of one section, for deviations from ambient. Each step has two halves:
 * <ol>
 * <li>Exchange: every pair of touching cells evens out in proportion to its conductance and temperature difference, and
 * everything loses a little heat to its surroundings, open air most. All shares taken from one cell add up to less than
 * 1, so no cell can overshoot its neighbours.</li>
 * <li>Convection: where air lies below cooler air, the two trade places. Layers are paired alternately, so a warm parcel
 * climbs one block per step. It mixes little on the way and spreads out when it meets a ceiling. Warm air that is already on top stays there, so heat collects under ceilings.</li>
 * </ol>
 * The layers just above and below the section go through the first half here too, so both sections at a border work out the
 * same trade and no heat is lost or invented there.
 */
final class HeatKernel {
	private static final int P = 18;
	private static final int PY = P * P;
	private static final int LAYERS = 20;

	/** Faces: 0 -x, 1 +x, 2 -y, 3 +y, 4 -z, 5 +z. */
	static final int[] DX = {-1, 1, 0, 0, 0, 0};
	static final int[] DY = {0, 0, -1, 1, 0, 0};
	static final int[] DZ = {0, 0, 0, 0, -1, 1};

	/** Padded copy of the section: x and z from -1 to 16, y from -2 to 17. */
	private final float[] t = new float[PY * LAYERS];
	private final byte[] m = new byte[PY * LAYERS];
	/** For air: 1 = has a ceiling right above, 2 = has a floor right below, plus 4 for any air. 0 for everything else. */
	private final byte[] surface = new byte[PY * LAYERS];
	/** Temperatures after the exchange half, for y from -1 to 16. */
	private final float[] e = new float[PY * LAYERS];

	private static int padded(int x, int y, int z) {
		return (y + 2) * PY + (z + 1) * P + x + 1;
	}

	private void gather(HeatSection s) {
		HeatSection below = s.neighbours[2];
		HeatSection above = s.neighbours[3];
		for (int y = 0; y < 16; y++) {
			this.layer(s, s, y, y, y);
		}

		this.layer(below, s, 14, -2, 0);
		this.layer(below, s, 15, -1, 0);
		this.layer(above, s, 0, 16, 15);
		this.layer(above, s, 1, 17, 15);
	}

	/**
	 * Copies one layer with its rim. Where nothing is simulated there is more of the same material (taken from the
	 * nearest layer of this section) at ambient temperature.
	 */
	private void layer(@Nullable HeatSection from, HeatSection self, int sourceY, int y, int nearestY) {
		int source = sourceY << 8;
		int nearest = nearestY << 8;
		for (int z = 0; z < 16; z++) {
			int to = padded(0, y, z);
			if (from != null) {
				System.arraycopy(from.current, source | z << 4, this.t, to, 16);
				System.arraycopy(from.material, source | z << 4, this.m, to, 16);
			} else {
				Arrays.fill(this.t, to, to + 16, 0);
				System.arraycopy(self.material, nearest | z << 4, this.m, to, 16);
			}
		}

		HeatSection west = from == null ? null : from.neighbours[0];
		HeatSection east = from == null ? null : from.neighbours[1];
		HeatSection north = from == null ? null : from.neighbours[4];
		HeatSection south = from == null ? null : from.neighbours[5];
		for (int a = 0; a < 16; a++) {
			this.rim(west, padded(-1, y, a), source | a << 4 | 15, padded(0, y, a));
			this.rim(east, padded(16, y, a), source | a << 4, padded(15, y, a));
			this.rim(north, padded(a, y, -1), source | 15 << 4 | a, padded(a, y, 0));
			this.rim(south, padded(a, y, 16), source | a, padded(a, y, 15));
		}
	}

	private void rim(@Nullable HeatSection n, int to, int theirs, int inner) {
		if (n != null) {
			this.t[to] = n.current[theirs];
			this.m[to] = n.material[theirs];
		} else {
			this.t[to] = 0;
			this.m[to] = this.m[inner];
		}
	}

	private void exchange(HeatSection s, MaterialTable table) {
		SimParams p = table.params();
		float[] t = this.t;
		byte[] m = this.m;
		float[] e = this.e;
		float[] upShare = table.upShare;
		float[] downShare = table.downShare;
		float[] sideShare = table.sideShare;
		for (int c = PY; c < PY * (LAYERS - 1); c++) {
			this.surface[c] = !table.airlike[m[c] & 0xFF] ? 0
					: (byte) (4 | (table.airlike[m[c + PY] & 0xFF] ? 0 : 1) | (table.airlike[m[c - PY] & 0xFF] ? 0 : 2));
		}

		float spread = p.surfaceSpread() - p.airMixing();
		for (int y = -1; y <= 16; y++) {
			HeatSection owner = y < 0 ? s.neighbours[2] : y > 15 ? s.neighbours[3] : s;
			for (int z = 0; z < 16; z++) {
				int c = padded(0, y, z);
				for (int x = 0; x < 16; x++, c++) {
					int self = m[c] & 0xFF;
					float ti = t[c];
					if (table.source[self]) {
						e[c] = ti;
						continue;
					}

					int row = self << 8;
					float gain = sideShare[row | m[c - 1] & 0xFF] * (t[c - 1] - ti)
							+ sideShare[row | m[c + 1] & 0xFF] * (t[c + 1] - ti)
							+ sideShare[row | m[c - P] & 0xFF] * (t[c - P] - ti)
							+ sideShare[row | m[c + P] & 0xFF] * (t[c + P] - ti)
							+ downShare[row | m[c - PY] & 0xFF] * (t[c - PY] - ti)
							+ upShare[row | m[c + PY] & 0xFF] * (t[c + PY] - ti);
					if (this.surface[c] != 0) {
						gain += spread * (this.spread(c, c - 1) + this.spread(c, c + 1) + this.spread(c, c - P) + this.spread(c, c + P));
					}

					float loss;
					if (!table.airlike[self]) {
						loss = p.solidLoss();
					} else if (owner != null && (y & 15) >= owner.skyFrom[z << 4 | x]) {
						loss = p.openAirLoss();
					} else {
						loss = p.shelteredLoss();
					}

					e[c] = (ti + gain) * (1 - loss);
				}
			}
		}
	}

	/** Warm air that has hit a ceiling runs out sideways along it, and so does cold air along a floor. */
	private float spread(int self, int neighbour) {
		int along = this.t[self] + this.t[neighbour] > 0 ? 1 : 2;
		int a = this.surface[self];
		int b = this.surface[neighbour];
		// One surface is enough, so that the air also runs out into openings.
		return (a & b & 4) != 0 && ((a | b) & along) != 0 ? this.t[neighbour] - this.t[self] : 0;
	}

	void step(HeatSection s, MaterialTable table, long step) {
		this.gather(s);
		this.exchange(s, table);
		SimParams p = table.params();
		byte[] m = this.m;
		float[] e = this.e;
		boolean[] airlike = table.airlike;
		float[] out = s.other;
		int parity = (int) (step & 1);
		float maxDelta = 0;
		float maxAbs = 0;
		for (int f = 0; f < 6; f++) {
			s.faceDelta[f] = 0;
			s.faceAbs[f] = 0;
		}

		for (int y = 0; y < 16; y++) {
			int partner = (y & 1) == parity ? PY : -PY;
			for (int z = 0; z < 16; z++) {
				int c = padded(0, y, z);
				int i = y << 8 | z << 4;
				for (int x = 0; x < 16; x++, c++, i++) {
					float next = e[c];
					if (airlike[m[c] & 0xFF] && airlike[m[c + partner] & 0xFF]) {
						float difference = e[c + partner] - next;
						float excess = partner > 0 ? -difference : difference;
						if (excess > 0) {
							next += p.convection() * Math.min(1, excess / p.convectionFullAt()) * difference;
						}
					}

					if (Math.abs(next) < 1.0E-4F) {
						next = 0;
					}

					float delta = Math.abs(next - out[i]);
					float abs = Math.abs(next);
					out[i] = next;
					if (delta > maxDelta) {
						maxDelta = delta;
					}

					if (abs > maxAbs) {
						maxAbs = abs;
					}

					if (x == 0) {
						face(s, 0, delta, abs);
					} else if (x == 15) {
						face(s, 1, delta, abs);
					}

					if (y == 0) {
						face(s, 2, delta, abs);
					} else if (y == 15) {
						face(s, 3, delta, abs);
					}

					if (z == 0) {
						face(s, 4, delta, abs);
					} else if (z == 15) {
						face(s, 5, delta, abs);
					}
				}
			}
		}

		s.maxDelta = maxDelta;
		s.maxAbs = maxAbs;
	}

	private static void face(HeatSection s, int face, float delta, float abs) {
		if (delta > s.faceDelta[face]) {
			s.faceDelta[face] = delta;
		}

		if (abs > s.faceAbs[face]) {
			s.faceAbs[face] = abs;
		}
	}
}
