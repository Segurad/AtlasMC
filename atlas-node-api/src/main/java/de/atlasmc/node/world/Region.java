package de.atlasmc.node.world;

import org.joml.Vector3d;

import de.atlasmc.node.Location;
import de.atlasmc.util.OpenCloneable;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.UnsafeAPI;

/**
 * Represents a region between two locations
 */
public class Region implements OpenCloneable {
	
	protected final Vector3d min;
	protected final Vector3d max;

	/**
	 * Constructs a region between two locations
	 * 
	 * @param loc1 The region's location 1
	 * @param loc2 The region's location 2
	 */
	public Region(Vector3d loc1, Vector3d loc2) {
		this();
		this.max.set(Math.max(loc1.x, loc2.x), Math.max(loc1.y, loc2.y), Math.max(loc1.z, loc2.z));
		this.min.set(Math.min(loc1.x, loc2.x), Math.min(loc1.y, loc2.y), Math.min(loc1.z, loc2.z));
	}

	public Region(Location loc) {
		this();
		this.max.set(loc);
		this.min.set(loc);
	}
	
	public Region() {
		this.max = new Vector3d();
		this.min = new Vector3d();
	}
	
	public Region(Region region) {
		this.max = new Vector3d(region.max);
		this.min = new Vector3d(region.min);
	}

	@NotNull
	public Vector3d getMax() {
		return new Vector3d(max);
	}
	
	@UnsafeAPI
	@NotNull
	public Vector3d getMaxUnsafe() {
		return max;
	}
	
	@NotNull
	public Vector3d getMax(Vector3d vec) {
		return vec.set(max);
	}
	
	@UnsafeAPI
	@NotNull
	public Vector3d getMinUnsafe() {
		return min;
	}

	@NotNull
	public Vector3d getMin() {
		return new Vector3d(min);
	}
	
	@NotNull
	public Vector3d getMin(Vector3d vec) {
		return vec.set(min);
	}

	/**
	 * Returns true if the location is in this region
	 * 
	 * @param loc The location you want to check
	 * @return true if the location is in this region
	 */
	public boolean contains(Vector3d loc) {
		return contains(loc.x, loc.y, loc.z);
	}
	
	public boolean contains(double x, double y, double z) {
		return isIntersecting(getMinX(), getWidhtX(), x, 0) &&
				isIntersecting(getMinY(), getHeight(), y, 0) &&
				isIntersecting(getMinZ(), getWidhtZ(), z, 0);
	}

	public boolean isIntersecting(Region region) {
		return isIntersecting(getMinX(), getWidhtX(), region.getMinX(), region.getWidhtX()) &&
			   isIntersecting(getMinY(), getHeight(), region.getMinY(), region.getHeight()) &&
			   isIntersecting(getMinZ(), getWidhtZ(), region.getMinZ(), region.getWidhtZ());
	}

	protected final boolean isIntersecting(double l1, double w1, double l2, double w2) {
		// l muss der kleiner Punkt der Strecke auf der Achse sein!!!
		// l == Location auf der Achse
		// w == widthe der Strecke auf der Achse
		return ((l1 <= l2 + w2) && (l2 <= l1 + w1));
	}

	public double getWidhtX() {
		return max.x - min.x;
	}

	public double getHeight() {
		return max.y - min.y;
	}

	public double getWidhtZ() {
		return max.z - min.z;
	}

	public double getMaxX() {
		return max.x;
	}

	public double getMaxY() {
		return max.y;
	}

	public double getMaxZ() {
		return max.z;
	}

	public double getMinX() {
		return min.x;
	}

	public double getMinY() {
		return min.y;
	}

	public double getMinZ() {
		return min.z;
	}

	@NotNull
	public Region expand(Vector3d loc) {
		final double x = loc.x;
		final double y = loc.y;
		final double z = loc.z;
		max.set(Math.max(max.x, x), Math.max(max.y, y), Math.max(max.z, z));
		min.set(Math.min(min.x, x), Math.max(min.y, y), Math.max(min.z, z));
		return this;
	}

	@NotNull
	public Region expand(Region region) {
		max.set(Math.max(max.x, region.max.x), Math.max(max.y, region.max.y), Math.max(max.z, region.max.z));
		min.set(Math.min(min.x, region.min.x), Math.max(min.y, region.min.y), Math.max(min.z, region.min.z));
		return this;
	}

	public double getVolume() {
		return getWidhtX() * getHeight() * getWidhtZ();
	}

	@NotNull
	public Vector3d getCenter() {
		return getCenter(new Vector3d());
	}
	
	@NotNull
	public Vector3d getCenter(Vector3d vec) {
		return vec.set(min.x + getWidhtX() / 2, min.y + getHeight() / 2, min.z + getWidhtZ() / 2);
	}

	@Override
	public Region clone() {
		return new Region(this);
	}
}
