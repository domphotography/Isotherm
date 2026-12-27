package dev.hotcoldwhat.sim;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The sparse set of simulated sections of one level. Sections sleep once they settle, wake when a neighbour or block
 * changes, and appear only where heat actually spreads. A step is spread over several ticks within a time budget; if
 * the budget is too small the simulation slows down rather than the game.
 */
public final class HeatGrid {
	/** Connects the grid to the world. */
	public interface Terrain {
		/** Fills materials, sky exposure and source temperatures. Returns false if that part of the world is unavailable. */
		boolean load(HeatSection section);

		/** Whether a section is close enough to a player to be simulated. */
		boolean inRange(int x, int y, int z);

		default void added(HeatSection section) {
		}

		default void removed(HeatSection section) {
		}
	}

	private final Terrain terrain;
	private final MaterialTable table;
	private final HeatKernel kernel = new HeatKernel();
	private final Long2ObjectOpenHashMap<HeatSection> sections = new Long2ObjectOpenHashMap<>();
	private final List<HeatSection> queue = new ArrayList<>();
	private int queuePosition;
	private boolean stepping;
	private long step;

	public HeatGrid(Terrain terrain, MaterialTable table) {
		this.terrain = terrain;
		this.table = table;
	}

	public static long key(int x, int y, int z) {
		return (x & 0x3FFFFFL) << 42 | (z & 0x3FFFFFL) << 20 | y & 0xFFFFFL;
	}

	public @Nullable HeatSection get(int x, int y, int z) {
		return this.sections.get(key(x, y, z));
	}

	public Collection<HeatSection> sections() {
		return this.sections.values();
	}

	public int awakeCount() {
		int count = 0;
		for (HeatSection s : this.sections.values()) {
			if (s.isAwake()) {
				count++;
			}
		}

		return count;
	}

	public long stepCount() {
		return this.step;
	}

	public boolean isStepping() {
		return this.stepping;
	}

	/** Returns the section, creating and waking it if necessary; null if the terrain is not available. */
	public @Nullable HeatSection activate(int x, int y, int z) {
		HeatSection s = this.get(x, y, z);
		if (s == null) {
			s = new HeatSection(x, y, z);
			if (!this.terrain.load(s)) {
				return null;
			}

			this.add(s);
		}

		this.wake(s);
		return s;
	}

	/** Adds a section that was filled by the caller, for example from a save. */
	public void add(HeatSection s) {
		HeatSection old = this.sections.put(key(s.x, s.y, s.z), s);
		if (old != null) {
			this.unlink(old);
		}

		s.inRange = this.terrain.inRange(s.x, s.y, s.z);
		s.awake = true;
		for (int f = 0; f < 6; f++) {
			HeatSection n = this.get(s.x + HeatKernel.DX[f], s.y + HeatKernel.DY[f], s.z + HeatKernel.DZ[f]);
			s.neighbours[f] = n;
			if (n != null) {
				n.neighbours[f ^ 1] = s;
			}
		}

		this.terrain.added(s);
	}

	public void remove(HeatSection s) {
		if (this.sections.remove(key(s.x, s.y, s.z), s)) {
			this.unlink(s);
			this.terrain.removed(s);
		}
	}

	private void unlink(HeatSection s) {
		for (int f = 0; f < 6; f++) {
			HeatSection n = s.neighbours[f];
			if (n != null && n.neighbours[f ^ 1] == s) {
				n.neighbours[f ^ 1] = null;
			}

			s.neighbours[f] = null;
		}

		s.awake = false;
	}

	public void wake(HeatSection s) {
		s.awake = true;
		s.quietSteps = 0;
		s.resetWindow();
	}

	public void updateRanges() {
		for (HeatSection s : this.sections.values()) {
			s.inRange = this.terrain.inRange(s.x, s.y, s.z);
		}
	}

	/** Runs one complete step. */
	public void stepNow() {
		this.beginStep();
		while (this.stepping) {
			this.work(Long.MAX_VALUE, Integer.MAX_VALUE);
		}
	}

	public void beginStep() {
		if (this.stepping) {
			return;
		}

		this.queue.clear();
		for (HeatSection s : this.sections.values()) {
			if (s.isAwake()) {
				this.queue.add(s);
			}
		}

		this.queuePosition = 0;
		this.stepping = true;
	}

	/** Continues the current step until it is done, the quota is used up or the time budget is spent. */
	public void work(long budgetNanos, int quota) {
		if (!this.stepping) {
			return;
		}

		long start = System.nanoTime();
		int done = 0;
		while (this.queuePosition < this.queue.size()) {
			HeatSection s = this.queue.get(this.queuePosition++);
			if (s.awake) {
				this.kernel.step(s, this.table, this.step);
				s.steady = s.average(this.table.params().steadyDrift(), this.table.params().steadySteps());
				s.computed = true;
			}

			if (++done >= quota || System.nanoTime() - start > budgetNanos) {
				break;
			}
		}

		if (this.queuePosition >= this.queue.size()) {
			this.commit();
		}
	}

	public int queueSize() {
		return this.queue.size();
	}

	/** Whether a neighbour would create this section again right after it was removed. */
	private boolean fed(HeatSection s, float threshold) {
		for (int f = 0; f < 6; f++) {
			HeatSection n = s.neighbours[f];
			if (n != null && n.faceAbs[f ^ 1] > threshold * 0.9F) {
				return true;
			}
		}

		return false;
	}

	/** Whether what happens in s at face f should wake its sleeping neighbour n. */
	private static boolean disturbs(HeatSection s, int f, HeatSection n, SimParams p) {
		if (!n.steady) {
			return s.faceDelta[f] > p.settleDelta() * 2;
		}

		// Fluctuation is normal there; only a lasting change or a sudden large one counts.
		return s.windowClosed && s.faceDrift[f] || s.faceDelta[f] > 5;
	}

	private void commit() {
		for (HeatSection s : this.queue) {
			if (s.computed) {
				float[] swap = s.current;
				s.current = s.other;
				s.other = swap;
			}
		}

		SimParams p = this.table.params();
		for (HeatSection s : this.queue) {
			if (!s.computed) {
				continue;
			}

			s.computed = false;
			if (!s.awake) {
				continue;
			}

			for (int f = 0; f < 6; f++) {
				HeatSection n = s.neighbours[f];
				if (n == null) {
					if (s.faceAbs[f] > p.spreadThreshold()) {
						int nx = s.x + HeatKernel.DX[f];
						int ny = s.y + HeatKernel.DY[f];
						int nz = s.z + HeatKernel.DZ[f];
						if (this.terrain.inRange(nx, ny, nz)) {
							this.activate(nx, ny, nz);
						}
					}
				} else if (!n.awake && disturbs(s, f, n, p)) {
					this.wake(n);
				}
			}

			s.quietSteps = s.maxDelta >= p.settleDelta() ? 0 : s.quietSteps + 1;
			boolean settled = s.quietSteps >= p.settleSteps();
			if (settled || s.steady) {
				s.awake = false;
				s.resetWindow();
				s.steady = !settled;
				if (!s.hasSources && s.maxAbs < p.spreadThreshold() * 0.5F && !this.fed(s, p.spreadThreshold())) {
					this.remove(s);
				}
			}
		}

		this.queue.clear();
		this.stepping = false;
		this.step++;
	}
}
