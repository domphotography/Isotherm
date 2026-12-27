package dev.hotcoldwhat.sim;

import dev.hotcoldwhat.Balance;
import java.util.HashMap;
import java.util.Map;

/** A small test world: air at ambient everywhere except for the cells that were set. */
final class Box implements HeatGrid.Terrain {
	static final Material STONE = Material.solid("stone", 0.016F, 2.6F);
	static final Material WOOL = Material.solid("wool", 0.0012F, 1);
	static final Material COPPER = Material.solid("copper", 0.5F, 2.5F);
	static final Material WOOD = Material.solid("wood", 0.004F, 1.6F);
	static final Material LAVA = Material.source("lava", 1100, 0.05F);
	static final Material CAMPFIRE = Material.source("campfire", 600, 0.02F);
	static final Material AIR = Material.air();

	final MaterialTable table = new MaterialTable(Balance.defaults().sim);
	final HeatGrid grid = new HeatGrid(this, this.table);
	private final Map<Long, Material> cells = new HashMap<>();
	/** From this height up the air is open to the sky. */
	int skyFrom = Integer.MAX_VALUE;
	int range = 4;

	Box set(int x, int y, int z, Material m) {
		this.cells.put(HeatGrid.key(x, y, z), m);
		return this;
	}

	Material at(int x, int y, int z) {
		return this.cells.getOrDefault(HeatGrid.key(x, y, z), AIR);
	}

	/** Hollow box; bounds are those of the walls. */
	Box room(int x0, int y0, int z0, int x1, int y1, int z1, Material wall) {
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					if (x == x0 || x == x1 || y == y0 || y == y1 || z == z0 || z == z1) {
						this.set(x, y, z, wall);
					}
				}
			}
		}

		return this;
	}

	Box start() {
		for (Map.Entry<Long, Material> e : this.cells.entrySet()) {
			if (e.getValue().isSource()) {
				long k = e.getKey();
				this.grid.activate((int) (k >> 42) >> 4, (int) (k << 44 >> 44) >> 4, (int) (k << 22 >> 42) >> 4);
			}
		}

		return this;
	}

	Box run(double seconds) {
		for (int i = 0; i < seconds * 5; i++) {
			this.grid.stepNow();
		}

		return this;
	}

	float temp(int x, int y, int z) {
		HeatSection s = this.grid.get(x >> 4, y >> 4, z >> 4);
		return s == null ? 0 : s.get(HeatSection.index(x, y, z));
	}

	/** Mean over the air of one layer. */
	float layer(int x0, int x1, int y, int z0, int z1) {
		float sum = 0;
		int n = 0;
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (this.at(x, y, z).airlike()) {
					sum += this.temp(x, y, z);
					n++;
				}
			}
		}

		return sum / n;
	}

	@Override
	public boolean load(HeatSection s) {
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					Material m = this.at((s.x << 4) + x, (s.y << 4) + y, (s.z << 4) + z);
					int i = HeatSection.index(x, y, z);
					s.material[i] = this.table.intern(m);
					if (m.isSource()) {
						s.set(i, m.source());
						s.hasSources = true;
					}

					s.skyFrom[z << 4 | x] = (int) Math.clamp((long) this.skyFrom - (s.y << 4), 0, 16);
				}
			}
		}

		return true;
	}

	@Override
	public boolean inRange(int x, int y, int z) {
		return Math.abs(x) <= this.range && Math.abs(y) <= this.range && Math.abs(z) <= this.range;
	}
}
