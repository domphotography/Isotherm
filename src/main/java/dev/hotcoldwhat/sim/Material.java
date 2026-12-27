package dev.hotcoldwhat.sim;

/**
 * Thermal properties of one kind of cell. Instances are interned in a {@link MaterialTable}; sections store the
 * one-byte index only.
 *
 * @param name         for debugging and tests
 * @param conductivity how readily heat moves through the material (relative; copper = 0.5)
 * @param capacity     how much heat is needed to warm it by one degree (relative; air = 1)
 * @param airlike      true if air can flow through the cell
 * @param source       temperature in °C the cell is held at, or NaN for ordinary cells
 * @param power        for sources: how strongly the cell exchanges heat with whatever touches it
 */
public record Material(String name, float conductivity, float capacity, boolean airlike, float source, float power) {
	public static Material solid(String name, float conductivity, float capacity) {
		return new Material(name, conductivity, capacity, false, Float.NaN, 0);
	}

	public static Material air() {
		return new Material("air", 0, 1, true, Float.NaN, 0);
	}

	public static Material source(String name, float temperature, float power) {
		return new Material(name, 0, 1, false, temperature, power);
	}

	public boolean isSource() {
		return !Float.isNaN(this.source);
	}
}
