package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.caspel.nocten.core.CaveMode;
import dev.caspel.nocten.core.MapCache;
import dev.caspel.nocten.core.MapRaster;
import dev.caspel.nocten.core.MapShade;
import dev.caspel.nocten.core.SpiralScan;
import java.nio.IntBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.lwjgl.system.MemoryUtil;

/**
 * The minimap's ground: what the client has already loaded, never anything else. Every frame the minimap is shown,
 * a few block columns are read from the loaded chunks (nearest chunks first, in a spiral, see core {@link SpiralScan})
 * within a time budget of {@link #BUDGET_NS}, and remembered in core {@link MapCache}: the top block's map colour
 * (biome-tinted for grass, leaves and water), soft relief from the neighbours' heights, water darkened by its depth.
 * A chunk is looked at again after a few seconds, or as soon as a block in it changes ({@code ClientLevelMixin}).
 * In dimensions with a ceiling (the Nether) each column is read downward from just above the player's feet, so the
 * map shows the floor you walk on, not the bedrock roof.
 *
 * <p>The picture is painted on the CPU (core {@link MapRaster}, about 0.15 ms for 204 x 204 pixels) only when the
 * view, the zoom or the remembered ground changed, and uploaded to one small GPU texture created once per size. It is
 * drawn with the same texture-view blit the sharp-world copy uses ({@link HudBridge#blitView}); the upload is the
 * only call that differs between 26.3 and 26.4 ({@link HudBridge#upload}). Nothing here allocates per frame.
 */
final class MapTerrain {
	private MapTerrain() {}

	/** Time the scanner may spend per frame. */
	static final long BUDGET_NS = 300_000;
	/** A scanned chunk is looked at again after this long (shorter under a ceiling, where the player's height matters). */
	static final long STALE_MS = 15000, STALE_CEILING_MS = 2500; // block changes mark their chunk at once (ClientLevelMixin): the pass is a safety net
	static final int CAVE_DEPTH = 6; // the cave view shows the floor from the feet down this far
	static final int RADIUS = 7; // 15 chunks across: fits the 16-chunk cache window, so no chunk evicts another

	static final MapCache cache = new MapCache();
	private static final SpiralScan spiral = new SpiralScan(RADIUS);
	private static final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private static ClientLevel level;
	private static int centreX = Integer.MIN_VALUE, centreZ, chunkX, chunkZ, column = -1, ceilingY;
	private static LevelChunk chunk;
	private static long staleBefore;
	private static final CaveMode caveMode = new CaveMode();
	private static boolean cave, theEnd;

	/** True while the player is deep underground in a dimension without a ceiling: the map shows the cave, not the surface. */
	static boolean cave() { return cave; }

	// ---- measurements (docs/status.md, and the game test's log) ----
	static long scanNanos, scanColumns, scanFrames, rasterNanos, rasters;

	/** Lets go of the world (disconnect): the old level, with its chunks and entities, must not stay reachable from the title screen. */
	static void release() {
		reset();
		level = null;
	}

	/** Forgets the ground (another world, another dimension). */
	static void reset() {
		cache.clear();
		spiral.reset();
		column = -1;
		chunk = null;
		centreX = Integer.MIN_VALUE;
		caveMode.reset();
		cave = false;
	}

	/** Reads a few more columns, within the frame's budget. */
	static void scan(Minecraft mc, Player p, long nowMs, boolean caves) {
		ClientLevel lv = mc.level;
		if (lv == null) return;
		if (lv != level) { level = lv; reset(); }
		long t0 = System.nanoTime(), deadline = t0 + BUDGET_NS;
		int feet = (int) Math.floor(p.getY());
		boolean natural = lv.dimensionType().hasCeiling();
		theEnd = lv.dimension() == Level.END;
		if (!caves && cave) { // Settings > Map > Cave view turned off while underground: back to the surface
			cave = false; caveMode.reset(); cache.clear(); spiral.reset(); column = -1; chunk = null; staleBefore = nowMs;
		}
		if (caves && !natural && !theEnd && lv.dimensionType().hasSkyLight()) {
			// Overworld-like: under rock (what is directly above the head, not the surface height) and without sky light
			// the map shows the cave around you. The End has no sky light and no roof: never a cave there.
			int bx = (int) Math.floor(p.getX()), bz = (int) Math.floor(p.getZ());
			int top = Math.min(lv.getMaxY(), feet + 2 + CaveMode.SCAN), solid = 0;
			for (int y = feet + 2; y <= top; y++) if (lv.getBlockState(pos.set(bx, y, bz)).getLightDampening() >= 15) solid++;
			boolean now = caveMode.update(solid, lv.getBrightness(LightLayer.SKY, pos.set(bx, feet + 1, bz)));
			if (now != cave) { cave = now; cache.clear(); spiral.reset(); column = -1; chunk = null; ceilingY = feet; staleBefore = nowMs; }
		}
		boolean ceiling = natural || cave;
		if (ceiling && Math.abs(feet - ceilingY) > (cave ? 3 : 5)) { ceilingY = feet; staleBefore = nowMs; spiral.reset(); column = -1; }
		int pcx = (int) Math.floor(p.getX()) >> 4, pcz = (int) Math.floor(p.getZ()) >> 4;
		if (pcx != centreX || pcz != centreZ) { centreX = pcx; centreZ = pcz; spiral.reset(); }
		long stale = ceiling ? STALE_CEILING_MS : STALE_MS;
		int checks = 0, done = 0;
		while (System.nanoTime() < deadline) {
			if (column < 0) {
				if (checks++ >= spiral.size()) break; // everything in reach is fresh
				int i = spiral.next();
				int cx = centreX + spiral.dx(i), cz = centreZ + spiral.dz(i);
				if (!lv.hasChunk(cx, cz)) continue;
				long at = cache.scannedAt(cx, cz);
				if (at > 0 && at >= staleBefore && nowMs - at < stale) continue;
				cache.claim(cx, cz);
				chunkX = cx;
				chunkZ = cz;
				chunk = lv.getChunk(cx, cz);
				column = 0;
			}
			int end = Math.min(256, column + 16);
			for (; column < end; column++) column(lv, chunk, (chunkX << 4) + (column & 15), (chunkZ << 4) + (column >> 4), ceiling, ceilingY + 2);
			done += 16;
			if (column >= 256) { cache.markScanned(chunkX, chunkZ, nowMs); column = -1; chunk = null; }
		}
		scanNanos += System.nanoTime() - t0;
		scanColumns += done;
		scanFrames++;
	}

	/** A block changed at (x, z): its chunk is read again soon. */
	static void blockChanged(int x, int z) { cache.markDirty(x >> 4, z >> 4); }

	private static int biomeKey = Integer.MIN_VALUE, grass, foliage, water;

	/** One column: the first block with a map colour, from the surface (or under a ceiling, from the player's height). */
	private static void column(ClientLevel lv, LevelChunk ch, int x, int z, boolean ceiling, int fromY) {
		int minY = lv.getMinY();
		int y;
		if (!ceiling) y = ch.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15); // the top block (ChunkAccess already subtracts 1)
		else {
			// under a ceiling: the floor of the space the player is in. Where the rock is solid at head and feet height
			// (the walls around a tunnel or a room), the wall itself is shown, darkened, rather than a cave far below.
			int head = Math.min(fromY - 1, minY + lv.dimensionType().logicalHeight() - 1);
			BlockState h = ch.getBlockState(pos.set(x, head, z));
			if (!h.isAir() && !ch.getBlockState(pos.set(x, head - 1, z)).isAir()) {
				MapColor wc = h.getMapColor(lv, pos.set(x, head, z));
				cache.put(x, z, 0xFF000000 | MapShade.caveWall(wc.col), head + 8);
				return;
			}
			y = head;
			int steps = 0;
			// the cave view is a slice around the feet: a drop deeper than six blocks is a dark pit, not the floor far below
			int limit = cave ? Math.max(minY, fromY - 2 - CAVE_DEPTH) : minY;
			while (y > limit && ch.getBlockState(pos.set(x, y, z)).isAir() && steps++ < 40) y--;
			if (cave && y <= limit && ch.getBlockState(pos.set(x, y, z)).isAir()) { cache.put(x, z, 0xFF07080E, limit); return; }
		}
		BlockState st = null;
		MapColor mc = MapColor.NONE;
		for (int steps = 0; y >= minY && steps < 48; y--, steps++) {
			st = ch.getBlockState(pos.set(x, y, z));
			mc = st.getMapColor(lv, pos);
			if (mc != MapColor.NONE) break;
		}
		if (mc == MapColor.NONE || st == null) {
			// nothing below: the End's void is drawn as deep violet so the islands have an edge; elsewhere it stays empty
			cache.put(x, z, theEnd ? 0xFF0A0614 : 0, minY);
			return;
		}
		int rgb;
		if (mc == MapColor.WATER || st.is(Blocks.WATER)) {
			int depth = 1;
			for (int yy = y - 1; yy > minY && depth < 14; yy--, depth++) if (ch.getBlockState(pos.set(x, yy, z)).getFluidState().isEmpty()) break;
			biome(lv, x, y, z);
			rgb = MapShade.water(water, depth);
			if (cave) rgb = MapShade.mix(rgb, 0x2F8CFF, 0.35); // water in the dark reads clearly blue
			rgb = MapShade.tone(rgb);
			cache.put(x, z, 0xFF000000 | rgb, y);
			return;
		}
		if (st.is(Blocks.LAVA)) rgb = 0xE86A1E;
		else if (mc == MapColor.GRASS) { biome(lv, x, y, z); rgb = grass; }
		else if (mc == MapColor.PLANT) { biome(lv, x, y, z); rgb = MapShade.scale(foliage, 0.72); } // leaves read darker than grass, so trees stand out
		else rgb = mc.col;
		if (cave && st.is(Blocks.LAVA)) { cache.put(x, z, 0xFF000000 | 0xFF7A1C, y); return; } // glows: bright, no relief or height tint
		rgb = MapShade.grain(MapShade.relief4(rgb, y, cache.height(x, z - 1, y), cache.height(x, z + 1, y),
			cache.height(x - 1, z, y), cache.height(x + 1, z, y)), x, z);
		if (theEnd) rgb = endEdge(x, z, y, rgb);
		if (cave) rgb = MapShade.caveFloor(rgb, y + 1 - ceilingY);
		rgb = MapShade.tone(rgb);
		cache.put(x, z, 0xFF000000 | rgb, y);
	}

	/** The End: a rim of lighter stone on island columns that touch the void, so the edge reads. */
	private static int endEdge(int x, int z, int y, int rgb) {
		int minY = level.getMinY();
		int v = 0;
		if (cache.colour(x, z - 1) != 0 && cache.height(x, z - 1, y) <= minY) v++;
		if (cache.colour(x, z + 1) != 0 && cache.height(x, z + 1, y) <= minY) v++;
		if (cache.colour(x - 1, z) != 0 && cache.height(x - 1, z, y) <= minY) v++;
		if (cache.colour(x + 1, z) != 0 && cache.height(x + 1, z, y) <= minY) v++;
		return v == 0 ? rgb : MapShade.mix(rgb, 0xD9CDF5, 0.18 + 0.05 * v);
	}

	/** The biome's grass, foliage and water colours, read once per 4 x 4 cell (the game's biome resolution). */
	private static void biome(ClientLevel lv, int x, int y, int z) {
		int key = ((x >> 2) * 31) ^ (z >> 2) * 131 ^ ((y >> 4) << 20);
		if (key == biomeKey) return;
		biomeKey = key;
		Biome b = lv.getBiome(pos.set(x, y, z)).value();
		grass = b.getGrassColor(x + 0.5, z + 0.5) & 0xFFFFFF;
		foliage = b.getFoliageColor() & 0xFFFFFF;
		water = b.getWaterColor() & 0xFFFFFF;
	}

	// ---- the picture ----
	private static int n;
	private static boolean maskSquare;
	private static int[] pixels, mask;
	private static NativeImage image;
	private static IntBuffer imageInts;
	private static GpuTexture texture;
	private static GpuTextureView view;
	private static GpuSampler sampler;
	private static double lastX = Double.NaN, lastZ, lastYaw, lastBpp;
	private static boolean lastNorth;
	private static int lastVersion = -1;
	private static long paintedFrame = -1;
	private static boolean failed;
	private static long failedAt;
	private static int retries;

	/** True once the GPU texture could not be made (then the map draws a coarse grid of filled quads instead). */
	static boolean failed() { return failed; }

	/**
	 * Paints (when something changed) and draws the picture into the gu square at ({@code x}, {@code y}), {@code size}
	 * gu wide, in the current pose (which is scaled to gu). {@code pixelsPerGu}: physical pixels per gu, so the picture
	 * is painted at the screen's own density (at most 288 pixels across).
	 */
	static void draw(GuiGraphicsExtractor g, float x, float y, float size, double pixelsPerGu, double px, double pz, double yaw,
			boolean northUp, boolean square, double blocksPerGu, int tint, long frame) {
		int want = Math.clamp((int) Math.round(size * pixelsPerGu), 48, 288);
		if (failed && retries < 3 && System.currentTimeMillis() - failedAt > 10_000) { failed = false; retries++; close(); } // a transient GPU error must not cost the texture for the whole session
		if (!failed && !ensure(want, square)) { failed = true; failedAt = System.currentTimeMillis(); }
		if (failed) { grid(g, x, y, size, px, pz, yaw, northUp, square, blocksPerGu, tint); return; }
		if (northUp) yaw = 180; // only the player arrow turns
		double bpp = blocksPerGu * size / n;
		// the camera moves a little every frame while walking or turning: repaint (and upload) only once the picture would
		// shift by a quarter pixel, or when the zoom, the orientation or the remembered ground changed
		boolean changed = bpp != lastBpp || northUp != lastNorth || cache.version() != lastVersion
			|| MapRaster.needsRepaint(px - lastX, pz - lastZ, yaw - lastYaw, bpp, n);
		if (changed && frame != paintedFrame) {
			long t0 = System.nanoTime();
			MapRaster.render(cache, n, px, pz, yaw, northUp, bpp, mask, pixels);
			imageInts.put(0, pixels, 0, n * n);
			try { HudBridge.upload(image, texture); }
			catch (RuntimeException e) { failed = true; failedAt = System.currentTimeMillis(); return; }
			rasterNanos += System.nanoTime() - t0;
			rasters++;
			lastX = px; lastZ = pz; lastYaw = yaw; lastBpp = bpp; lastNorth = northUp; lastVersion = cache.version();
			paintedFrame = frame;
		}
		int col = Fx.apply(tint);
		if ((col >>> 24) == 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / n, size / n);
		HudBridge.blitView(g, view, sampler, 0, 0, n, n, 0, 1, 0, 1, col);
		g.pose().popMatrix();
	}

	/** Makes the image, mask and texture for {@code size} pixels across. Returns false when the GPU texture failed. */
	private static boolean ensure(int size, boolean square) {
		if (size == n && texture != null) {
			if (square != maskSquare) { MapRaster.mask(n, square, mask); maskSquare = square; lastX = Double.NaN; }
			return true;
		}
		try {
			close();
			n = size;
			pixels = new int[n * n];
			mask = new int[n * n];
			MapRaster.mask(n, square, mask);
			maskSquare = square;
			image = new NativeImage(n, n, false);
			imageInts = MemoryUtil.memIntBuffer(image.getPointer(), n * n);
			var device = RenderSystem.getDevice();
			texture = device.createTexture(() -> "nocten_minimap", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
				GpuFormat.RGBA8_UNORM, n, n, 1, 1);
			view = device.createTextureView(texture);
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
			lastX = Double.NaN;
			return true;
		} catch (RuntimeException | LinkageError e) {
			close();
			return false;
		}
	}

	private static void close() {
		if (view != null) view.close();
		if (texture != null) texture.close();
		if (image != null) image.close();
		view = null;
		texture = null;
		image = null;
		imageInts = null;
		n = 0;
	}

	/**
	 * Fallback when a GPU texture cannot be made: the ground as a 48 x 48 grid of filled cells (coarser, but the same
	 * colours and the same shape). Not used on 26.3 or 26.4, where the texture works.
	 */
	private static void grid(GuiGraphicsExtractor g, float x, float y, float size, double px, double pz, double yaw, boolean northUp,
			boolean square, double blocksPerGu, int tint) {
		int cells = 48;
		float cell = size / cells;
		double a = Math.toRadians(northUp ? 180 : yaw);
		double fx = -Math.sin(a), fz = Math.cos(a), rx = -Math.cos(a), rz = -Math.sin(a);
		double r = cells / 2.0;
		for (int j = 0; j < cells; j++) {
			for (int i = 0; i < cells; i++) {
				double mx = i + 0.5 - r, my = j + 0.5 - r;
				if (!square && mx * mx + my * my > r * r) continue;
				double k = blocksPerGu * cell;
				int bx = (int) Math.floor(px + (mx * rx - my * fx) * k), bz = (int) Math.floor(pz + (mx * rz - my * fz) * k);
				int c = cache.colour(bx, bz);
				if (c != 0) Ui.rect(g, x + i * cell, y + j * cell, cell + 0.05f, cell + 0.05f, Ui.alpha((tint >>> 24) / 255f, c));
			}
		}
	}
}
