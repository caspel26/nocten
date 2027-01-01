package dev.caspel.nocten.core;

/**
 * Minimap and waypoint preferences of a HUD profile (Settings > HUD). {@code shown}: the minimap widget, top right.
 * {@code square}: a rounded square instead of a circle. {@code northUp}: north stays at the top instead of the map
 * turning with the view. {@code zoom}: 1, 2 or 4 (1 shows the most ground, see {@link MapMath#blocksPerGu}).
 * {@code worldMarkers}: waypoint diamonds floating in the world. {@code radar}: dots for mobs and players, off by
 * default because some servers forbid it. {@code caves}: under a rock roof the map shows the cave around you instead
 * of the surface (on by default; a file written before it existed reads on).
 */
public record MapOptions(boolean shown, boolean square, boolean northUp, int zoom, boolean worldMarkers, boolean radar, boolean caves) {
	public static final MapOptions DEFAULT = new MapOptions(true, false, false, 2, true, false, true);
	/** The zoom steps, widest first. */
	public static final int[] ZOOMS = {1, 2, 4};

	public MapOptions {
		zoom = zoom == 1 || zoom == 4 ? zoom : 2;
	}

	/** Without the cave view switch (older callers): caves on. */
	public MapOptions(boolean shown, boolean square, boolean northUp, int zoom, boolean worldMarkers, boolean radar) {
		this(shown, square, northUp, zoom, worldMarkers, radar, true);
	}

	/** Index of {@link #zoom} in {@link #ZOOMS}. */
	public int zoomIndex() { return zoom == 1 ? 0 : zoom == 2 ? 1 : 2; }

	/** The next zoom step, wrapping from 4x back to 1x (the zoom key). */
	public MapOptions nextZoom() { return withZoom(ZOOMS[(zoomIndex() + 1) % ZOOMS.length]); }

	public MapOptions withShown(boolean v) { return new MapOptions(v, square, northUp, zoom, worldMarkers, radar, caves); }
	public MapOptions withSquare(boolean v) { return new MapOptions(shown, v, northUp, zoom, worldMarkers, radar, caves); }
	public MapOptions withNorthUp(boolean v) { return new MapOptions(shown, square, v, zoom, worldMarkers, radar, caves); }
	public MapOptions withZoom(int v) { return new MapOptions(shown, square, northUp, v, worldMarkers, radar, caves); }
	public MapOptions withWorldMarkers(boolean v) { return new MapOptions(shown, square, northUp, zoom, v, radar, caves); }
	public MapOptions withCaves(boolean v) { return new MapOptions(shown, square, northUp, zoom, worldMarkers, radar, v); }
	public MapOptions withRadar(boolean v) { return new MapOptions(shown, square, northUp, zoom, worldMarkers, v, caves); }
}
