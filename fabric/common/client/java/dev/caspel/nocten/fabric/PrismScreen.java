package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.caspel.nocten.core.PrismMix;
import dev.caspel.nocten.core.PrismMix.Kind;
import dev.caspel.nocten.core.PrismStore;
import dev.caspel.nocten.core.Themes;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * Prism as in ui/07-prism.png: the packs in use as columns (the game on the left, the server pack, locked, on the
 * right), one row per kind of asset, and the pack you see for each kind on the right. The choice is a Prism mix (core
 * {@link PrismMix}), applied by {@link PrismRuntime} on the client's resource reload: the player's pack list and
 * options.txt are never edited.
 *
 * <p>Three states are kept apart (audit #31): pointing at a diamond is a <b>preview</b> (labelled so); clicking edits
 * a <b>draft</b> ("3 changes pending", Undo, Discard); only <b>Apply and reload</b> saves it and reloads, and the mix
 * counts as applied once that reload succeeded (#05). A failed reload keeps the previous mix and offers Retry, Restore
 * previous and Details. Leaving with pending changes asks first.
 *
 * <p>Markers (audit #29): no marker where a pack has nothing of a kind; a 5-gu hollow diamond where it has; the 8-gu
 * thread diamond with a white outline for the pack you see; a 12-gu selection ring around the keyboard focus. A legend
 * and tooltips explain them. Columns keep at least 62 gu and scroll sideways; packs not in use live in a searchable
 * drawer with icon, resolution, compatibility and source, and a link to the resource packs folder (#30).
 */
public final class PrismScreen extends Canvas {
	/** Text size of ui/07 and ui/09, measured on the references (about 7.8 gu cap-to-descender). */
	private static final float T = Ui.SMALL;
	private static final Kind[] KINDS = Kind.values();
	/** Mini previews per row (ui/07): real textures from the pack that supplies the row. */
	private static final String[][] THUMBS = {{"textures/block/grass_block_top.png"}, {"textures/item/diamond_sword.png", "textures/item/potion.png"},
		{"textures/gui/sprites/hud/heart/full.png", "textures/gui/sprites/hud/food_full.png"}, {}, {}, {}};
	private static final float MIN_PITCH = 72, NARROW_PITCH = 56, MAX_PITCH = 96;
	/** Focus zones in Tab order: the header, the grid, the focused pack's actions, the bottom bar. */
	private static final int HEADER = 0, GRID = 1, ACTIONS = 2, BAR = 3, ZONES = 4;

	/** A pack column: its name, the second line (resolution · kind), a compatibility note (only when it matters). */
	private record Col(String id, String title, String sub, String note, boolean server) {
		boolean warn() { return note != null; }
	}
	private record Tex(int w, int h, int[] argb) {}
	private record Unused(String id, String title, String note, String source) {}

	private PackRepository repo;
	/** The mix being edited (not saved, not applied), the saved preset it started from, and the history of edits. */
	private PrismMix draft, saved;
	private final Deque<PrismMix> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	private List<String> inUse = List.of();
	private Set<String> locked = Set.of();
	private final List<Col> cols = new ArrayList<>();
	private final List<Unused> unused = new ArrayList<>();
	// Pack facts, read off the render thread (scanAsync) and kept until the next resource reload. Only touched on the
	// render thread: background scans hand their results back through Minecraft.execute.
	private static final Map<String, Set<Kind>> brings = new HashMap<>();
	private static final Map<String, String> resolution = new HashMap<>();
	private static final Map<String, java.util.Optional<String>> compat = new HashMap<>();
	private static final Map<String, java.util.Optional<Tex>> textures = new HashMap<>();
	private static final Map<String, Tex> icons = new HashMap<>();
	/** Pack ids being scanned now, the cache generation (a reload starts a new one), and how many scans ran. */
	private static final Set<String> pending = new HashSet<>();
	private static int generation, scans;
	private record Facts(String id, Set<Kind> kinds, int resolution, String compat, Map<String, Tex> textures, Tex icon, boolean unreadable) {
		Facts(String id, Set<Kind> kinds, int resolution, String compat, Map<String, Tex> textures, Tex icon) { this(id, kinds, resolution, compat, textures, icon, false); }
		static Facts failed(String id) { return new Facts(id, EnumSet.noneOf(Kind.class), 0, null, Map.of(), null, true); }
	}
	/** Packs whose scan threw: shown as "Unreadable" while the rest of their batch is shown normally. */
	private static final Set<String> unreadable = new HashSet<>();
	private boolean built;

	private int column, row, zone = GRID, item;
	/** "Try": the diamond under the mouse, shown as if chosen (row, column), or -1; and since when. */
	private int tryRow = -1, tryCol = -1;
	private long tryingSince;
	private boolean scopeOpen;
	private int scopeFocus;
	private final Ui.Rect[] scopeOptions = new Ui.Rect[2];
	private boolean presetsOpen, holdMouse, drawer, details;
	private int presetFocus, drawerFocus, drawerScroll;
	private String drawerQuery = "";
	/** The matrix: first column's x, pitch, where the tracks end, the sideways scroll (target and shown), the rows. */
	private float pitch = MAX_PITCH, col0 = 123, trackEnd, scrollX, scrollShown, maxScroll, row0 = 93, rowStep = 24;
	private final Sheet sheet = new Sheet();
	private final List<Ui.Rect> colBoxes = new ArrayList<>(), presetBoxes = new ArrayList<>(), drawerBoxes = new ArrayList<>();
	private final List<Unused> drawerShown = new ArrayList<>();
	private Ui.Rect presetBox, saveBox, serverBox, holdBox, leftBox, rightBox, takeBox, applyBox, undoBox, discardBox, drawerBox,
		retryBox, restoreBox, detailsBox, folderBox, gridBox, backBox, moreLeftBox, moreRightBox, drawerPanel;
	private int hiddenLeft, hiddenRight;
	/** The saved mix before the last Apply, for "Restore previous" after a failed reload. */
	private PrismMix beforeApply;

	public PrismScreen() { this(null); }

	public PrismScreen(Screen parent) { super("Nocten Prism", parent); }

	/** Built once when the screen opens; a resize (which runs init again) keeps the columns and never rescans. */
	@Override
	protected void init() {
		super.init();
		if (!built) {
			built = true;
			saved = PrismRuntime.effective();
			draft = saved;
			rebuild();
		}
		PrismRuntime.onReloaded = () -> { if (Minecraft.getInstance().gui.screen() == this) afterReload(); };
	}

	/** Test hooks: true while packs are being read in the background, and how many background scans have run. */
	public static boolean scanning() { return !pending.isEmpty(); }
	public static int scans() { return scans; }
	/** Test hooks: pending changes, the draft's name, the applied mix's name, a reload running, the drawer. */
	public int changes() { return draft.changesFrom(saved); }
	public boolean reloadingNow() { return PrismRuntime.reloading(); }
	public static String appliedName() { var a = PrismRuntime.applied(); return a == null ? null : a.name(); }
	public boolean drawerOpen() { return drawer; }
	public int columns() { return cols.size(); }
	public float scrollX() { return scrollX; }
	public float[] drawerPoint() { return center(drawerBox); }
	public float[] drawerItemPoint(int i) { return i < drawerBoxes.size() ? center(drawerBoxes.get(i)) : null; }
	public float[] applyPoint() { return center(applyBox); }
	public float[] undoPoint() { return center(undoBox); }
	public float[] discardPoint() { return center(discardBox); }
	public float[] presetPoint() { return center(presetBox); }
	public float[] presetItemPoint(int i) { return i < presetBoxes.size() ? center(presetBoxes.get(i)) : null; }
	public float[] gridPoint() { return center(gridBox); }
	public float[] restorePoint() { return center(restoreBox); }
	public float[] retryPoint() { return center(retryBox); }
	public static String reloadError() { return PrismRuntime.reloadError(); }
	public float[] backPoint() { return center(backBox); }
	public float[] moreRightPoint() { return center(moreRightBox); }
	private static float[] center(Ui.Rect r) { return r == null ? null : new float[] {r.x() + r.w() / 2, r.y() + r.h() / 2}; }

	/** Re-reads the repository and the draft (on open, after a reload, after every change). */
	private void rebuild() {
		Minecraft mc = Minecraft.getInstance();
		repo = mc.getResourcePackRepository();
		List<String> selected = PrismRuntime.selectedIds(repo);
		locked = PrismRuntime.lockedIds(repo);
		inUse = draft.inUse(selected, locked, new HashSet<>(repo.getAvailableIds()));
		String focusId = column >= 0 && column < cols.size() ? cols.get(column).id() : null;
		cols.clear();
		Pack server = null;
		java.util.LinkedHashMap<String, Pack> need = new java.util.LinkedHashMap<>();
		for (String id : inUse) {
			Pack p = repo.getPack(id);
			if (p == null) continue;
			// mod resources add their own assets; they are not a pack you pick
			if (!PrismRuntime.isMod(p) && (!brings.containsKey(id) || !compat.containsKey(id))) need.put(id, p);
			if (PrismRuntime.isServer(p)) { if (server == null) server = p; continue; }
			if (PrismRuntime.isMod(p)) continue;
			boolean game = "vanilla".equals(id);
			String note = game ? null : cachedCompat(id);
			cols.add(new Col(id, game ? "Default" : p.getTitle().getString(), game ? "Game" : sub(id), note, false));
		}
		if (server != null) cols.add(new Col(server.getId(), "Server pack", "Locked", null, true));
		unused.clear();
		for (Pack p : repo.getAvailablePacks()) {
			if (inUse.contains(p.getId()) || PrismRuntime.locked(p)) continue;
			if (!compat.containsKey(p.getId())) need.put(p.getId(), p);
			unused.add(new Unused(p.getId(), p.getTitle().getString(), cachedCompat(p.getId()), p.getId().startsWith("file/") ? "Folder" : "Built-in"));
		}
		column = 0;
		for (int i = 0; i < cols.size(); i++) if (cols.get(i).id() != null && cols.get(i).id().equals(focusId)) column = i;
		if (focusId == null) column = Math.max(0, cols.size() - (server == null ? 1 : 2));
		scanAsync(need.values());
	}

	private static String cachedCompat(String id) { return compat.getOrDefault(id, java.util.Optional.empty()).orElse(null); }

	/**
	 * Reads what each pack brings, its resolution, its format range, its icon and the preview textures on the IO pool,
	 * never on the render thread, and only for packs not read since the last reload. The screen shows "Scanning packs"
	 * meanwhile and rebuilds when the results are in.
	 */
	private static void scanAsync(java.util.Collection<Pack> packs) {
		List<Pack> todo = new ArrayList<>();
		for (Pack p : packs) if (pending.add(p.getId())) todo.add(p);
		if (todo.isEmpty()) return;
		scans++;
		int gen = generation;
		Minecraft mc = Minecraft.getInstance();
		java.util.concurrent.CompletableFuture.supplyAsync(() -> {
			List<Facts> out = new ArrayList<>();
			for (Pack p : todo) {
				try { out.add(facts(p)); }
				catch (RuntimeException | LinkageError e) { out.add(Facts.failed(p.getId())); } // one bad pack must not blank the others
			}
			return out;
		}, net.minecraft.util.Util.ioPool()).whenComplete((facts, error) -> mc.execute(() -> {
			if (gen != generation) return; // a reload cleared the caches meanwhile; that scan is stale
			for (Pack p : todo) pending.remove(p.getId());
			if (facts != null) for (Facts f : facts) {
				brings.put(f.id(), f.kinds());
				if (f.unreadable()) unreadable.add(f.id());
				if (f.resolution() > 0) resolution.put(f.id(), f.resolution() + "×");
				compat.put(f.id(), java.util.Optional.ofNullable(f.compat()));
				if (f.icon() != null) icons.put(f.id(), f.icon());
				for (String path : allThumbs()) textures.put(f.id() + "|" + path, java.util.Optional.ofNullable(f.textures().get(path)));
			} else for (Pack p : todo) { // the scan itself failed: show the packs as bringing nothing rather than rescanning
				brings.putIfAbsent(p.getId(), EnumSet.noneOf(Kind.class));
				compat.putIfAbsent(p.getId(), java.util.Optional.empty());
			}
			if (mc.gui.screen() instanceof PrismScreen ps) ps.rebuild();
		}));
	}

	private static List<String> allThumbs() {
		List<String> out = new ArrayList<>();
		for (String[] t : THUMBS) out.addAll(List.of(t));
		return out;
	}

	/** Background thread: everything Prism shows about one pack. */
	private static Facts facts(Pack p) {
		Set<Kind> k = EnumSet.noneOf(Kind.class);
		int[] res = {0};
		if ("vanilla".equals(p.getId())) k.addAll(List.of(KINDS));
		else if (!PrismRuntime.isMod(p)) scan(p, k, res);
		String c = "vanilla".equals(p.getId()) ? null : compatibility(p);
		Map<String, Tex> tex = new HashMap<>();
		if (!PrismRuntime.isMod(p)) for (String path : allThumbs()) { Tex t = readTexture(p, path); if (t != null) tex.put(path, t); }
		return new Facts(p.getId(), k, res[0], c, tex, PrismRuntime.isMod(p) ? null : readIcon(p));
	}

	// ---- pack facts (read in the background, cached until the next reload) ----
	private static void scan(Pack p, Set<Kind> k, int[] res) {
		try {
			PrismRuntime.eachResource(p, r -> {
				for (String ns : r.getNamespaces(PackType.CLIENT_RESOURCES)) {
					for (Kind kind : KINDS) {
						if (k.contains(kind) && (res[0] != 0 || (kind != Kind.BLOCKS && kind != Kind.ITEMS))) continue;
						if (kind == Kind.SOUNDS && r.getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath(ns, "sounds.json")) != null) k.add(kind);
						for (String root : kind.roots()) {
							r.listResources(PackType.CLIENT_RESOURCES, ns, root, (id, sup) -> {
								k.add(kind);
								if (res[0] == 0 && id.getPath().endsWith(".png") && (kind == Kind.BLOCKS || kind == Kind.ITEMS)) {
									try (InputStream in = sup.get(); NativeImage img = NativeImage.read(in)) { res[0] = img.getWidth(); }
									catch (Exception ignored) { /* no resolution shown */ }
								}
							});
						}
					}
				}
			});
		} catch (RuntimeException ignored) { /* an unreadable pack brings nothing we can show */ }
	}

	/** The column's second line (spec 6.4): always resolution · kind, as far as the pack has them. */
	private static String sub(String id) {
		String r = resolution.get(id);
		if (!brings.containsKey(id)) return "Scanning…";
		if (unreadable.contains(id)) return "Unreadable";
		Set<Kind> k = brings.getOrDefault(id, Set.of());
		String kind = k.isEmpty() ? "Other files" : k.size() == 1 ? k.iterator().next().label() : k.size() == KINDS.length ? "Everything" : k.size() + " kinds";
		return r == null ? kind : r + " · " + kind;
	}

	/** "For 26.3", "needs 26.4": the pack's format range against the running game (pack.mcmeta). */
	private static String compatibility(Pack p) {
		try (var meta = p.openMetadata()) {
			PackMetadataSection s = meta.getMetadataSection(PackMetadataSection.forPackType(PackType.CLIENT_RESOURCES));
			if (s == null) return null;
			var cur = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
			String name = SharedConstants.getCurrentVersion().name();
			name = name.chars().filter(ch -> ch == '.').count() >= 2 ? name.substring(0, name.lastIndexOf('.')) : name;
			return PrismMix.compatibility(s.supportedFormats().minInclusive().major(), s.supportedFormats().maxInclusive().major(),
				cur.major(), name, PrismMix.KNOWN_FORMATS);
		} catch (Exception e) {
			return null;
		}
	}

	/** A texture as the pack at {@code id} (or the first pack below it that has it) supplies it; null until scanned. */
	private Tex texture(String id, String path) {
		for (int i = inUse.indexOf(id); i >= 0; i--) {
			var t = textures.get(inUse.get(i) + "|" + path);
			if (t == null) { if (brings.containsKey(inUse.get(i)) || pending.contains(inUse.get(i))) return null; continue; } // mods: never scanned
			if (t.isPresent()) return t.get();
		}
		return null;
	}

	/** Background thread: the first frame of a texture from one pack, or null. Every resource it opens is closed. */
	private static Tex readTexture(Pack p, String path) {
		Tex[] t = {null};
		try {
			PrismRuntime.eachResource(p, r -> {
				if (t[0] != null) return;
				var sup = r.getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace(path));
				if (sup == null) return;
				try (InputStream in = sup.get(); NativeImage img = NativeImage.read(in)) {
					int w = img.getWidth(), h = Math.min(img.getHeight(), w); // first frame of an animation
					int[] px = new int[w * h];
					for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getPixel(x, y);
					t[0] = new Tex(w, h, px);
				} catch (Exception ignored) { /* no preview */ }
			});
		} catch (RuntimeException ignored) { /* no preview */ }
		return t[0];
	}

	/** Background thread: the pack's pack.png, box-filtered down to 16 x 16 so drawing it stays cheap. */
	private static Tex readIcon(Pack p) {
		Tex[] t = {null};
		try {
			PrismRuntime.eachResource(p, r -> {
				if (t[0] != null) return;
				var sup = r.getRootResource("pack.png");
				if (sup == null) return;
				try (InputStream in = sup.get(); NativeImage img = NativeImage.read(in)) {
					int n = 16, w = img.getWidth(), h = img.getHeight();
					int[] px = new int[n * n];
					for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
						long a = 0, rr = 0, gg = 0, bb = 0, c = 0;
						for (int sy = y * h / n; sy < Math.max(y * h / n + 1, (y + 1) * h / n); sy++)
							for (int sx = x * w / n; sx < Math.max(x * w / n + 1, (x + 1) * w / n); sx++) {
								int v = img.getPixel(Math.min(sx, w - 1), Math.min(sy, h - 1));
								a += (v >>> 24) & 255; rr += (v >> 16) & 255; gg += (v >> 8) & 255; bb += v & 255; c++;
							}
						px[y * n + x] = (int) (a / c) << 24 | (int) (rr / c) << 16 | (int) (gg / c) << 8 | (int) (bb / c);
					}
					t[0] = new Tex(n, n, px);
				} catch (Exception ignored) { /* no icon */ }
			});
		} catch (RuntimeException ignored) { /* no icon */ }
		return t[0];
	}

	/** Draws a texture pixel by pixel (h gu tall), tiled across w gu; tint multiplies (grass is grey until tinted). */
	private static void drawTex(GuiGraphicsExtractor g, Tex t, float x, float y, float w, float h, int tint) {
		if (t == null) return;
		float px = h / t.h();
		int cols = (int) Math.ceil(w / px);
		for (int cx = 0; cx < cols; cx++) {
			float pw = Math.min(px, w - cx * px);
			for (int cy = 0; cy < t.h(); cy++) {
				int c = t.argb()[cy * t.w() + (cx % t.w())];
				int a = (c >>> 24) & 255;
				if (a < 8) continue;
				int rgb = c & 0xFFFFFF;
				if (tint != 0xFFFFFF) rgb = multiply(rgb, tint);
				Ui.rect(g, x + cx * px, y + cy * px, pw, px, (a << 24) | rgb);
			}
		}
	}

	private static int multiply(int a, int b) {
		return ((((a >> 16) & 255) * ((b >> 16) & 255) / 255) << 16) | ((((a >> 8) & 255) * ((b >> 8) & 255) / 255) << 8) | ((a & 255) * (b & 255) / 255);
	}

	// ---- state of a row ----
	/** The pack id you see for this kind in the draft (with the tried diamond, if any). */
	private String shown(int k) {
		if (tryRow == k && tryCol >= 0 && tryCol < cols.size() && cols.get(tryCol).id() != null)
			return draft.choose(KINDS[k], cols.get(tryCol).id()).winner(KINDS[k], inUse, locked, brings);
		return draft.winner(KINDS[k], inUse, locked, brings);
	}

	/** The pack you see for this kind with the applied mix (what the world shows now). */
	private String appliedWinner(int k) {
		PrismMix a = PrismRuntime.applied();
		PrismMix m = a == null ? PrismMix.empty("Game") : a;
		List<String> use = m.inUse(PrismRuntime.selectedIds(repo), locked, new HashSet<>(repo.getAvailableIds()));
		return m.winner(KINDS[k], use, locked, brings);
	}

	private int colOf(String id) {
		if (id == null) return -1;
		for (int i = 0; i < cols.size(); i++) if (id.equals(cols.get(i).id())) return i;
		return -1;
	}

	private String title(String id) {
		int c = colOf(id);
		if (c >= 0) return cols.get(c).title();
		Pack p = id == null ? null : repo.getPack(id);
		return p == null ? "Nothing" : PrismRuntime.isMod(p) ? "Mods" : p.getTitle().getString();
	}

	private static String clip(String s, float maxW) { return clip(s, maxW, 1f); }

	private static String clip(String s, float maxW, float k) {
		if (Ui.width(s, Ui.STRONG, k) <= maxW) return s;
		while (s.length() > 1 && Ui.width(s + "…", Ui.STRONG, k) > maxW) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	private float colX(int i) { return col0 + i * pitch - scrollShown; }

	/** Gu centre of a row's diamond under a column (for the game test's real mouse clicks). */
	public float[] cell(int kind, String packTitle) {
		for (int i = 0; i < cols.size(); i++) if (cols.get(i).title().equals(packTitle)) return new float[] {colX(i), row0 + kind * rowStep};
		return null;
	}

	private boolean holding() {
		return holdMouse || (!drawer && !presetsOpen && !modalOpen() && InputConstants.isKeyDown(InputConstants.KEY_H));
	}

	@Override
	protected boolean blurWorld() { return !holding(); }

	/** Prism asks for a stronger blur than the other menus (audit #02), unless the theme's blur is off. */
	@Override
	int blur(int themeBlur) { return themeBlur <= 0 ? themeBlur : Math.max(themeBlur, 7); }

	/** The dark veil sits under the HUD, so the HUD stays crisp outside it as in ui/07 (audit #02). */
	@Override
	protected void backdrop(GuiGraphicsExtractor g) {
		Ui.veil(g, W, H, Ui.veilAlpha());
	}

	private void afterReload() {
		generation++; // results of scans still running belong to the old resources
		brings.clear();
		unreadable.clear();
		resolution.clear();
		compat.clear();
		textures.clear();
		icons.clear();
		pending.clear();
		if (changes() == 0) { saved = PrismRuntime.effective(); draft = saved; }
		rebuild();
		if (PrismRuntime.reloadError() == null) toast(draft.name() + " applied", null);
	}

	// ---- drawing ----
	@Override
	protected boolean ownEntrance() { return true; }

	/** Set when the keyboard or a click moved the focused column: the matrix scrolls to show it (the wheel does not). */
	private boolean revealColumn = true;

	/** The pack compatibility note as a sentence for the tooltip ("For 26.3" → "Made for 26.3; …"). */
	private static String compatSentence(String note) {
		if (note.startsWith("For ")) return "Made f" + note.substring(1) + ". Some of it may be missing or look wrong in this version.";
		return Character.toUpperCase(note.charAt(0)) + note.substring(1) + ". This version may not load all of it.";
	}

	/** Lays the surface and the matrix out for this frame (menu units, from W and H). */
	/** The toolbar row and the focused pack's line; both fold away on short windows (the toolbar joins the title row). */
	private float toolbarH = 22, focusH = 22;

	private void layoutMatrix() {
		boolean narrow = W < 520;
		toolbarH = 22;
		focusH = 22;
		float extra = 30 + 14 + 20 + (PrismRuntime.reloadError() != null && details ? 40 : 0);
		rowStep = 24;
		sheet.layout(W, H, margin(), 720, toolbarH + focusH + extra + KINDS.length * rowStep, true);
		float room = sheet.bodyHeight() - toolbarH - focusH - extra;
		if (room < KINDS.length * 17) { toolbarH = 0; focusH = 0; room = sheet.bodyHeight() - extra; }
		if (room < KINDS.length * rowStep) {
			rowStep = Math.max(14, room / KINDS.length);
			sheet.layout(W, H, margin(), 720, toolbarH + focusH + extra + KINDS.length * rowStep, true);
		}
		float left = sheet.left, right = sheet.right;
		col0 = left + (narrow ? 62 : 78) + 18;
		trackEnd = right - (narrow ? 84 : 118);
		int n = cols.size();
		float avail = trackEnd - 30 - col0;
		pitch = n <= 1 ? 0 : Math.clamp(avail / (n - 1), narrow ? NARROW_PITCH : MIN_PITCH, MAX_PITCH);
		maxScroll = Math.max(0, (n - 1) * pitch - avail);
		if (revealColumn && n > 1) { // keep the focused column in view after a key or a click moved it
			float fx = column * pitch;
			if (fx - scrollX < 0) scrollX = fx;
			if (fx - scrollX > avail) scrollX = fx - avail;
			revealColumn = false;
		}
		scrollX = Math.clamp(scrollX, 0, maxScroll);
		// the sideways scroll eases like every list (120 ms); Reduced motion jumps
		if (!Fx.travel() || Math.abs(scrollX - scrollShown) < 0.3f) scrollShown = scrollX;
		else scrollShown = scrollX + (scrollShown - scrollX) * (float) Math.exp(-dt * 1000 / 40.0);
		float y0 = sheet.bodyTop + toolbarH;
		row0 = y0 + 30 + rowStep / 2;
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		PrismRuntime.tick();
		Themes.Colors c = Ui.colors();
		if (holding()) { // "Hold to see the world": say whether the world shows the draft yet
			if (PrismRuntime.needsReload(draft)) {
				String s = "The world still shows " + (PrismRuntime.applied() == null ? "your own packs" : PrismRuntime.applied().name()) + ". Apply and reload to see the new mix.";
				float w = Ui.width(s, Ui.STRONG, Ui.TEXT_BODY) + 20;
				Ui.popover(g, W / 2 - w / 2, 12, w, 18);
				Ui.textCenter(g, s, W / 2, Ui.capTop(21, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			}
			return;
		}
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		layoutMatrix();
		hover();
		float left = sheet.left, right = sheet.right;
		float hp = enterGroup(g, GROUP_HEADER);
		sheet.draw(g, "Prism");
		header(g, left, right);
		sheet.headerRule(g);
		leave(g, hp);
		float gp = enterGroup(g, GROUP_NAV);
		matrix(g, c, left, right);
		leave(g, gp);
		float fp = enterGroup(g, GROUP_CONTENT);
		focusLine(g, left, right);
		bar(g, c, left, right);
		footer(g, right);
		leave(g, fp);
		if (drawer) drawer(g, c);
		if (presetsOpen) presets(g);
		if (scopeOpen) scopeMenu(g);
		else if (!drawer && !presetsOpen) { cellTooltip(g); headTooltip(g); }
	}

	/** The title row's right end (the hold key) and the toolbar: the preset, Save as new, where the mix applies. */
	private void header(GuiGraphicsExtractor g, float left, float right) {
		float cy = sheet.bodyTop + 7;
		float px0 = left;
		if (toolbarH == 0) { cy = sheet.titleCy; px0 = sheet.rail + 10 + Ui.width("Prism", Ui.TITLE, Ui.TITLE_K) + 12; } // short window: the toolbar joins the title row
		String preset = Ui.fitLabel(draft.name(), Ui.STRONG, Ui.TEXT_BODY, 120);
		float pw = Math.max(80, Ui.dropdownWidth(preset, Ui.TEXT_BODY));
		// The hold key at the title row's end. When the toolbar shares that row (short windows) it must never sit on the
		// preset, Save as new or their focus rings: the label shortens, and with no room at all only the key itself stays
		// out (H still works; on a server the scope takes this place).
		float toolbarEnd = toolbarH == 0 ? px0 + pw + 12 + Ui.width("Save as new", Ui.STRONG, Ui.TEXT_BODY) + 14 : -1;
		String holdLabel = W < 520 ? "See the world" : "Hold to see the world";
		float hw = Ui.keycapsWidth("H", holdLabel);
		if (right - hw - 3 < toolbarEnd) { holdLabel = "World"; hw = Ui.keycapsWidth("H", holdLabel); }
		holdBox = null;
		if ((toolbarH > 0 || PrismRuntime.server() == null) && right - hw - 3 >= toolbarEnd) {
			Ui.keycap(g, right - hw, Ui.capTop(sheet.titleCy, Ui.CAPTION), "H", holdLabel);
			holdBox = new Ui.Rect(right - hw - 3, sheet.titleCy - 7, hw + 6, 14);
		}
		ring(g, "hold", holdBox, zone == HEADER && item == 3);
		presetBox = Ui.dropdown(g, px0, cy - 7.5f, pw, preset, Ui.TEXT_BODY, presetsOpen);
		ring(g, "preset", presetBox, zone == HEADER && item == 0);
		float x = px0 + pw + 12;
		String save = "Save as new";
		float sw = Ui.width(save, Ui.STRONG, Ui.TEXT_BODY);
		saveBox = new Ui.Rect(x - 3, cy - 7, sw + 6, 14);
		boolean hot = saveBox.hit(mx, my) && !popoverOpen();
		Ui.quietFill(g, saveBox, hot, pressed(saveBox));
		Ui.text(g, save, x, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, hot ? Ui.ink() : Ui.link(), Ui.STRONG);
		ring(g, "save", saveBox, zone == HEADER && item == 1);
		String srv = PrismRuntime.server();
		serverBox = null;
		if (srv != null) {
			boolean onServer = draft.name().equals(PrismRuntime.store().server(srv));
			String scope = Ui.fitLabel(onServer ? "This server" : "Everywhere", Ui.STRONG, Ui.TEXT_BODY, 100);
			float dw = Ui.dropdownWidth(scope, Ui.TEXT_BODY) + 14;
			serverBox = Ui.dropdown(g, right - dw, cy - 7.5f, dw, scope, Ui.TEXT_BODY, scopeOpen);
			serverCards().icon(g, srv, right - dw - 14, cy - 5, 10);
			float lw = Ui.width("Applies to", Ui.STRONG, Ui.TEXT_BODY);
			Ui.text(g, "Applies to", right - dw - 20 - lw, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.STRONG);
			ring(g, "server", serverBox, zone == HEADER && item == 2);
		} else scopeOpen = false;
	}

	/** The matrix: pinned kinds on the left, pack columns (scrolling sideways), the pack in view on the right. */
	private void matrix(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		int n = cols.size();
		float y0 = sheet.bodyTop + toolbarH, rowsBottom = row0 + (KINDS.length - 0.5f) * rowStep;
		float clipL = col0 - 30, clipR = trackEnd - 4;
		gridBox = new Ui.Rect(clipL, y0, trackEnd - clipL, rowsBottom - y0);
		boolean clip = maxScroll > 0;
		if (clip) Fx.clip(g, clipL, y0 - 2, clipR, rowsBottom + 2);
		colBoxes.clear();
		hiddenLeft = hiddenRight = 0;
		float headW = Math.min(pitch <= 0 ? 90 : pitch - 8, 90);
		for (int i = 0; i < n; i++) {
			Col col = cols.get(i);
			float x = colX(i);
			if (x < clipL + 4) hiddenLeft++;
			if (x > clipR - 4) hiddenRight++;
			boolean on = i == column;
			Ui.Rect head = new Ui.Rect(x - headW / 2 - 2, y0, headW + 4, 26);
			colBoxes.add(head);
			boolean ptr = inView(i) && head.hit(mx, my) && !popoverOpen() && gridBox.hit(mx, my);
			if (!on && ptr) Ui.hoverFill(g, head.x(), head.y(), head.w(), head.h(), 1);
			if (on) ring(g, "head", head, zone != GRID);
			float tx = x;
			String t = col.title();
			float titleRoom = headW - (col.warn() || col.server() ? 10 : 0);
			t = clip(t, titleRoom, Ui.TEXT_BODY);
			float tw = Ui.width(t, Ui.STRONG, Ui.TEXT_BODY);
			if (col.warn() || col.server()) tx += 5;
			Ui.textCenter(g, t, tx, Ui.capTop(y0 + 7, Ui.TEXT_BODY), Ui.TEXT_BODY, on ? Ui.ink() : Ui.dim(), Ui.TITLE);
			if (col.warn()) Ui.diamond(g, tx - tw / 2 - 6, y0 + 7, 5, Ui.solid(c.danger())); // explained in the head's tooltip
			if (col.server()) { String srv = PrismRuntime.server(); if (srv != null) serverCards().icon(g, srv, tx - tw / 2 - 11, y0 + 3, 8); }
			Ui.textCenter(g, clip(col.sub(), headW, Ui.CAPTION), x, Ui.capTop(y0 + 18, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			if (on) Ui.underline(g, x - Math.min(tw, headW) / 2, y0 + 25, Math.min(tw, headW), 1);
		}
		// the focused pack's line, down to the lowest row it supplies
		int lowest = -1;
		for (int k = 0; k < KINDS.length; k++) if (colOf(shown(k)) == column) lowest = k;
		if (n > 0 && column > 0 && cols.get(column).id() != null && lowest >= 0) {
			float sx = colX(column);
			Ui.rect(g, sx - 0.35f, y0 + 28, 0.7f, row0 + lowest * rowStep - (y0 + 28), Ui.alpha(0x90, Ui.fg()));
		}
		for (int k = 0; k < KINDS.length; k++) {
			float cy = row0 + k * rowStep;
			String win = shown(k);
			int wc = colOf(win);
			Ui.rect(g, col0 - scrollShown, cy - 0.35f, trackEnd - col0 + scrollShown, 0.7f, Ui.alpha(0x48, Ui.fg()));
			if (wc >= 0) Ui.rect(g, colX(wc), cy - 0.6f, trackEnd - colX(wc), 1.2f, Ui.solid(Ui.thread()));
			for (int i = 0; i < n; i++) {
				float x = colX(i);
				if (x < clipL - 8 || x > clipR + 8) continue;
				Col col = cols.get(i);
				boolean has = col.id() != null && brings.getOrDefault(col.id(), Set.of()).contains(KINDS[k]);
				boolean focus = k == row && i == column && zone == GRID;
				boolean lockedCol = col.id() != null && locked.contains(col.id()) && !"vanilla".equals(col.id());
				if (i == wc) {
					Ui.diamond(g, x, cy, 10, Ui.alpha(Ui.shade(0.5f), c.shadow()));
					Ui.diamond(g, x, cy, 8, Ui.solid(Ui.mix(Ui.thread(), 0xFFFFFF, Ui.light() ? 0 : 0.12f)));
					Ui.diamondRing(g, x, cy, 8, Ui.solid(Ui.fg()));
				} else if (has || (i == 0 && col.id() != null)) {
					Ui.diamond(g, x, cy, 5, Ui.solid(Ui.ground()));
					Ui.diamondRing(g, x, cy, 5, lockedCol ? Ui.alpha(0x80, Ui.fg()) : Ui.alpha(0xE0, Ui.fg()));
					if (lockedCol) Ui.rect(g, x - 0.4f, cy - 0.4f, 0.8f, 0.8f, Ui.alpha(0xC0, Ui.fg()));
				}
				// the keyboard focus and the diamond under the pointer: one ring
				if (focus && keyboard || tryRow == k && tryCol == i) Ui.diamondRing(g, x, cy, 12, Ui.focusColor());
			}
		}
		if (clip) {
			Fx.unclip(g);
			// fades only at an edge with more columns, and clickable counts (spec 4)
			int a = Ui.highContrast() ? 0xFF : 0xE6;
			if (scrollShown > 0.5f) Ui.fadeRight(g, clipL, y0 - 2, 14, rowsBottom - y0 + 4, Ui.alpha(a, Ui.surface()));
			if (scrollShown < maxScroll - 0.5f) {
				g.pose().pushMatrix();
				g.pose().translate(clipR, rowsBottom + 2);
				g.pose().rotate((float) Math.PI);
				Ui.fadeRight(g, 0, 0, 14, rowsBottom - y0 + 4, Ui.alpha(a, Ui.surface()));
				g.pose().popMatrix();
			}
		}
		moreLeftBox = moreRightBox = null;
		if (hiddenLeft > 0) moreLeftBox = more(g, "‹ " + hiddenLeft + " more", left, rowsBottom + 2, false);
		if (hiddenRight > 0) moreRightBox = more(g, hiddenRight + " more ›", trackEnd - 4, rowsBottom + 2, true);
		// pinned: the kinds on the left (a diamond in the gutter when Apply would change what you see), the pack in view on the right
		float lx0 = trackEnd + 6;
		Ui.text(g, "In view", lx0, Ui.capTop(y0 + 18, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		for (int k = 0; k < KINDS.length; k++) {
			float cy = row0 + k * rowStep;
			String win = shown(k);
			boolean differs = !java.util.Objects.equals(win, appliedWinner(k));
			Ui.text(g, KINDS[k].label(), left, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
			if (differs) Ui.diamond(g, left - 5, cy, 3.4f, Ui.solid(Ui.accent()));
			float lx = lx0;
			if (THUMBS[k].length > 0 && win != null) {
				if (k == 0) { drawTex(g, texture(win, THUMBS[k][0]), lx, cy - 4.5f, 18, 9, 0x79C05A); lx += 22; }
				else for (String path : THUMBS[k]) { drawTex(g, texture(win, path), lx, cy - 4.5f, 9, 9, 0xFFFFFF); lx += 11; }
			}
			lx = lx0 + 26;
			if (tryRow == k) { // a preview, not a choice: said where the result shows
				Ui.text(g, clip("Preview: " + title(win), sheet.right - lx, Ui.CAPTION), lx, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.link(), Ui.STRONG);
				continue;
			}
			Ui.text(g, clip(title(win), sheet.right - lx, Ui.TEXT_BODY), lx, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
		}
	}

	private Ui.Rect more(GuiGraphicsExtractor g, String s, float x, float y, boolean alignRight) {
		float w = Ui.width(s, Ui.STRONG, Ui.CAPTION);
		float bx = alignRight ? x - w : x;
		Ui.Rect b = new Ui.Rect(bx - 3, y, w + 6, 11);
		boolean hot = b.hit(mx, my) && !popoverOpen();
		Ui.quietFill(g, b, hot, pressed(b));
		Ui.text(g, s, bx, Ui.capTop(y + 5.5f, Ui.CAPTION), Ui.CAPTION, hot ? Ui.ink() : Ui.link(), Ui.STRONG);
		return b;
	}

	/** Under the matrix: the focused pack, what you see of it, and its actions. */
	private void focusLine(GuiGraphicsExtractor g, float left, float right) {
		float cy = row0 + (KINDS.length - 0.5f) * rowStep + 22;
		Col col = cols.isEmpty() ? null : cols.get(Math.clamp(column, 0, cols.size() - 1));
		leftBox = rightBox = takeBox = null;
		if (col == null || focusH == 0) return; // short window: the underline on its head says which pack has the focus
		boolean movable = col.id() != null && !locked.contains(col.id()) && !PrismRuntime.reloading();
		float ax = right;
		if (movable) {
			takeBox = quiet(g, "Remove pack", ax, cy, zone == ACTIONS && item == 2);
			ax = takeBox.x() - 6;
			rightBox = quiet(g, "Move ›", ax, cy, zone == ACTIONS && item == 1);
			ax = rightBox.x() - 2;
			leftBox = quiet(g, "‹ Move", ax, cy, zone == ACTIONS && item == 0);
			ax = leftBox.x() - 10;
		}
		float hw = Ui.text(g, clip(col.title(), 140, Ui.TEXT_BODY), left, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
		List<String> kinds = new ArrayList<>();
		for (int k = 0; k < KINDS.length; k++) if (col.id() != null && col.id().equals(shown(k))) kinds.add(KINDS[k].label().toLowerCase(Locale.ROOT));
		StringBuilder sees = new StringBuilder();
		for (int i = 0; i < kinds.size(); i++) sees.append(i == 0 ? "" : i == kinds.size() - 1 ? " and " : ", ").append(kinds.get(i));
		String line = col.id() == null ? "This world has no server pack." : kinds.isEmpty() ? "Packs above it cover everything it brings." : "You see its " + sees + ".";
		Ui.text(g, clip(line, ax - left - hw - 8, Ui.CAPTION), left + hw + 8, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
	}

	private Ui.Rect quiet(GuiGraphicsExtractor g, String label, float end, float cy, boolean focused) {
		float w = Ui.width(label, Ui.STRONG, Ui.CAPTION);
		Ui.Rect b = new Ui.Rect(end - w - 6, cy - 6, w + 6, 12);
		boolean hot = b.hit(mx, my) && !popoverOpen();
		Ui.quietFill(g, b, hot, pressed(b));
		Ui.text(g, label, end - w - 3, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, hot ? Ui.ink() : Ui.link(), Ui.STRONG);
		ring(g, label, b, focused);
		return b;
	}

	/** The draft's line: Add pack, the pending changes with Undo and Discard, or the hint and the legend; a failed reload stays here. */
	private void bar(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		float ly = row0 + (KINDS.length - 0.5f) * rowStep + 12 + focusH;
		Ui.hairline(g, left, ly, right - left);
		float cy = ly + 11;
		String nb = "+ Add pack (" + unused.size() + ")";
		float nw = Ui.width(nb, Ui.STRONG, Ui.TEXT_BODY);
		drawerBox = new Ui.Rect(left - 3, cy - 7, nw + 6, 14);
		boolean dh = drawerBox.hit(mx, my) && !popoverOpen();
		Ui.quietFill(g, drawerBox, dh || drawer, pressed(drawerBox));
		Ui.text(g, nb, left, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, dh ? Ui.ink() : Ui.link(), Ui.STRONG);
		ring(g, "drawer", drawerBox, zone == BAR && item == 0);
		float sx = left + nw + 16;
		undoBox = discardBox = retryBox = restoreBox = detailsBox = null;
		String err = PrismRuntime.reloadError();
		if (err != null) { // a failed reload stays until it is dealt with: Retry, Restore previous, Details
			Ui.diamond(g, sx + 2, cy, 5, Ui.solid(c.danger()));
			String[] labels = {"Details", "Restore previous", "Retry"};
			Ui.Rect[] boxes = new Ui.Rect[3];
			float bx = right;
			for (int i = 0; i < 3; i++) { boxes[i] = quiet(g, labels[i], bx, cy, false); bx = boxes[i].x() - 4; }
			detailsBox = boxes[0]; restoreBox = boxes[1]; retryBox = boxes[2];
			Ui.text(g, clip("The reload failed; the previous mix is still in use.", bx - sx - 14, Ui.CAPTION), sx + 9, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dangerText(), Ui.STRONG);
			if (details) {
				float dy = cy + 10;
				for (String l : Ui.wrap(err, Ui.STRONG, Ui.CAPTION, right - sx - 9)) { if (dy > sheet.bodyBottom - 4) break; Ui.text(g, l, sx + 9, Ui.capTop(dy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG); dy += 9; }
			}
			return;
		}
		if (PrismRuntime.lastError != null) { Ui.text(g, clip(PrismRuntime.lastError, right - sx, Ui.CAPTION), sx, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dangerText(), Ui.STRONG); return; }
		int changes = changes();
		if (changes > 0) {
			float ax = right;
			discardBox = quiet(g, "Discard", ax, cy, zone == BAR && item == 2);
			ax = discardBox.x() - 4;
			if (!undo.isEmpty()) { undoBox = quiet(g, "Undo", ax, cy, zone == BAR && item == 1); ax = undoBox.x() - 4; }
			String st = changes == 1 ? "1 change pending" : changes + " changes pending";
			Ui.diamond(g, sx + 2, cy, 4, Ui.solid(Ui.accent()));
			float stw = Ui.text(g, st, sx + 8, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			// before / after: what the world shows now and what Apply would show
			StringBuilder diff = new StringBuilder();
			int shownDiffs = 0;
			for (int k = 0; k < KINDS.length; k++) {
				String now = appliedWinner(k), next = draft.winner(KINDS[k], inUse, locked, brings);
				if (java.util.Objects.equals(now, next)) continue;
				if (shownDiffs++ < 2) diff.append(diff.isEmpty() ? "" : " · ").append(KINDS[k].label()).append(": ").append(title(now)).append(" → ").append(title(next));
			}
			if (shownDiffs > 2) diff.append(" · +").append(shownDiffs - 2);
			if (!diff.isEmpty()) Ui.text(g, clip(diff.toString(), ax - sx - stw - 22, Ui.CAPTION), sx + 8 + stw + 10, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			return;
		}
		if (PrismRuntime.needsReload(draft)) { Ui.text(g, "Saved, not applied yet", sx, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG); return; }
		float lx = legend(g, right, cy);
		String hint = keyboard ? "Arrows move · Enter chooses · I adds a pack · R applies" : "Point at a diamond to preview it; click to choose it.";
		Ui.text(g, clip(hint, lx - sx - 12, Ui.CAPTION), sx, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
	}

	/** The marker states, small and right-aligned (an empty cell has no marker); returns the legend's left edge. */
	private float legend(GuiGraphicsExtractor g, float right, float cy) {
		float x = right;
		String[] labels = {"available", "in view"};
		for (int i = 0; i < labels.length; i++) {
			float w = Ui.width(labels[i], Ui.STRONG, Ui.CAPTION);
			x -= w;
			Ui.text(g, labels[i], x, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			float mx0 = x - 6;
			if (i == 1) { Ui.diamond(g, mx0, cy, 6, Ui.solid(Ui.thread())); Ui.diamondRing(g, mx0, cy, 6, Ui.solid(Ui.fg())); }
			else { Ui.diamond(g, mx0, cy, 4.4f, Ui.solid(Ui.ground())); Ui.diamondRing(g, mx0, cy, 4.4f, Ui.alpha(0xE0, Ui.fg())); }
			x -= 16;
		}
		return x;
	}

	/** The standard footer: Back, and Apply and reload as the one primary action (quiet and inert while there is nothing to apply). */
	private void footer(GuiGraphicsExtractor g, float right) {
		sheet.footerRule(g);
		backBox = sheet.back(g, mx, my);
		applyBox = null;
		boolean reloading = PrismRuntime.reloading();
		boolean can = !reloading && (changes() > 0 || PrismRuntime.needsReload(draft));
		float end = right;
		if (can) {
			applyBox = sheet.button(g, "Apply and reload", end, true, false, mx, my, applyBox != null && pressed(applyBox));
			ring(g, "apply", applyBox, zone == BAR && item == 3);
		} else {
			float prev = Fx.fade(0.45f);
			Ui.Rect r = sheet.button(g, "Apply and reload", end, false, false, -1, -1, false);
			Fx.restore(prev);
			end = r.x() - 10;
			if (reloading) sheet.footerNote(g, "Reloading… edits wait until it ends", end);
			else if (scanning()) sheet.footerNote(g, "Reading packs…", end);
		}
	}

	/** After 160 ms on a cell: which pack supplies that kind, and what a click does. */
	private void cellTooltip(GuiGraphicsExtractor g) {
		if (tryRow < 0) return;
		long held = System.currentTimeMillis() - tryingSince;
		if (held < 160) return;
		Col col = cols.get(tryCol);
		Kind kind = KINDS[tryRow];
		String now = draft.winner(kind, inUse, locked, brings);
		boolean has = col.id() != null && brings.getOrDefault(col.id(), Set.of()).contains(kind);
		String s;
		if (col.id() == null) s = "No server pack on this world.";
		else if (col.id().equals(now)) s = kind.label() + " come from " + col.title() + ".";
		else if (!has && !"vanilla".equals(col.id())) s = col.title() + " has no " + kind.label().toLowerCase(Locale.ROOT) + ".";
		else if (locked.contains(col.id()) && !"vanilla".equals(col.id())) s = "Locked: a server pack always wins what it brings.";
		else s = kind.label() + " now come from " + title(now) + ". Click to use " + col.title() + " instead.";
		Ui.tooltip(g, s, colX(tryCol) + 8, row0 + tryRow * rowStep + 8, 160, Math.min(1, (held - 160) / 120f), W);
	}

	/** A column head under the pointer: the full name, and the compatibility note when there is one. */
	private long headSince;
	private int headHover = -1;

	/** A column scrolled (partly) out of the matrix is counted in `‹ n more` / `n more ›`: no hover, tooltip or click on its head. */
	private boolean inView(int i) {
		float x = colX(i);
		return x >= col0 - 30 + 4 && x <= trackEnd - 4 - 4;
	}

	private void headTooltip(GuiGraphicsExtractor g) {
		int h = -1;
		for (int i = 0; i < colBoxes.size(); i++) if (inView(i) && colBoxes.get(i).hit(mx, my) && gridBox != null && gridBox.hit(mx, my)) h = i;
		if (h != headHover) { headHover = h; headSince = Fx.millis(); }
		if (h < 0 || Fx.millis() - headSince < dev.caspel.nocten.core.MenuMotion.TOOLTIP_DELAY) return;
		Col col = cols.get(h);
		String s = col.title() + (col.note() != null ? ". " + compatSentence(col.note()) : "");
		Ui.Rect b = colBoxes.get(h);
		float a = (float) Math.min(1, (Fx.millis() - headSince - dev.caspel.nocten.core.MenuMotion.TOOLTIP_DELAY) / (double) dev.caspel.nocten.core.MenuMotion.TOOLTIP_FADE);
		Ui.tooltip(g, s, b.x(), b.y() - 20, 180, a, W);
	}

	private void presets(GuiGraphicsExtractor g) {
		presetBoxes.clear();
		List<PrismMix> all = PrismRuntime.store().presets();
		float a = anim("presets", 1, Ui.DROPDOWN_MS, false);
		float x = presetBox.x(), y = presetBox.y() + presetBox.h() + 3 - (1 - a) * (Fx.travel() ? dev.caspel.nocten.core.MenuMotion.POPOVER_TRAVEL : 0), w = 130, h = all.size() * 15 + 6;
		float prev = Fx.fade(a);
		Ui.popover(g, x, y, w, h);
		for (int i = 0; i < all.size(); i++) {
			Ui.Rect b = new Ui.Rect(x + 2, y + 3 + i * 15, w - 4, 15);
			Ui.menuItem(g, b, all.get(i).name(), all.get(i).name().equals(draft.name()), b.hit(mx, my) || i == presetFocus && keyboard);
			presetBoxes.add(b);
		}
		Fx.restore(prev);
	}

	/** Packs not in use: an opaque drawer over a dimmed matrix; searchable, with icon, resolution, source and, where it matters, compatibility. */
	private void drawer(GuiGraphicsExtractor g, Themes.Colors c) {
		drawerBoxes.clear();
		drawerShown.clear();
		String q = drawerQuery.toLowerCase(Locale.ROOT).strip();
		for (Unused u : unused) if (q.isEmpty() || (u.title() + " " + u.id()).toLowerCase(Locale.ROOT).contains(q)) drawerShown.add(u);
		float a = anim("drawer", 1, Ui.DROPDOWN_MS, false);
		// the surface behind dims by 35% (spec 2.4), the drawer itself is opaque
		Ui.rect(g, sheet.x, sheet.y, sheet.w, sheet.h, Ui.alpha(0.35f * a, Ui.light() ? Ui.lightPalette().screenVeil() : c.background()));
		float rowH = 24;
		int visible = (int) Math.clamp((sheet.bodyHeight() - 60) / rowH, 3, 6);
		float w = Math.min(260, sheet.right - sheet.left), h = 48 + visible * rowH + 20;
		float x = sheet.left - 4, y = Math.max(sheet.y + 8, drawerBox.y() - h - 4) - (1 - (float) dev.caspel.nocten.core.Ease.outCubic(a)) * (Fx.travel() ? dev.caspel.nocten.core.MenuMotion.POPOVER_TRAVEL : 0);
		float prev = Fx.fade(a);
		Ui.modalSurface(g, x, y, w, h);
		drawerPanel = new Ui.Rect(x, y, w, h);
		Ui.text(g, "Add a pack", x + 10, Ui.capTop(y + 13, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
		Ui.textRight(g, unused.size() + (unused.size() == 1 ? " not in use" : " not in use"), x + w - 10, Ui.capTop(y + 13, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		Ui.field(g, x + 8, y + 22, w - 16, 16, drawerQuery, "Search " + unused.size() + " packs", true, drawerQuery.length(), false, Ui.TEXT_BODY);
		float ly = y + 44;
		if (drawerShown.isEmpty()) {
			String s = unused.isEmpty() ? "Every pack is in use. Put more in the resource packs folder." : "No pack matches “" + drawerQuery + "”.";
			Ui.paragraph(g, s, x + 10, ly + 6, Ui.CAPTION, w - 20, 9, Ui.dim(), Ui.STRONG);
		}
		Scroll sc = scrollArea("drawer");
		sc.reveal(drawerFocus * rowH, (drawerFocus + 1) * rowH);
		float off = sc.begin(this, g, x + 4, ly, w - 12, visible * rowH, drawerShown.size() * rowH, rowH);
		for (int i = 0; i < drawerShown.size(); i++) {
			Unused u = drawerShown.get(i);
			float ry = ly + i * rowH - off;
			Ui.Rect r = new Ui.Rect(x + 4, ry + 1, w - 12, rowH - 2);
			drawerBoxes.add(r);
			if (ry + rowH < ly || ry > ly + visible * rowH) continue;
			boolean on = i == drawerFocus;
			Ui.hoverFill(g, r.x(), r.y(), r.w(), r.h(), on && keyboard || r.hit(mx, my) && sc.visible(mx, my) ? 1 : 0);
			if (on) Ui.selectBar(g, r.x() + 1, ry + rowH / 2, 1);
			Tex icon = icons.get(u.id());
			if (icon != null) drawTex(g, icon, x + 10, ry + 4, 16, 16, 0xFFFFFF);
			else Ui.icon2(g, "prism", x + 11, ry + 5, 14, Ui.alpha(0.7f, Ui.fg()));
			Ui.text(g, clip(u.title(), w - 48, Ui.TEXT_BODY), x + 32, Ui.capTop(ry + 8, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
			String meta = String.join(" · ", java.util.stream.Stream.of(resolution.get(u.id()), u.source()).filter(java.util.Objects::nonNull).toList());
			float mw = Ui.text(g, meta, x + 32, Ui.capTop(ry + 17, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			if (u.note() != null) Ui.text(g, clip(" · " + u.note(), w - 48 - mw, Ui.CAPTION), x + 32 + mw, Ui.capTop(ry + 17, Ui.CAPTION), Ui.CAPTION, Ui.dangerText(), Ui.STRONG);
		}
		sc.end(g, Ui.surface());
		Ui.icon2(g, "folder", x + 10, y + h - 14.5f, 8, Ui.link());
		float fw = Ui.width("Open resource packs folder", Ui.STRONG, Ui.CAPTION);
		folderBox = new Ui.Rect(x + 7, y + h - 17, fw + 18, 12);
		boolean fh = folderBox.hit(mx, my);
		Ui.quietFill(g, folderBox, fh, pressed(folderBox));
		Ui.text(g, "Open resource packs folder", x + 21, Ui.capTop(y + h - 11, Ui.CAPTION), Ui.CAPTION, fh ? Ui.ink() : Ui.link(), Ui.STRONG);
		Fx.restore(prev);
	}

	// ---- changes (all go to the draft) ----
	private void change(PrismMix next) {
		if (PrismRuntime.reloading()) { toast("Wait for the reload to finish", null); return; }
		if (PrismMix.sameEffect(next, draft) && next.name().equals(draft.name())) return;
		undo.push(draft);
		while (undo.size() > 64) undo.removeLast();
		redo.clear();
		draft = next;
		rebuild();
	}

	private void undoStep() { if (!undo.isEmpty() && !PrismRuntime.reloading()) { redo.push(draft); draft = undo.pop(); rebuild(); } }
	private void redoStep() { if (!redo.isEmpty() && !PrismRuntime.reloading()) { undo.push(draft); draft = redo.pop(); rebuild(); } }

	private void discard() {
		if (changes() == 0) return;
		undo.push(draft);
		draft = saved;
		rebuild();
		toast("Changes discarded", () -> undoStep());
	}

	/** Apply and reload: the draft is saved under its preset name, then the client reloads with it. */
	private void apply() {
		if (PrismRuntime.reloading()) return;
		Fx.sound(Fx.Sound.APPLY);
		PrismStore s = PrismRuntime.store();
		beforeApply = saved;
		s.put(draft);
		PrismRuntime.save();
		saved = draft;
		PrismRuntime.clearReloadError();
		PrismRuntime.reload();
	}

	/** After a failed reload: the saved preset goes back to what it was before Apply, the draft too. */
	private void restorePrevious() {
		if (beforeApply == null) beforeApply = PrismRuntime.applied() != null ? PrismRuntime.applied() : PrismMix.empty(draft.name());
		PrismMix prev = beforeApply.named(draft.name());
		PrismRuntime.store().put(prev);
		PrismRuntime.save();
		saved = prev;
		draft = prev;
		PrismRuntime.clearReloadError();
		rebuild();
		if (PrismRuntime.needsReload(prev)) PrismRuntime.reload();
	}

	private void choose(int k, int c) {
		if (c < 0 || c >= cols.size() || cols.get(c).id() == null) return;
		String id = cols.get(c).id();
		boolean has = brings.getOrDefault(id, Set.of()).contains(KINDS[k]) || "vanilla".equals(id);
		if (!has) return; // impossible selections are disabled
		boolean automatic = id.equals(draft.choose(KINDS[k], null).winner(KINDS[k], inUse, locked, brings));
		change(draft.choose(KINDS[k], automatic ? null : id)); // the pack that would win anyway needs no rule
	}

	private void move(int dir) {
		Col col = cols.get(column);
		if (col.id() == null || locked.contains(col.id())) return;
		change(draft.move(inUse, locked, col.id(), dir));
	}

	private void takeOut() {
		Col col = cols.get(column);
		if (col.id() == null || locked.contains(col.id())) return;
		change(draft.takeOut(col.id()));
	}

	private void putIn(Unused u) {
		change(draft.putIn(u.id()));
		drawer = false;
		column = Math.max(0, colOf(u.id()));
		narrate(u.title() + " added");
	}

	private void openScope() {
		String srv = PrismRuntime.server();
		if (srv == null) return;
		scopeOpen = true;
		scopeFocus = draft.name().equals(PrismRuntime.store().server(srv)) ? 1 : 0;
	}

	/** Where this mix applies on a server: everywhere, or only here (the server's favicon, name and last visit below). */
	private void scopeMenu(GuiGraphicsExtractor g) {
		float w = 224, x = Math.min(serverBox.x() + serverBox.w() - w, W - w - 8), y = serverBox.y() + serverBox.h() + 3;
		Ui.popover(g, x, y, w, 84);
		String srv = PrismRuntime.server();
		boolean fixed = draft.name().equals(PrismRuntime.store().server(srv));
		for (int i = 0; i < 2; i++) {
			float cy = y + 12 + i * 18;
			scopeOptions[i] = new Ui.Rect(x + 4, cy - 8, w - 8, 16);
			boolean chosen = fixed == (i == 1), focus = scopeFocus == i && keyboard || scopeOptions[i].hit(mx, my);
			if (focus) Ui.hoverFill(g, x + 4, cy - 8, w - 8, 16, 1);
			if (chosen) Ui.selectBar(g, x + 5, cy, 1);
			Ui.text(g, i == 0 ? "Everywhere" : "Only on this server", x + 12, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, chosen || focus ? Ui.ink() : Ui.dim(), Ui.TITLE);
		}
		Ui.hairline(g, x + 10, y + 41, w - 20);
		serverCards().identity(g, srv, x + 12, y + 48, w - 24);
		Ui.text(g, serverCards().last(srv), x + 38, Ui.capTop(y + 75, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
	}

	private void pickScope(int choice) {
		scopeOpen = false;
		String srv = PrismRuntime.server();
		if (srv == null) return;
		PrismStore s = PrismRuntime.store();
		if (choice == 0) s.activate(draft.name());
		s.server(srv, choice == 0 ? null : draft.name());
		PrismRuntime.save();
		rebuild();
	}

	private void pickPreset(int i) {
		presetsOpen = false;
		List<PrismMix> all = PrismRuntime.store().presets();
		if (i < 0 || i >= all.size()) return;
		Runnable go = () -> {
			PrismStore store = PrismRuntime.store();
			String srv = PrismRuntime.server();
			if (store.server(srv) != null) store.server(srv, all.get(i).name());
			else store.activate(all.get(i).name());
			PrismRuntime.save();
			saved = all.get(i);
			draft = saved;
			undo.clear();
			redo.clear();
			rebuild();
		};
		if (changes() > 0) modal("Switch preset?", (changes() == 1 ? "1 pending change" : changes() + " pending changes") + " to " + draft.name() + " would be lost.",
			new String[] {"Continue editing", "Discard and switch"}, -1, 1, k -> { if (k == 1) go.run(); });
		else go.run();
	}

	private void saveAsNew() {
		PrismStore store = PrismRuntime.store();
		String srv = PrismRuntime.server(), global = store.activeName();
		PrismMix copy = store.saveAsNew(draft);
		if (store.server(srv) != null) {
			store.activate(global);
			store.server(srv, copy.name());
		}
		PrismRuntime.save();
		saved = copy;
		draft = copy;
		rebuild();
		toast("Saved as " + copy.name(), null);
	}
	// ---- input ----
	private void hover() {
		int was = tryRow * 100 + tryCol;
		tryRow = tryCol = -1;
		if (scopeOpen || presetsOpen || drawer || modalOpen()) return;
		if (gridBox == null || mx < col0 - 30 || mx > trackEnd - 4) return;
		for (int k = 0; k < KINDS.length; k++) {
			float cy = row0 + k * rowStep;
			if (Math.abs(my - cy) > 6) continue;
			for (int i = 0; i < cols.size(); i++) if (Math.abs(mx - colX(i)) <= 6 && cols.get(i).id() != null) { tryRow = k; tryCol = i; }
		}
		if (tryRow * 100 + tryCol != was) tryingSince = System.currentTimeMillis();
	}

	/** Leaves: with pending changes it asks first. */
	private void leave() {
		if (changes() == 0) { super.onClose(); return; }
		modal("Apply your changes?", changes() + (changes() == 1 ? " change" : " changes") + " to " + draft.name() + (changes() == 1 ? " is" : " are") + " not applied yet.",
			new String[] {"Continue editing", "Discard", "Apply and reload"}, 2, 1, i -> {
				if (i == 2) { apply(); super.onClose(); }
				else if (i == 1) { draft = saved; super.onClose(); }
			});
	}

	@Override
	public void onClose() { leave(); }

	private boolean drawerKey(int key, int mods) {
		switch (key) {
			case 256 -> { if (!drawerQuery.isEmpty()) drawerQuery = ""; else drawer = false; }
			case 265 -> drawerFocus = Math.max(0, drawerFocus - 1);
			case 264 -> drawerFocus = Math.min(Math.max(0, drawerShown.size() - 1), drawerFocus + 1);
			case 259 -> { if (!drawerQuery.isEmpty()) drawerQuery = drawerQuery.substring(0, drawerQuery.length() - 1); drawerFocus = 0; }
			case 257, 335 -> { if (drawerFocus < drawerShown.size()) putIn(drawerShown.get(drawerFocus)); }
			case 258 -> drawer = false;
			default -> {
				if (ctrl(mods) && key == 'V') { drawerQuery += Minecraft.getInstance().keyboardHandler.getClipboard().strip(); return true; }
				return false; // letters arrive through typed()
			}
		}
		keyboard = true;
		if (drawer && drawerFocus < drawerShown.size()) narrateFocus(drawerShown.get(drawerFocus).title());
		return true;
	}

	@Override
	protected boolean typed(String s) {
		if (!drawer) return false;
		if (drawerQuery.length() < 32) { drawerQuery += s; drawerFocus = 0; }
		return true;
	}

	@Override
	protected boolean key(int key, int mods) {
		if (scopeOpen) {
			if (key == 265 || key == 264) scopeFocus = 1 - scopeFocus;
			else if (activate(key)) pickScope(scopeFocus);
			else if (key == 256 || key == 258) scopeOpen = false;
			return true;
		}
		if (drawer) return drawerKey(key, mods);
		if (presetsOpen) {
			int n = PrismRuntime.store().presets().size();
			switch (key) {
				case 256 -> presetsOpen = false;
				case 265 -> presetFocus = Math.floorMod(presetFocus - 1, n);
				case 264 -> presetFocus = Math.floorMod(presetFocus + 1, n);
				case 258 -> presetsOpen = false;
				default -> { if (activate(key)) pickPreset(presetFocus); else return false; }
			}
			keyboard = true;
			if (presetsOpen) narrateFocus(PrismRuntime.store().presets().get(presetFocus).name());
			return true;
		}
		int n = cols.size();
		if (ctrl(mods)) {
			switch (key) {
				case 'Z' -> { if (shift(mods)) redoStep(); else if (!undoToast()) undoStep(); return true; }
				case 'Y' -> { redoStep(); return true; }
				default -> { }
			}
		}
		switch (key) {
			case 256 -> { leave(); return true; }
			case 258 -> { zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); item = zone == BAR ? (applyBox != null ? 3 : 0) : 0; return true; }
			case 'R' -> { if ((changes() > 0 || PrismRuntime.needsReload(draft)) && !PrismRuntime.reloading()) apply(); return true; }
			case 'S' -> { saveAsNew(); return true; }
			case 'P' -> { openPresets(); return true; }
			case 'I' -> { openDrawer(); return true; }
			case 'D' -> { discard(); return true; }
			default -> { }
		}
		if (zone == HEADER || zone == ACTIONS || zone == BAR) {
			int items = zone == HEADER ? 4 : zone == ACTIONS ? 3 : 4;
			if (key == 263 || key == 262) {
				int dir = key == 262 ? 1 : -1;
				item = Math.floorMod(item + dir, items);
				if (zone == HEADER && item == 2 && serverBox == null) item = Math.floorMod(item + dir, items);
				return true;
			}
			if (key == 264 && zone == HEADER) { zone = GRID; return true; }
			if (key == 265 && zone != HEADER) { zone = GRID; return true; }
			if (!activate(key)) return false;
			if (zone == HEADER) switch (item) { case 0 -> openPresets(); case 1 -> saveAsNew(); case 2 -> openScope(); default -> holdMouse = !holdMouse; }
			else if (zone == ACTIONS) switch (item) { case 0 -> move(-1); case 1 -> move(1); default -> takeOut(); }
			else switch (item) { case 0 -> openDrawer(); case 1 -> undoStep(); case 2 -> discard(); default -> { if (applyBox != null) apply(); } }
			return true;
		}
		switch (key) {
			case 263 -> { if (shift(mods)) move(-1); else column = Math.floorMod(column - 1, n); revealColumn = true; }
			case 262 -> { if (shift(mods)) move(1); else column = Math.floorMod(column + 1, n); revealColumn = true; }
			case 265 -> { if (row == 0) zone = HEADER; else row = row - 1; }
			case 264 -> { if (row == KINDS.length - 1) zone = BAR; else row = row + 1; }
			case 261, 'T' -> takeOut();
			default -> {
				if (!activate(key)) return false;
				choose(row, column);
			}
		}
		Col col = cols.get(Math.clamp(column, 0, n - 1));
		narrateFocus(KINDS[row].label() + ", " + col.title() + (col.id() != null && col.id().equals(shown(row)) ? ", in view" : ""));
		return true;
	}

	private void openPresets() {
		presetsOpen = true;
		List<PrismMix> all = PrismRuntime.store().presets();
		presetFocus = 0;
		for (int i = 0; i < all.size(); i++) if (all.get(i).name().equals(draft.name())) presetFocus = i;
	}

	@Override
	protected boolean popoverOpen() { return scopeOpen || presetsOpen || drawer; }

	private void openDrawer() {
		drawer = true;
		drawerQuery = "";
		drawerFocus = 0;
		scrollArea("drawer").list.home(Fx.millis());
	}

	/** The wheel scrolls what is under it (spec 4): the drawer's list, or the matrix sideways; it never moves the focus. */
	@Override
	protected boolean scroll(double x, double y, double amount) {
		if (drawer) { scrollArea("drawer").wheel(x, y, amount, shiftDown(), Fx.millis()); return true; }
		if (gridBox != null && gridBox.hit(x, y) && maxScroll > 0) {
			scrollX = Math.clamp(scrollX - (float) amount * pitch, 0, maxScroll);
			return true;
		}
		return false;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		if (scopeOpen) {
			scopeOpen = false;
			for (int i = 0; i < 2; i++) if (scopeOptions[i] != null && scopeOptions[i].hit(x, y)) pickScope(i);
			return true;
		}
		if (drawer) {
			Scroll sc = scrollArea("drawer");
			for (int i = 0; i < drawerBoxes.size(); i++) if (drawerBoxes.get(i).hit(x, y) && sc.visible(x, y) && i < drawerShown.size()) { putIn(drawerShown.get(i)); return true; }
			if (folderBox != null && folderBox.hit(x, y)) {
				try { com.mojang.blaze3d.Blaze3D.openPath(Minecraft.getInstance().getResourcePackDirectory()); } catch (RuntimeException ignored) { /* no file manager */ }
				return true;
			}
			if (drawerPanel != null && drawerPanel.hit(x, y)) return true; // inside the drawer
			drawer = false;
			return true;
		}
		if (presetsOpen) {
			for (int i = 0; i < presetBoxes.size(); i++) if (presetBoxes.get(i).hit(x, y)) { pickPreset(i); return true; }
			presetsOpen = false;
			return true;
		}
		if (backBox != null && backBox.hit(x, y)) { leave(); return true; }
		if (retryBox != null && retryBox.hit(x, y)) { PrismRuntime.clearReloadError(); PrismRuntime.reload(); return true; }
		if (restoreBox != null && restoreBox.hit(x, y)) { restorePrevious(); return true; }
		if (detailsBox != null && detailsBox.hit(x, y)) { details = !details; return true; }
		if (holdBox != null && holdBox.hit(x, y)) { holdMouse = true; return true; }
		if (presetBox != null && presetBox.hit(x, y)) { openPresets(); return true; }
		if (saveBox != null && saveBox.hit(x, y)) { saveAsNew(); return true; }
		if (serverBox != null && serverBox.hit(x, y)) { openScope(); return true; }
		if (applyBox != null && applyBox.hit(x, y)) { apply(); return true; }
		if (undoBox != null && undoBox.hit(x, y)) { undoStep(); return true; }
		if (discardBox != null && discardBox.hit(x, y)) { discard(); return true; }
		if (drawerBox != null && drawerBox.hit(x, y)) { openDrawer(); return true; }
		if (takeBox != null && takeBox.hit(x, y)) { takeOut(); return true; }
		if (leftBox != null && leftBox.hit(x, y)) { move(-1); revealColumn = true; return true; }
		if (rightBox != null && rightBox.hit(x, y)) { move(1); revealColumn = true; return true; }
		if (moreLeftBox != null && moreLeftBox.hit(x, y)) { scrollX = Math.max(0, scrollX - Math.max(pitch, trackEnd - col0 - 60)); return true; }
		if (moreRightBox != null && moreRightBox.hit(x, y)) { scrollX = Math.min(maxScroll, scrollX + Math.max(pitch, trackEnd - col0 - 60)); return true; }
		if (tryRow >= 0) { row = tryRow; column = tryCol; choose(tryRow, tryCol); return true; }
		for (int i = 0; i < colBoxes.size(); i++) if (inView(i) && colBoxes.get(i).hit(x, y) && gridBox != null && gridBox.hit(x, y)) { column = i; return true; }
		return false;
	}

	@Override
	protected void release(double x, double y) { holdMouse = false; }

	@Override
	public void removed() {
		if (PrismRuntime.onReloaded != null) PrismRuntime.onReloaded = null;
		super.removed();
	}
}
