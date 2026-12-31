package dev.caspel.nocten.core;

/**
 * Paints the minimap picture from the {@link MapCache}: an n x n RGBA image (ABGR ints, as an RGBA texture holds them
 * in memory) of the ground around a point, north up or turned with the view, cut to a circle or a rounded square by
 * a precomputed anti-aliased mask whose rim softens a little, so the terrain melts into the glass. Unknown columns
 * stay transparent. Nearest-block sampling with 16.16 fixed-point stepping: no allocation and no trigonometry per
 * pixel.
 */
public final class MapRaster {
	private MapRaster() {}

	/**
	 * The shape's coverage per pixel, 0..255: anti-aliased edge, and a rim (the outer 19%) that fades the terrain to
	 * 46% so the ring and the glass frame it. {@code square}: a rounded square with 20% corners.
	 */
	public static void mask(int n, boolean square, int[] out) {
		double c = n / 2.0, r = n / 2.0 - 0.5, corner = n * 0.2, rim = n * 0.095;
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				double x = i + 0.5 - c, y = j + 0.5 - c, d; // signed distance to the edge, negative inside
				if (square) {
					double qx = Math.abs(x) - (r - corner), qy = Math.abs(y) - (r - corner);
					double ox = Math.max(qx, 0), oy = Math.max(qy, 0);
					d = Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0) - corner;
				} else d = Math.sqrt(x * x + y * y) - r;
				double cover = Ease.clamp01(0.5 - d);
				double t = Ease.clamp01(-d / rim);
				double soft = 0.46 + 0.54 * t * t * (3 - 2 * t);
				out[j * n + i] = (int) Math.round(255 * cover * soft);
			}
		}
	}

	/**
	 * Paints the picture into {@code out} (n x n). The centre is the world point ({@code px}, {@code pz});
	 * {@code blocksPerPixel} sets the zoom; the map turns so that {@code yaw} faces up, unless {@code northUp}.
	 */
	public static void render(MapCache cache, int n, double px, double pz, double yaw, boolean northUp, double blocksPerPixel,
			int[] mask, int[] out) {
		double a = Math.toRadians(northUp ? 180 : yaw);
		double fx = -Math.sin(a), fz = Math.cos(a), rx = -Math.cos(a), rz = -Math.sin(a);
		double half = n / 2.0;
		long sx = Math.round(rx * blocksPerPixel * 65536), sz = Math.round(rz * blocksPerPixel * 65536);
		int[] rgb = cache.rgb;
		for (int j = 0; j < n; j++) {
			double my = j + 0.5 - half, mx0 = 0.5 - half;
			// world offset of this row's first pixel: (mx * r - my * f) * blocksPerPixel
			long wx = Math.round((px + (mx0 * rx - my * fx) * blocksPerPixel) * 65536);
			long wz = Math.round((pz + (mx0 * rz - my * fz) * blocksPerPixel) * 65536);
			int row = j * n;
			for (int i = 0; i < n; i++, wx += sx, wz += sz) {
				int m = mask[row + i];
				if (m == 0) { out[row + i] = 0; continue; }
				int bx = (int) (wx >> 16), bz = (int) (wz >> 16);
				int c = cache.holds(bx >> 4, bz >> 4) ? rgb[((bz & MapCache.MASK) << 8) | (bx & MapCache.MASK)] : 0;
				out[row + i] = c == 0 ? 0 : MapShade.abgr(c, m);
			}
		}
	}

	/** The smallest shift, in pixels, that makes the picture worth painting again (see {@link #needsRepaint}). */
	public static final double REPAINT_PX = 0.25;

	/**
	 * Whether the view moved far enough since the last picture to paint it again: the centre shifted, or the rim turned,
	 * by at least {@link #REPAINT_PX} of a pixel. Below that the nearest-block picture is the same to the eye, so a
	 * player walking at 144 fps costs a repaint and a texture upload every few frames instead of every frame.
	 * {@code dYaw} in degrees (any range; it is wrapped); {@code n} the picture's width in pixels.
	 */
	public static boolean needsRepaint(double dx, double dz, double dYaw, double blocksPerPixel, int n) {
		if (Double.isNaN(dx) || Double.isNaN(dz) || Double.isNaN(dYaw) || blocksPerPixel <= 0) return true;
		double moved = Math.max(Math.abs(dx), Math.abs(dz)) / blocksPerPixel;
		double turn = Math.abs(((dYaw % 360) + 540) % 360 - 180);
		double rim = Math.toRadians(turn) * n / 2.0; // how far the picture's edge travels, in pixels
		return moved >= REPAINT_PX || rim >= REPAINT_PX;
	}
}
