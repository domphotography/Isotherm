package dev.hotcoldwhat.sim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interns materials to byte indices and precomputes, for every pair, the share of the temperature difference that a
 * cell gains from a neighbour in one step. Index 0 is always plain air.
 */
public final class MaterialTable {
	private static final int MAX = 256;
	private final SimParams params;
	private final List<Material> materials = new ArrayList<>();
	private final Map<Material, Integer> indices = new HashMap<>();
	/**
	 * sideShare[self << 8 | neighbour] is the conductance between the two divided by the capacity of self, for neighbours
	 * at the same height. Sources warm the air beside them less than the air above.
	 */
	final float[] sideShare = new float[MAX * MAX];
	/** The same for the neighbour above and below: warm air clings to a ceiling and gives it less heat than a floor. */
	final float[] upShare = new float[MAX * MAX];
	final float[] downShare = new float[MAX * MAX];
	final boolean[] airlike = new boolean[MAX];
	final boolean[] source = new boolean[MAX];

	public MaterialTable(SimParams params) {
		this.params = params;
		this.intern(Material.air());
	}

	public SimParams params() {
		return this.params;
	}

	public synchronized byte intern(Material material) {
		Integer known = this.indices.get(material);
		if (known != null) {
			return known.byteValue();
		}

		int index = this.materials.size();
		if (index >= MAX) {
			throw new IllegalStateException("Too many distinct thermal materials (max " + MAX + "); simplify balance.json");
		}

		this.materials.add(material);
		this.indices.put(material, index);
		this.airlike[index] = material.airlike();
		this.source[index] = material.isSource();
		for (int other = 0; other <= index; other++) {
			Material o = this.materials.get(other);
			float g = this.conductance(material, o);
			boolean ordinary = !material.isSource() && !o.isSource();
			float underO = ordinary && material.airlike() && !o.airlike() ? g * this.params.ceilingFactor() : g;
			float underMaterial = ordinary && o.airlike() && !material.airlike() ? g * this.params.ceilingFactor() : g;
			this.upShare[index << 8 | other] = underO / material.capacity();
			this.downShare[other << 8 | index] = underO / o.capacity();
			this.upShare[other << 8 | index] = underMaterial / o.capacity();
			this.downShare[index << 8 | other] = underMaterial / material.capacity();
			boolean sourceAndAir = material.isSource() && o.airlike() || material.airlike() && o.isSource();
			float side = sourceAndAir ? g * this.params.sourceSideways() : g;
			this.sideShare[index << 8 | other] = side / material.capacity();
			this.sideShare[other << 8 | index] = side / o.capacity();
		}

		return (byte) index;
	}

	public Material get(byte index) {
		return this.materials.get(index & 0xFF);
	}

	public boolean isSource(byte index) {
		return this.source[index & 0xFF];
	}

	public boolean isAirlike(byte index) {
		return this.airlike[index & 0xFF];
	}

	/** Heat moved per step and per degree of difference. Symmetric, so no heat is created between ordinary cells. */
	private float conductance(Material a, Material b) {
		if (a.isSource() && b.isSource()) {
			return 0;
		}

		if (a.airlike() && b.airlike()) {
			return this.params.airMixing();
		}

		float g;
		if (a.isSource() || b.isSource()) {
			Material source = a.isSource() ? a : b;
			Material other = a.isSource() ? b : a;
			g = other.airlike() ? source.power() :
					1 / (1 / (source.power() * this.params.sourceContact()) + halfResistance(other) * this.params.sourceCrust());
		} else if (a.airlike() || b.airlike()) {
			g = 1 / (1 / this.params.airToSolid() + halfResistance(a.airlike() ? b : a));
		} else {
			g = 1 / (halfResistance(a) + halfResistance(b));
		}

		if (a.airlike() || b.airlike()) {
			return Math.min(g, SimParams.MAX_AIR_SHARE);
		}

		float capacity = a.isSource() ? b.capacity() : b.isSource() ? a.capacity() : Math.min(a.capacity(), b.capacity());
		return Math.min(g, SimParams.MAX_SHARE * capacity);
	}

	private static float halfResistance(Material m) {
		return 0.5F / Math.max(m.conductivity(), 1.0E-5F);
	}
}
