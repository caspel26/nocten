package dev.caspel.nocten.fabric;

/** Entry point for {@code ClientLevelMixin}: a block changed at (x, z), so the minimap reads that chunk again soon. */
public final class MapUpdates {
	private MapUpdates() {}

	public static void changed(int x, int z) { MapTerrain.blockChanged(x, z); }
}
