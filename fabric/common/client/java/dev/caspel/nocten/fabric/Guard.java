package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Crash guard. Every Nocten part that runs inside the game's own frame or tick (the HUD and each of its widgets, the
 * client tick, the screen skins called from mixins) catches its exceptions here instead of ending the session:
 * <ul>
 *   <li>the first failure of a part is logged once with its stack trace, later ones at most once per
 *       {@link #LOG_EVERY_MS} as a one-line count (no log spam at 60 frames a second);</li>
 *   <li>{@link #LIMIT} failures within {@link #WINDOW_MS} turn the part off for the rest of the session, and the game's
 *       own drawing comes back where Nocten replaced it (the vanilla hotbar, effect icons, held item name, inventory,
 *       container, chat and death screens); a single bad frame is forgiven;</li>
 *   <li>{@link #unwind} puts the pose stack back to the depth it had when the part started, so one throw does not
 *       leave the rest of the frame (chat, other mods) translated or scaled.</li>
 * </ul>
 * Nothing here allocates unless something failed. The game test injects failures through {@link #inject}.
 */
public final class Guard {
	private Guard() {}

	/** Parts. The HUD's widgets fail one at a time: a broken minimap never takes the hotbar with it. */
	public static final int HOTBAR = 0, LORE = 1, NEXUS = 2, GEAR = 3, STATUS = 4, EFFECTS = 5, MINIMAP = 6, COMPASS = 7,
		CLOCK = 8, BIOME = 9, PERFORMANCE = 10, MARKERS = 11, BORDERS = 12, TICK = 13, CONTAINER = 14, INVENTORY = 15,
		CHAT = 16, DEATH = 17, BACKDROP = 18, SHIFT = 19, SIGNALS = 20;
	private static final String[] NAMES = {"hotbar", "item lore", "Nexus", "equipment", "status rows", "status effects",
		"minimap", "compass", "clock", "biome title", "FPS and ping", "waypoint markers", "low-health border", "client tick",
		"container skin", "inventory layout", "chat style", "death screen", "backdrop", "Shift", "HUD signals"};
	static final int PARTS = NAMES.length;
	/** Failures within {@link #WINDOW_MS} that turn a part off for the session. */
	static final int LIMIT = 3;
	static final long WINDOW_MS = 10_000, LOG_EVERY_MS = 10_000;

	private static final boolean[] off = new boolean[PARTS];
	private static final long[][] recent = new long[PARTS][LIMIT];
	private static final int[] failures = new int[PARTS], unlogged = new int[PARTS];
	private static final long[] loggedAt = new long[PARTS];
	private static int injectPart = -1, injectLeft;
	private static org.slf4j.Logger log;

	/** True while the part runs (it has not failed too often this session). One array read. */
	public static boolean on(int part) { return !off[part]; }

	/** The part's name as logged ("minimap"), for tests and the notice. */
	public static String name(int part) { return NAMES[part]; }

	/** Test hook: the part id for a name, or -1. */
	public static int part(String name) {
		for (int i = 0; i < PARTS; i++) if (NAMES[i].equalsIgnoreCase(name)) return i;
		return -1;
	}

	/** Failures of the part so far this session (test hook). */
	public static int failures(int part) { return failures[part]; }

	/**
	 * Test hook: the next {@code times} checks of {@code part} ({@link #probe}) throw, as a broken item or mod would.
	 * {@code times} 0 stops an injection.
	 */
	public static void inject(int part, int times) { injectPart = times > 0 ? part : -1; injectLeft = times; }

	/** Test hook: every part on again, counts cleared. */
	public static void reset() {
		java.util.Arrays.fill(off, false);
		java.util.Arrays.fill(failures, 0);
		java.util.Arrays.fill(unlogged, 0);
		java.util.Arrays.fill(loggedAt, 0);
		for (long[] r : recent) java.util.Arrays.fill(r, 0);
		injectPart = -1;
		injectLeft = 0;
	}

	/** Called at the start of a guarded part: throws while the game test injects a failure there. */
	static void probe(int part) {
		if (injectPart != part || injectLeft <= 0) return;
		if (--injectLeft == 0) injectPart = -1;
		throw new IllegalStateException("Nocten test failure injected into the " + NAMES[part]);
	}

	/** Records a failure of {@code part}: logs it (rate-limited) and turns the part off after {@link #LIMIT} in a short time. */
	public static void fail(int part, Throwable e) {
		long now = System.currentTimeMillis();
		failures[part]++;
		long[] r = recent[part];
		System.arraycopy(r, 0, r, 1, LIMIT - 1);
		r[0] = now;
		boolean disable = !off[part] && failures[part] >= LIMIT && now - r[LIMIT - 1] <= WINDOW_MS;
		if (disable) off[part] = true;
		if (log == null) log = org.slf4j.LoggerFactory.getLogger("Nocten");
		if (failures[part] == 1) log.error("Nocten: the {} failed; the game goes on without it this time", NAMES[part], e);
		else if (disable || now - loggedAt[part] >= LOG_EVERY_MS) {
			log.warn("Nocten: the {} failed again ({} times so far{}): {}", NAMES[part], failures[part],
				unlogged[part] > 0 ? ", " + unlogged[part] + " not logged" : "", String.valueOf(e));
			unlogged[part] = 0;
		} else { unlogged[part]++; return; }
		loggedAt[part] = now;
		if (disable) log.error("Nocten: the {} failed {} times in {} s and is off until the game restarts (where Nocten "
			+ "replaced something of the game's, the game's own is back)", NAMES[part], LIMIT, WINDOW_MS / 1000);
	}

	// ---- the pose stack depth (JOML's Matrix3x2fStack keeps it in a protected field; read only, once per guarded part) ----
	private static java.lang.reflect.Field depthField;
	private static boolean depthTried;

	/** The pose stack's current depth, or -1 when it cannot be read. */
	static int depth(GuiGraphicsExtractor g) {
		if (!depthTried) {
			depthTried = true;
			try {
				var f = org.joml.Matrix3x2fStack.class.getDeclaredField("curr");
				f.setAccessible(true);
				depthField = f;
			} catch (ReflectiveOperationException | RuntimeException e) { depthField = null; }
		}
		if (depthField == null) return -1;
		try { return depthField.getInt(g.pose()); } catch (IllegalAccessException | RuntimeException e) { return -1; }
	}

	/** Pops the pose stack back to {@code depth} (from {@link #depth}) after a part threw half way. */
	static void unwind(GuiGraphicsExtractor g, int depth) {
		if (depth < 0) return;
		for (int i = 0; i < 64 && depth(g) > depth; i++) {
			try { g.pose().popMatrix(); } catch (RuntimeException e) { return; }
		}
	}
}
