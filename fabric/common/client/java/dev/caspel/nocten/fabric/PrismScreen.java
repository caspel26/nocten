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
	private static final float MIN_PITCH = 62, NARROW_PITCH = 46, MAX_PITCH = 71.4f, ROW0 = 93, ROW_STEP = 18;
	/** Focus zones in Tab order: the header, the grid, the focused pack's actions, the bottom bar. */
	private static final int HEADER = 0, GRID = 1, ACTIONS = 2, BAR = 3, ZONES = 4;

	private record Col(String id, String title, String sub, boolean warn, boolean server) {}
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
	private float pitch = MAX_PITCH, col0 = 123, trackEnd, scrollX, maxScroll;
	private final List<Ui.Rect> colBoxes = new ArrayList<>(), presetBoxes = new ArrayList<>(), drawerBoxes = new ArrayList<>();
	private final List<Unused> drawerShown = new ArrayList<>();
	private Ui.Rect presetBox, saveBox, serverBox, holdBox, leftBox, rightBox, takeBox, applyBox, undoBox, discardBox, drawerBox,
		retryBox, restoreBox, detailsBox, folderBox, gridBox;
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
	private float[] center(Ui.Rect r) { return r == null ? null : new float[] {ox + r.x() + r.w() / 2, r.y() + r.h() / 2}; }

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
			cols.add(new Col(id, game ? "Default" : p.getTitle().getString(), game ? "Game" : note != null ? note : sub(id), note != null, false));
		}
		if (server != null) cols.add(new Col(server.getId(), "Server pack", "Locked", false, true));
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

	private static String sub(String id) {
		String r = resolution.get(id);
		if (!brings.containsKey(id)) return "Scanning…";
		if (unreadable.contains(id)) return "Unreadable";
		Set<Kind> k = brings.getOrDefault(id, Set.of());
		if (r != null) return r;
		if (k.size() == 1) return k.iterator().next().label();
		return k.isEmpty() ? "Other files" : k.size() + " kinds";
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

	private float colX(int i) { return col0 + i * pitch - scrollX; }

	/** Gu centre of a row's diamond under a column (for the game test's real mouse clicks). */
	public float[] cell(int kind, String packTitle) {
		for (int i = 0; i < cols.size(); i++) if (cols.get(i).title().equals(packTitle)) return new float[] {ox + colX(i), ROW0 + kind * ROW_STEP};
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

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		PrismRuntime.tick();
		Themes.Colors c = Ui.colors();
		if (holding()) { // "Hold to see the world": say whether the world shows the draft yet
			if (PrismRuntime.needsReload(draft)) {
				String s = changes() > 0 || PrismRuntime.needsReload(draft) ? "The world still shows " + (PrismRuntime.applied() == null ? "your own packs" : PrismRuntime.applied().name())
					+ ". Apply and reload to see the new mix." : null;
				if (s != null) {
					float w = Ui.width(s, Ui.STRONG, Ui.BODY) + 16;
					Ui.panel(g, W / 2 - w / 2, 12, w, 16);
					Ui.textCenter(g, s, W / 2, 16.4f, Ui.BODY, Ui.WHITE, Ui.STRONG);
				}
			}
			return;
		}
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		// a content-sized surface (spec 1): at most MAX_W wide, centred on wide windows
		float full = W;
		ox = Math.max(0, (full - MAX_W) / 2);
		W = Math.min(full, MAX_W);
		g.pose().pushMatrix();
		g.pose().translate(ox, 0);
		mx -= ox;
		try { paintCentred(g, c); } finally { W = full; mx += ox; g.pose().popMatrix(); }
	}

	/** Horizontal offset of the centred surface, and its widest. */
	private float ox;
	private static final float MAX_W = 720;

	private void paintCentred(GuiGraphicsExtractor g, Themes.Colors c) {
		// narrow and near-square windows: thinner margins, a narrower "what you see" column and closer pack columns, so
		// at least two packs stand side by side; the rest scroll sideways and a column is drawn whole or not at all
		boolean narrow = W < 480;
		float left = narrow ? 24 : 40, right = W - left;
		col0 = left + 83;
		trackEnd = W - (narrow ? 96 : 120);
		int n = cols.size();
		float avail = trackEnd - 39 - col0;
		pitch = n <= 1 ? 0 : Math.clamp(avail / (n - 1), narrow ? NARROW_PITCH : MIN_PITCH, MAX_PITCH);
		maxScroll = Math.max(0, (n - 1) * pitch - avail);
		// keep the focused column in view
		if (n > 1) {
			float fx = column * pitch;
			if (fx - scrollX < 0) scrollX = fx;
			if (fx - scrollX > avail) scrollX = fx - avail;
		}
		scrollX = Math.clamp(scrollX, 0, maxScroll);
		hover();
		float hp = enterGroup(g, GROUP_HEADER);
		Ui.page(g, "Prism", left, right, 252);
		header(g, c, left, right);
		leave(g, hp);
		float gp = enterGroup(g, GROUP_NAV);
		gridBox = new Ui.Rect(col0 - 36, 56, avail + 72, KINDS.length * ROW_STEP + 40);
		boolean clip = maxScroll > 0;
		if (clip) g.enableScissor(Math.round(col0 - 36), 50, Math.round(trackEnd), Math.round(ROW0 + KINDS.length * ROW_STEP));
		// Columns.
		colBoxes.clear();
		for (int i = 0; i < n; i++) {
			Col col = cols.get(i);
			float x = colX(i);
			boolean on = i == column;
			int titleCol = col.id() == null ? Ui.faint() : on ? Ui.ink() : Ui.dim();
			float limit = Math.min(68, Math.max(40, pitch - 6));
			if ((drawer && x - limit / 2 < left + 230) || (clip && (x < col0 - 1 || x > trackEnd - 35))) {
				colBoxes.add(new Ui.Rect(-100, -100, 0, 0));
				continue;
			}
			if (col.server()) {
				Ui.diamondRing(g, x - 18, 74, 5, Ui.link());
				Ui.diamondRing(g, x - 18, 77, 5, Ui.link());
			}
			// the focused pack's head: ink and its underline; hover: the faint fill; keyboard on the heads: the ring
			Ui.Rect head = new Ui.Rect(x - limit / 2 - 2, 58, limit + 4, 24);
			if (!on && head.hit(mx, my)) Ui.hoverFill(g, head.x(), head.y(), head.w(), head.h(), 1);
			if (on) Ui.underline(g, x - limit * 0.3f, 81.2f, limit * 0.6f, 1);
			if (on && zone != GRID) ring(g, "head", head, true);
			String t = clip(col.title(), limit, T);
			Ui.textCenter(g, t, x, 62.4f, T, titleCol, Ui.STRONG);
			String sub = clip(col.sub(), limit, Ui.SMALL);
			if (col.warn()) { float sw = Ui.width(sub, Ui.STRONG, Ui.SMALL); Ui.protect(g, x - sw / 2, 72f, sw, 7); } // danger text needs a backing (docs/accessibility.md)
			Ui.textCenter(g, sub, x, 72f, Ui.SMALL, col.warn() ? Ui.dangerText() : Ui.dim(), Ui.STRONG);
			colBoxes.add(new Ui.Rect(x - Math.max(18, pitch / 2), 58, Math.max(36, pitch), 24));
		}
		// The focused pack's line, down to the lowest row it supplies.
		int lowest = -1;
		for (int k = 0; k < KINDS.length; k++) if (colOf(shown(k)) == column) lowest = k;
		if (n > 0 && column > 0 && cols.get(column).id() != null) {
			float sx = colX(column);
			Ui.rect(g, sx - 0.35f, 83.4f, 0.7f, (lowest < 0 ? KINDS.length - 1 : lowest) * ROW_STEP + 9.6f, Ui.alpha(0xC0, Ui.fg()));
		}
		// Rows: tracks and markers.
		for (int k = 0; k < KINDS.length; k++) {
			float cy = ROW0 + k * ROW_STEP;
			String win = shown(k);
			int wc = colOf(win);
			Ui.rect(g, col0 - scrollX, cy - 0.35f, trackEnd - col0 + scrollX, 0.7f, Ui.alpha(0x48, Ui.fg()));
			if (wc >= 0) Ui.rect(g, colX(wc), cy - 0.6f, trackEnd - colX(wc), 1.2f, Ui.solid(Ui.thread()));
			for (int i = 0; i < n; i++) {
				float x = colX(i);
				if (clip && (x < col0 - 1 || x > trackEnd - 35)) continue; // a column scrolled out is drawn not at all
				Col col = cols.get(i);
				boolean has = col.id() != null && brings.getOrDefault(col.id(), Set.of()).contains(KINDS[k]);
				boolean focus = k == row && i == column && zone == GRID;
				boolean lockedCol = col.id() != null && locked.contains(col.id()) && !"vanilla".equals(col.id());
				if (i == wc) {
					Ui.diamond(g, x, cy, 10.4f, Ui.alpha(Ui.shade(0.6f), c.shadow()));
					Ui.diamond(g, x, cy, 8, Ui.solid(Ui.mix(Ui.thread(), 0xFFFFFF, 0.12f)));
					Ui.diamondRing(g, x, cy, 8, Ui.WHITE);
				} else if (has || (i == 0 && col.id() != null)) {
					Ui.diamond(g, x, cy, 5, Ui.solid(Ui.ground()));
					Ui.diamondRing(g, x, cy, 5, lockedCol ? Ui.alpha(0x80, Ui.fg()) : Ui.alpha(0xE0, Ui.fg()));
					if (lockedCol) Ui.rect(g, x - 0.4f, cy - 0.4f, 0.8f, 0.8f, Ui.alpha(0xC0, Ui.fg()));
				}
				// unavailable: no marker at all
				float fr = anim("cellfocus" + k + "_" + i, focus && keyboard || (tryRow == k && tryCol == i) ? 1 : 0, Ui.FOCUS_MS, false);
				if (fr > 0.01f) Ui.diamondRing(g, x, cy, 12, Ui.alpha(fr, Ui.focusColor()));
			}
		}
		if (clip) g.disableScissor();
		if (maxScroll > 0) { // sideways scroll: arrows at the pinned edges
			if (scrollX > 0.5f) Ui.textCenter(g, "‹", col0 - 6, 82.4f, 1.1f, Ui.link(), Ui.STRONG);
			if (scrollX < maxScroll - 0.5f) Ui.textCenter(g, "›", trackEnd + 6, 82.4f, 1.1f, Ui.link(), Ui.STRONG);
			float tw = trackEnd - col0, kx = col0 + tw * (scrollX / (maxScroll + tw)), kw = tw * tw / (maxScroll + tw);
			Ui.rect(g, col0, 87, tw, Ui.hair(g, 0.6f), Ui.alpha(0x30, Ui.fg()));
			Ui.rect(g, kx, 86.6f, kw, 1.4f, Ui.alpha(0x90, Ui.thread()));
		}
		if (n > 0 && !cols.getLast().server()) {
			// no server pack: a quiet placeholder column head, in the same two lines as the packs' heads
			float sx = trackEnd + 5 + 38;
			Ui.textCenter(g, "Server pack", sx, 62.4f, T, Ui.dim(), Ui.STRONG);
			Ui.textCenter(g, "None", sx, 72f, Ui.SMALL, Ui.alpha(0.7f, Ui.dim()), Ui.STRONG);
		}
		// Pinned: asset names on the left, what you see on the right.
		for (int k = 0; k < KINDS.length; k++) {
			float cy = ROW0 + k * ROW_STEP;
			String win = shown(k);
			boolean differs = !java.util.Objects.equals(win, appliedWinner(k));
			Ui.text(g, KINDS[k].label(), left, cy - 3.9f, T, Ui.ink(), Ui.STRONG);
			if (differs) Ui.diamond(g, left - 6, cy, 4, Ui.solid(c.selection())); // pending for this kind
			float lx = trackEnd + 5.7f;
			if (THUMBS[k].length > 0 && win != null) {
				if (k == 0) {
					drawTex(g, texture(win, THUMBS[k][0]), lx, cy - 4.5f, 22, 9, 0x79C05A);
				} else {
					for (String path : THUMBS[k]) { drawTex(g, texture(win, path), lx + 0.6f, cy - 4.5f, 9, 9, 0xFFFFFF); lx += 11.6f; }
				}
			}
			lx = trackEnd + 34;
			if (tryRow == k) { // a preview, not a choice (audit #31): a tag on the end of the row's thread
				float pw = Ui.width("Preview", Ui.STRONG, Ui.SMALL) + 6, px = trackEnd - pw - 2;
				Ui.glassShape(g, px, cy - 5, pw, 10, Ui.alpha(0xE0, c.selection()), 0);
				Ui.text(g, "Preview", px + 3, cy - 3.1f, Ui.SMALL, Ui.solid(c.background()), Ui.STRONG);
			}
			Ui.text(g, clip(title(win), right - lx, T), lx, cy - 3.9f, T, Ui.ink(), Ui.STRONG);
		}
		leave(g, gp);
		float fp = enterGroup(g, GROUP_CONTENT);
		footer(g, c, left, right);
		bar(g, c, left, right);
		leave(g, fp);
		if (presetsOpen) presets(g, c);
		if (drawer) drawer(g, c, left);
		if (scopeOpen) scopeMenu(g);
		else cellTooltip(g);
	}

	private void header(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		String preset = Ui.fitLabel(draft.name(), Ui.TITLE, Ui.H2, Math.min(120, W * 0.17f));
		float tw = Ui.section(g, preset, left, 43);
		Ui.caret(g, left + tw + 7, 47.6f, 6, Ui.solid(Ui.thread()));
		presetBox = new Ui.Rect(left - 2, 40, tw + 14, 16);
		ring(g, "preset", presetBox, zone == HEADER && item == 0);
		float x = left + tw + 18;
		float sw = Ui.actionLink(g, "Save as new", x, 45.4f, T, saveBox != null && saveBox.hit(mx, my));
		saveBox = new Ui.Rect(x - 3, 42, sw + 6, 14);
		ring(g, "save", saveBox, zone == HEADER && item == 1);
		x += sw + 12;
		String srv = PrismRuntime.server();
		boolean onServer = srv != null && draft.name().equals(PrismRuntime.store().server(srv));
		// the hold hint keeps clear of the links before it: shorter words on a narrow window
		String holdLabel = "Hold to see the world";
		for (String l : new String[] {"Hold to see the world", "See the world", "World"}) { holdLabel = l; if (x + Ui.keycapsWidth("H", l) + 8 <= right) break; }
		float hw = Ui.keycapsWidth("H", holdLabel);
		serverBox = null;
		if (srv != null) {
			x += Ui.text(g, "Mix applies to", x, 45.4f, T, Ui.dim(), Ui.STRONG) + 6;
			String scope = Ui.fitLabel(onServer ? srv : "Everywhere", Ui.STRONG, T, Math.max(32, right - hw - x - 22));
			serverBox = Ui.dropdown(g, x, 45.4f, scope, T);
			ring(g, "server", serverBox, zone == HEADER && item == 2);
		} else scopeOpen = false;
		Ui.keycap(g, right - hw, 45.4f, "H", holdLabel);
		holdBox = new Ui.Rect(right - hw - 3, 42, hw + 6, 14);
		ring(g, "hold", holdBox, zone == HEADER && item == 3);
	}

	private void footer(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		float y = 201.6f;
		Col col = cols.isEmpty() ? null : cols.get(column);
		leftBox = rightBox = takeBox = null;
		if (col != null) {
			float hw = Ui.text(g, clip(col.title(), 160, 1.02f), left, y, 1.02f, Ui.WHITE, Ui.TITLE);
			StringBuilder sees = new StringBuilder();
			List<String> kinds = new ArrayList<>();
			for (int k = 0; k < KINDS.length; k++) if (col.id() != null && col.id().equals(shown(k))) kinds.add(KINDS[k].label().toLowerCase(Locale.ROOT));
			for (int i = 0; i < kinds.size(); i++) sees.append(i == 0 ? "" : i == kinds.size() - 1 ? " and " : ", ").append(kinds.get(i));
			String line = col.id() == null ? "This world has no server pack." : kinds.isEmpty() ? "Everything it brings is covered by a pack above it." : "You see its " + sees + ".";
			Ui.text(g, line, left + hw + 6, y + 1.6f, T, Ui.ink(), Ui.STRONG);
			boolean movable = col.id() != null && !locked.contains(col.id()) && !PrismRuntime.reloading();
			float tw = Ui.width("Remove pack", Ui.STRONG, T);
			takeBox = movable ? new Ui.Rect(right - tw - 3, y - 1, tw + 6, 14) : null;
			leftBox = movable ? new Ui.Rect(right - tw - 52, y - 1, 13, 14) : null;
			rightBox = movable ? new Ui.Rect(right - tw - 35, y - 1, 13, 14) : null;
			if (movable) { Ui.quietFill(g, takeBox, takeBox.hit(mx, my), pressed(takeBox)); Ui.quietFill(g, leftBox, leftBox.hit(mx, my), pressed(leftBox)); Ui.quietFill(g, rightBox, rightBox.hit(mx, my), pressed(rightBox)); }
			Ui.text(g, "Remove pack", right - tw, y + 2.2f, T, movable ? Ui.link() : Ui.faint(), Ui.STRONG);
			Ui.text(g, "→", right - tw - 32, y + 2.2f, T, movable ? Ui.link() : Ui.faint(), Ui.STRONG);
			Ui.text(g, "←", right - tw - 49, y + 2.2f, T, movable ? Ui.link() : Ui.faint(), Ui.STRONG);
			ring(g, "aleft", new Ui.Rect(right - tw - 51, y, 11, 12), zone == ACTIONS && item == 0);
			ring(g, "aright", new Ui.Rect(right - tw - 34, y, 11, 12), zone == ACTIONS && item == 1);
			ring(g, "atake", new Ui.Rect(right - tw - 1, y, tw + 2, 12), zone == ACTIONS && item == 2);
		}
		Ui.hairline(g, left, 217.4f, right - left);
	}

	/** The bottom bar: the drawer button, the draft's state and its actions, the legend, the before / after summary. */
	private void bar(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		float uy = 223.6f;
		String nb = "Not in use (" + unused.size() + ")";
		drawerBox = Ui.dropdown(g, left, uy, nb, T);
		ring(g, "drawer", drawerBox, zone == BAR && item == 0);
		applyBox = undoBox = discardBox = null;
		int changes = changes();
		boolean reloading = PrismRuntime.reloading();
		if (reloading) Ui.textRight(g, "Reloading… edits wait until it ends", right, uy, T, Ui.dim(), Ui.STRONG);
		else if (scanning()) Ui.textRight(g, "Scanning packs…", right, uy, T, Ui.dim(), Ui.STRONG);
		else if (changes > 0 || PrismRuntime.needsReload(draft)) {
			String s = "Apply and reload";
			float w = Ui.width(s, Ui.STRONG, T) + 14, x = right - w;
			applyBox = new Ui.Rect(x, uy - 3.5f, w, 14);
			Ui.button(g, applyBox, s, true, false, applyBox.hit(mx, my), pressed(applyBox), T);
			ring(g, "apply", applyBox, zone == BAR && item == 3);
			float ax = x - 10;
			if (changes > 0) {
				float dw = Ui.width("Discard", Ui.STRONG, T);
				discardBox = new Ui.Rect(ax - dw - 3, uy - 3, dw + 6, 14);
				Ui.actionLink(g, "Discard", ax - dw, uy, T, discardBox.hit(mx, my));
				ring(g, "discard", discardBox, zone == BAR && item == 2);
				ax -= dw + 10;
			}
			if (!undo.isEmpty()) {
				float vw = Ui.width("Undo", Ui.STRONG, T);
				undoBox = new Ui.Rect(ax - vw - 3, uy - 3, vw + 6, 14);
				Ui.actionLink(g, "Undo", ax - vw, uy, T, undoBox.hit(mx, my));
				ring(g, "undo", undoBox, zone == BAR && item == 1);
				ax -= vw + 10;
			}
			String st = changes > 0 ? changes + (changes == 1 ? " change pending" : " changes pending") : "Saved, not applied yet";
			float sw = Ui.width(st, Ui.STRONG, T);
			Ui.diamond(g, ax - sw - 6, uy + 4.4f, 5, Ui.solid(c.selection()));
			Ui.text(g, st, ax - sw, uy, T, Ui.ink(), Ui.STRONG);
		} else {
			String hint = keyboard ? "Arrows move · Enter keeps · I adds a pack · R applies" : "Point at an empty diamond to preview it, click to keep it.";
			Ui.textRight(g, hint, right, uy, T, Ui.dim(), Ui.STRONG);
		}
		// Before / after: what the world shows now and what Apply would show (audit #31).
		float sy = uy + 14;
		StringBuilder diff = new StringBuilder();
		int shownDiffs = 0;
		for (int k = 0; k < KINDS.length; k++) {
			String now = appliedWinner(k), next = draft.winner(KINDS[k], inUse, locked, brings);
			if (java.util.Objects.equals(now, next)) continue;
			if (shownDiffs++ < 3) diff.append(diff.isEmpty() ? "" : " · ").append(KINDS[k].label()).append(": ").append(title(now)).append(" → ").append(title(next));
		}
		if (shownDiffs > 3) diff.append(" · +").append(shownDiffs - 3);
		if (!diff.isEmpty()) Ui.text(g, clip(diff.toString(), right - left - 150, Ui.SMALL), left, sy, Ui.SMALL, Ui.dim(), Ui.STRONG);
		legend(g, c, right, sy);
		// A failed reload stays on screen until dealt with (audit #05).
		retryBox = restoreBox = detailsBox = null;
		String err = PrismRuntime.reloadError();
		if (err != null) {
			float ey = sy + 13, ew = right - left;
			List<String> lines = details ? Ui.wrap(err, Ui.STRONG, Ui.SMALL, ew - 20) : List.of();
			float eh = 17 + lines.size() * 8.6f;
			Ui.popover(g, left, ey, ew, eh);
			Ui.diamond(g, left + 7, ey + 8.5f, 5, Ui.solid(c.danger()));
			Ui.text(g, "The reload failed; the previous mix is still in use.", left + 14, ey + 4.6f, Ui.BODY, Ui.dangerText(), Ui.STRONG);
			float bx = left + ew - 8;
			String[] labels = {"Details", "Restore previous", "Retry"};
			Ui.Rect[] boxes = new Ui.Rect[3];
			for (int i = 0; i < 3; i++) {
				float w = Ui.width(labels[i], Ui.STRONG, Ui.BODY);
				bx -= w;
				boxes[i] = new Ui.Rect(bx - 3, ey + 1, w + 6, 14);
				Ui.actionLink(g, labels[i], bx, ey + 4.6f, Ui.BODY, boxes[i].hit(mx, my));
				bx -= 12;
			}
			detailsBox = boxes[0]; restoreBox = boxes[1]; retryBox = boxes[2];
			float ly = ey + 16;
			for (String l : lines) { Ui.text(g, l, left + 14, ly, Ui.SMALL, Ui.dim(), Ui.STRONG); ly += 8.6f; }
		} else if (PrismRuntime.lastError != null) Ui.text(g, PrismRuntime.lastError, left, sy + 13, Ui.SMALL, Ui.dangerText(), Ui.STRONG);
	}

	/** The three marker states, small, right-aligned (an empty cell has no marker and needs no key). */
	private void legend(GuiGraphicsExtractor g, Themes.Colors c, float right, float y) {
		float x = right;
		String[] labels = {"focus", "in use", "available"};
		for (int i = labels.length - 1; i >= 0; i--) {
			float w = Ui.width(labels[i], Ui.STRONG, Ui.SMALL);
			x -= w;
			Ui.text(g, labels[i], x, y, Ui.SMALL, Ui.dim(), Ui.STRONG);
			float mx0 = x - 6, my0 = y + 3.4f;
			switch (i) {
				case 0 -> Ui.diamondRing(g, mx0, my0, 8, Ui.focusColor()); // focus: the ring, as on the grid
				case 1 -> { Ui.diamond(g, mx0, my0, 6, Ui.solid(Ui.thread())); Ui.diamondRing(g, mx0, my0, 6, Ui.WHITE); }
				case 2 -> { Ui.diamond(g, mx0, my0, 4.4f, Ui.solid(Ui.ground())); Ui.diamondRing(g, mx0, my0, 4.4f, Ui.alpha(0xE0, Ui.fg())); }
				default -> { }
			}
			x -= 14;
		}
	}

	/** After 160 ms on a cell: which pack supplies that kind, and what a click does (audit #29). */
	private void cellTooltip(GuiGraphicsExtractor g) {
		if (tryRow < 0 || presetsOpen || drawer) return;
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
		Ui.tooltip(g, s, colX(tryCol) + 8, ROW0 + tryRow * ROW_STEP + 8, 150, Math.min(1, (held - 160) / 120f), W);
	}

	private void presets(GuiGraphicsExtractor g, Themes.Colors c) {
		presetBoxes.clear();
		List<PrismMix> all = PrismRuntime.store().presets();
		float a = anim("presets", 1, Ui.DROPDOWN_MS, false);
		float x = presetBox.x(), y = presetBox.y() + 18 - (1 - a) * (Ui.reducedMotion() ? 0 : 4), w = 110, h = all.size() * 13 + 6;
		Ui.popover(g, x, y, w, h);
		for (int i = 0; i < all.size(); i++) {
			float cy = y + 9.5f + i * 13;
			Ui.Rect b = new Ui.Rect(x + 2, cy - 6.5f, w - 4, 13);
			Ui.menuItem(g, b, all.get(i).name(), all.get(i).name().equals(draft.name()), b.hit(mx, my) || i == presetFocus);
			presetBoxes.add(b);
		}
	}

	/** Packs not in use: searchable, scrollable, with icon, resolution, compatibility and source (audit #30). */
	private void drawer(GuiGraphicsExtractor g, Themes.Colors c, float left) {
		drawerBoxes.clear();
		drawerShown.clear();
		String q = drawerQuery.toLowerCase(Locale.ROOT).strip();
		for (Unused u : unused) if (q.isEmpty() || (u.title() + " " + u.id()).toLowerCase(Locale.ROOT).contains(q)) drawerShown.add(u);
		float a = anim("drawer", 1, Ui.DROPDOWN_MS, false);
		float w = 230, h = 156, x = left - 4, y = 218 - h - (1 - (float) dev.caspel.nocten.core.Ease.outCubic(a)) * (Ui.reducedMotion() ? 0 : dev.caspel.nocten.core.MenuMotion.POPOVER_TRAVEL);
		Ui.popover(g, x, y, w, h);
		Ui.text(g, "Not in use", x + 8, y + 7, Ui.BODY, Ui.ink(), Ui.TITLE);
		Ui.textRight(g, "Click or Enter to add", x + w - 8, y + 7.8f, Ui.SMALL, Ui.dim(), Ui.STRONG);
		Ui.field(g, x + 7, y + 19, w - 14, 15, drawerQuery, "Search " + unused.size() + " packs", true, drawerQuery.length(), false, T);
		float ly = y + 39, rowH = 17;
		int visible = 5;
		drawerFocus = Math.clamp(drawerFocus, 0, Math.max(0, drawerShown.size() - 1));
		if (drawerFocus < drawerScroll) drawerScroll = drawerFocus;
		if (drawerFocus >= drawerScroll + visible) drawerScroll = drawerFocus - visible + 1;
		drawerScroll = Math.clamp(drawerScroll, 0, Math.max(0, drawerShown.size() - visible));
		if (drawerShown.isEmpty()) {
			Ui.paragraph(g, unused.isEmpty() ? "No other packs. Put resource packs in the resource packs folder and they appear here."
				: "No pack matches \"" + drawerQuery + "\".", x + 10, ly + 6, Ui.BODY, w - 20, 10.5f, Ui.dim(), Ui.STRONG);
		}
		for (int i = drawerScroll; i < Math.min(drawerShown.size(), drawerScroll + visible); i++) {
			Unused u = drawerShown.get(i);
			Ui.Rect r = new Ui.Rect(x + 4, ly, w - 8, rowH - 1);
			boolean on = i == drawerFocus;
			Ui.hoverFill(g, r.x(), r.y(), r.w(), r.h(), on || r.hit(mx, my) ? 1 : 0);
			if (on) Ui.selectBar(g, r.x() + 1, r.y() + r.h() / 2, 1);
			Tex icon = icons.get(u.id());
			if (icon != null) drawTex(g, icon, x + 8, ly + 2, 12, 12, 0xFFFFFF);
			else Ui.diamondRing(g, x + 14, ly + 8, 7, Ui.alpha(0x80, Ui.fg()));
			Ui.text(g, clip(u.title(), w - 120, T), x + 25, ly + 1.4f, T, u.note() == null ? Ui.ink() : Ui.dim(), Ui.STRONG);
			String meta = String.join(" · ", java.util.stream.Stream.of(resolution.get(u.id()), u.note(), u.source()).filter(java.util.Objects::nonNull).toList());
			Ui.text(g, clip(meta, w - 40, Ui.SMALL), x + 25, ly + 9.4f, Ui.SMALL, u.note() != null ? Ui.dangerText() : Ui.faint(), Ui.STRONG);
			drawerBoxes.add(r);
			ly += rowH;
		}
		while (drawerBoxes.size() < drawerShown.size() - drawerScroll && drawerBoxes.size() < visible) drawerBoxes.add(new Ui.Rect(-99, -99, 0, 0));
		if (drawerShown.size() > visible) Ui.textRight(g, (drawerScroll + 1) + "–" + Math.min(drawerShown.size(), drawerScroll + visible) + " of " + drawerShown.size(),
			x + w - 8, y + h - 12, Ui.SMALL, Ui.faint(), Ui.STRONG);
		Ui.icon2(g, "folder", x + 8, y + h - 13.5f, 8, Ui.link());
		float fw = Ui.text(g, "Open resource packs folder", x + 19, y + h - 12.4f, Ui.SMALL, Ui.link(), Ui.STRONG);
		folderBox = new Ui.Rect(x + 6, y + h - 15, fw + 16, 12);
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

	private void scopeMenu(GuiGraphicsExtractor g) {
		float w = 224, x = Math.min(serverBox.x(), W - w - 12);
		Ui.popover(g, x, 58, w, 86);
		String srv = PrismRuntime.server();
		boolean fixed = draft.name().equals(PrismRuntime.store().server(srv));
		for (int i = 0; i < 2; i++) {
			float cy = 70 + i * 20;
			scopeOptions[i] = new Ui.Rect(x + 4, cy - 9, w - 8, i == 0 ? 18 : 59);
			// the option in effect has the thread bar; the focused one the fill
			boolean chosen = fixed == (i == 1), focus = scopeFocus == i || scopeOptions[i].hit(mx, my);
			Ui.hoverFill(g, x + 4, cy - 9, w - 8, 18, focus ? 1 : 0);
			if (chosen) Ui.selectBar(g, x + 5, cy, 1);
			Ui.text(g, Ui.fitLabel(i == 0 ? "Everywhere" : "Only on this server", Ui.STRONG, T, w - 23), x + 12, cy - 4, T,
					chosen || focus ? Ui.ink() : Ui.dim(), Ui.STRONG);
		}
		serverCards().identity(g, srv, x + 12, 99, w - 24);
		Ui.chip(g, serverCards().last(srv), x + 12, 130, 116, false, "clock");
		Ui.chip(g, serverCards().profile(srv), x + 132, 130, 80, false, "shift");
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
		if (mx < col0 - 36 || mx > trackEnd + 4) return;
		for (int k = 0; k < KINDS.length; k++) {
			float cy = ROW0 + k * ROW_STEP;
			if (Math.abs(my - cy) > 6) continue;
			for (int i = 0; i < cols.size(); i++) if (Math.abs(mx - colX(i)) <= 6 && cols.get(i).id() != null) { tryRow = k; tryCol = i; }
		}
		if (tryRow * 100 + tryCol != was) tryingSince = System.currentTimeMillis();
	}

	/** Leaves: with pending changes it asks first (audit #31). */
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
			if (presetsOpen) narrateFocus(PrismRuntime.store().presets().get(presetFocus).name());
			return true;
		}
		int n = cols.size();
		if (ctrl(mods)) {
			switch (key) {
				case 'Z' -> { if (shift(mods)) redoStep(); else undoStep(); return true; }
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
				if (zone == HEADER && item == 2 && serverBox == null) item += dir;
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
			case 263 -> { if (shift(mods)) move(-1); else column = Math.floorMod(column - 1, n); }
			case 262 -> { if (shift(mods)) move(1); else column = Math.floorMod(column + 1, n); }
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
		drawerScroll = 0;
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		x -= ox;
		if (drawer) { drawerFocus = Math.clamp(drawerFocus - (int) Math.signum(amount), 0, Math.max(0, drawerShown.size() - 1)); return true; }
		if (gridBox != null && gridBox.hit(x, y) && maxScroll > 0) {
			column = Math.clamp(column - (int) Math.signum(amount), 0, cols.size() - 1);
			return true;
		}
		return false;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		x -= ox;
		if (button != LEFT) return false;
		if (scopeOpen) {
			scopeOpen = false;
			for (int i = 0; i < 2; i++) if (scopeOptions[i] != null && scopeOptions[i].hit(x, y)) pickScope(i);
			return true;
		}
		if (drawer) {
			for (int i = 0; i < drawerBoxes.size(); i++) if (drawerBoxes.get(i).hit(x, y) && drawerScroll + i < drawerShown.size()) { putIn(drawerShown.get(drawerScroll + i)); return true; }
			if (folderBox != null && folderBox.hit(x, y)) {
				try { com.mojang.blaze3d.Blaze3D.openPath(Minecraft.getInstance().getResourcePackDirectory()); } catch (RuntimeException ignored) { /* no file manager */ }
				return true;
			}
			if (x < 31 + 230 && y > 218 - 156 && y < 218) return true; // inside the drawer
			drawer = false;
			return true;
		}
		if (presetsOpen) {
			for (int i = 0; i < presetBoxes.size(); i++) if (presetBoxes.get(i).hit(x, y)) { pickPreset(i); return true; }
			presetsOpen = false;
			return true;
		}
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
		if (leftBox != null && leftBox.hit(x, y)) { move(-1); return true; }
		if (rightBox != null && rightBox.hit(x, y)) { move(1); return true; }
		if (tryRow >= 0) { row = tryRow; column = tryCol; choose(tryRow, tryCol); return true; }
		for (int i = 0; i < colBoxes.size(); i++) if (colBoxes.get(i).hit(x, y) && x > col0 - 36 && x < trackEnd) { column = i; return true; }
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
