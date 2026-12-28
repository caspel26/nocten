package dev.caspel.nocten.core;

/**
 * Minimap and waypoint preferences of a HUD profile (Settings > HUD). {@code shown}: the minimap widget, top right.
 * {@code square}: a rounded square instead of a circle. {@code northUp}: north stays at the top instead of the map
 * turning with the view. {@code zoom}: 1, 2 or 4 (1 shows the most ground, see {@link MapMath#blocksPerGu}).
 * {@code worldMarkers}: waypoint diamonds floating in the world. {@code radar}: dots for mobs and players, off by
 * default because some servers forbid it.
 */
public record MapOptions(boolean shown, boolean square, boolean northUp, int zoom, boolean worldMarkers, boolean radar) {
	public static final MapOptions DEFAULT = new MapOptions(true, false, false, 2, true, false);
	/** The zoom steps, widest first. */
	public static final int[] ZOOMS = {1, 2, 4};

	public MapOptions {
		zoom = zoom == 1 || zoom == 4 ? zoom : 2;
	}

	/** Index of {@link #zoom} in {@link #ZOOMS}. */
	public int zoomIndex() { return zoom == 1 ? 0 : zoom == 2 ? 1 : 2; }

	/** The next zoom step, wrapping from 4x back to 1x (the zoom key). */
	public MapOptions nextZoom() { return withZoom(ZOOMS[(zoomIndex() + 1) % ZOOMS.length]); }

	public MapOptions withShown(boolean v) { return new MapOptions(v, square, northUp, zoom, worldMarkers, radar); }
	public MapOptions withSquare(boolean v) { return new MapOptions(shown, v, northUp, zoom, worldMarkers, radar); }
	public MapOptions withNorthUp(boolean v) { return new MapOptions(shown, square, v, zoom, worldMarkers, radar); }
	public MapOptions withZoom(int v) { return new MapOptions(shown, square, northUp, v, worldMarkers, radar); }
	public MapOptions withWorldMarkers(boolean v) { return new MapOptions(shown, square, northUp, zoom, v, radar); }
	public MapOptions withRadar(boolean v) { return new MapOptions(shown, square, northUp, zoom, worldMarkers, v); }
}
