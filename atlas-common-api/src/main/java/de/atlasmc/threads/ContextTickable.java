package de.atlasmc.threads;

public interface ContextTickable<T> {
	
	void tick(T value);

}
