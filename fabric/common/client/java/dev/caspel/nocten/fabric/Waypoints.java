package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.MapMath;
import dev.caspel.nocten.core.Waypoint;
import dev.caspel.nocten.core.WaypointStore;
import dev.caspel.nocten.core.WorldKey;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The client side of waypoints: the store (core {@link WaypointStore}, config/nocten-waypoints.properties, local only,
 * never sent anywhere), the world the player is in ({@link WorldKey}), new waypoints from the key, the automatic
 * Death waypoint, and the nearest visible waypoints of this world and dimension for the minimap, the compass and the
 * world (gathered once per frame into fixed arrays, so drawing them allocates nothing).
 */
public final class Waypoints {
	private Waypoints() {}

	private static Path FILE() { return NoctenClient.loader().getConfigDir().resolve("nocten-waypoints.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static WaypointStore store;
	private static String world = "", error;
	private static Object level;

	static WaypointStore store() {
		if (store == null) {
			WaypointStore.Loaded l = WaypointStore.load(FILE());
			store = l.store();
			error = store.readOnly() ? "Waypoints could not be read safely; the file is left untouched and changes are not saved."
				: l.backup() != null ? "Waypoints could not be read; the old file was kept as " + l.backup().getFileName()
				: l.skipped() > 0 ? l.skipped() + (l.skipped() == 1 ? " damaged waypoint was skipped." : " damaged waypoints were skipped.") : null;
		}
		return store;
	}

	/** A problem reading or writing the file, shown in the Waypoints screen, or null. */
	static String error() { return error; }

	static void save() {
		try { store().save(FILE()); error = null; }
		catch (IOException e) { error = "Could not save waypoints: " + e.getMessage(); }
	}

	/** The key of the world the player is in (recomputed when the level changes). */
	public static String world() { return world; }

	/** Client tick (both loaders): follows world and dimension changes. */
	static void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			world = mc.level == null ? "" : key(mc);
			MapTerrain.reset();
		}
	}

	private static String key(Minecraft mc) {
		try {
			if (mc.getSingleplayerServer() != null) {
				Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
				return WorldKey.local(root.getFileName() == null ? "world" : root.getFileName().toString());
			}
			if (mc.getCurrentServer() != null) return WorldKey.server(mc.getCurrentServer().ip);
		} catch (RuntimeException ignored) { /* fall through */ }
		return WorldKey.server(null);
	}

	/** The dimension id of a level ("minecraft:overworld"); cached, no allocation. */
	static String dimension(Level lv) { return HudSignals.dimension(lv); }

	static String dimensionName(String id) {
		return switch (id) {
			case "minecraft:overworld" -> "Overworld";
			case "minecraft:the_nether" -> "Nether";
			case "minecraft:the_end" -> "End";
			default -> { int c = id.indexOf(':'); String s = c < 0 ? id : id.substring(c + 1); yield SettingsScreen.cap(s.replace('_', ' ')); }
		};
	}

	// ---- making waypoints ----
	/** The key (B): a waypoint at the player's feet, named and coloured in a tiny prompt. */
	static void create(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;
		HudBridge.show(mc, new WaypointPrompt(mc.player.blockPosition().getX(), mc.player.blockPosition().getY(), mc.player.blockPosition().getZ(),
			dimension(mc.level), world, store().nextName(world), store().nextColour(world)));
	}

	/** Saves a new waypoint. Returns false when the store is full. */
	static boolean add(Waypoint w) {
		if (!store().add(w)) return false;
		save();
		return true;
	}

	/** On death (HudSignals): the world's Death waypoint moves to where the player died, and is saved. */
	static void died(Player p, Level lv) {
		if (world.isEmpty()) return;
		if (store().death(world, dimension(lv), p.getBlockX(), p.getBlockY(), p.getBlockZ()) >= 0) save();
	}

	// ---- the nearest visible waypoints here, gathered once per frame ----
	static final int MAX = 16;
	static final Waypoint[] near = new Waypoint[MAX];
	static final double[] nearDist = new double[MAX];
	static int nearCount;
	/** This world has a Death waypoint (then the session-only death marker is not drawn as well). */
	static boolean deathHere;
	private static long gathered = -1;

	/** Gathers up to {@link #MAX} nearest visible waypoints of this world and dimension (once per frame). */
	static void gather(Player p, Level lv, long frame) {
		if (frame == gathered) return;
		gathered = frame;
		nearCount = 0;
		deathHere = false;
		String dim = dimension(lv);
		double px = p.getX(), py = p.getY(), pz = p.getZ();
		WaypointStore s = store();
		for (int k = 0, n = s.size(); k < n; k++) {
			Waypoint w = s.get(k);
			if (w.death() && w.world().equals(world)) deathHere = true;
			if (!w.visible() || !w.world().equals(world) || !w.dimension().equals(dim)) continue;
			double d = w.distance(px, py, pz);
			if (nearCount < MAX) { near[nearCount] = w; nearDist[nearCount++] = d; continue; }
			int far = 0;
			for (int i = 1; i < MAX; i++) if (nearDist[i] > nearDist[far]) far = i;
			if (d < nearDist[far]) { near[far] = w; nearDist[far] = d; }
		}
	}

	/** Test hook and docs/status.md: what the minimap scanner and painter cost so far, then the counters restart. */
	public static String mapStats() {
		String s = String.format(java.util.Locale.ROOT, "scan %.3f ms/frame over %d frames, %.2f us/column (%d columns); paint %.3f ms per picture (%d pictures, upload included)",
			MapTerrain.scanFrames == 0 ? 0 : MapTerrain.scanNanos / 1e6 / MapTerrain.scanFrames, MapTerrain.scanFrames,
			MapTerrain.scanColumns == 0 ? 0 : MapTerrain.scanNanos / 1e3 / MapTerrain.scanColumns, MapTerrain.scanColumns,
			MapTerrain.rasters == 0 ? 0 : MapTerrain.rasterNanos / 1e6 / MapTerrain.rasters, MapTerrain.rasters);
		MapTerrain.scanNanos = MapTerrain.scanColumns = MapTerrain.scanFrames = MapTerrain.rasterNanos = MapTerrain.rasters = 0;
		return s;
	}

	/** Test hook: how many block columns around the player the minimap knows, of the (2 x radius) square. */
	public static int knownColumns(int x, int z, int radius) {
		int n = 0;
		for (int dx = -radius; dx < radius; dx++) for (int dz = -radius; dz < radius; dz++) if (MapTerrain.cache.colour(x + dx, z + dz) != 0) n++;
		return n;
	}

	/** Test hook: the minimap is showing the cave around the player (deep under a roof) instead of the surface. */
	public static boolean underground() { return MapTerrain.cave(); }

	/** Test hook: true when the minimap had to fall back to filled cells (no GPU texture). */
	public static boolean mapFallback() { return MapTerrain.failed(); }

	/** Test hook: this world has a stored Death waypoint. */
	public static boolean deathStored() {
		for (Waypoint w : store().all()) if (w.death() && w.world().equals(world)) return true;
		return false;
	}

	/** Test hooks. */
	public static int count() { return store().inWorld(world).size(); }
	public static Waypoint last() { var l = store().inWorld(world); return l.isEmpty() ? null : store().get(l.get(l.size() - 1)); }
	public static void clearWorldForTest() {
		var l = store().inWorld(world);
		for (int i = l.size() - 1; i >= 0; i--) store().remove(l.get(i));
		save();
	}
	public static void addForTest(String name, int x, int y, int z, String dimension, int colour) {
		add(new Waypoint(world, dimension, x, y, z, colour, true, false, name));
	}

	/** Coordinates of the other side of a Nether portal, for the hint under the minimap and in the list. */
	static String otherSide(String dim, int x, int z) {
		// spaced like the coordinates everywhere else (no comma)
		if ("minecraft:the_nether".equals(dim)) return "Overworld " + MapMath.toOverworld(x) + "  " + MapMath.toOverworld(z);
		if ("minecraft:overworld".equals(dim)) return "Nether " + MapMath.toNether(x) + "  " + MapMath.toNether(z);
		return null;
	}
}
