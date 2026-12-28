package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.caspel.nocten.core.PrismMix;
import dev.caspel.nocten.core.PrismMix.Kind;
import dev.caspel.nocten.core.PrismStore;
import dev.caspel.nocten.core.Themes;
import java.io.InputStream;
import java.util.ArrayList;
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
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * Prism as in ui/07-prism.png: the packs in use as columns (the game on the left, the server pack, locked, on the
 * right), one row per kind of asset. The large diamond on a row is the pack you see for that kind; point at another
 * pack's diamond to try it, press to keep it. The choice is a Prism mix (core {@link PrismMix}), applied by
 * {@link PrismRuntime} on the client's resource reload: the player's pack list and options.txt are never edited.
 */
public final class PrismScreen extends Canvas {
	/** Text size of ui/07 and ui/09, measured on the references (about 7.8 gu cap-to-descender). */
	private static final float T = 0.82f;
	private static final Kind[] KINDS = Kind.values();
	/** Mini previews per row (ui/07): real textures from the pack that supplies the row. */
	private static final String[][] THUMBS = {{"textures/block/grass_block_top.png"}, {"textures/item/diamond_sword.png", "textures/item/potion.png"},
		{"textures/gui/sprites/hud/heart/full.png", "textures/gui/sprites/hud/food_full.png"}, {}, {}, {}};

	private record Col(String id, String title, String sub, boolean warn, boolean server) {}
	private record Tex(int w, int h, int[] argb) {}

	private PackRepository repo;
	private PrismMix mix;
	private List<String> inUse = List.of();
	private Set<String> locked = Set.of();
	private final List<Col> cols = new ArrayList<>();
	private final List<String[]> unused = new ArrayList<>(); // id, label, note
	// Pack facts, read off the render thread (scanAsync) and kept until the next resource reload. Only touched on the
	// render thread: background scans hand their results back through Minecraft.execute.
	private static final Map<String, Set<Kind>> brings = new HashMap<>();
	private static final Map<String, String> resolution = new HashMap<>();
	private static final Map<String, java.util.Optional<String>> compat = new HashMap<>();
	private static final Map<String, java.util.Optional<Tex>> textures = new HashMap<>();
	/** Pack ids being scanned now, the cache generation (a reload starts a new one), and how many scans ran. */
	private static final Set<String> pending = new HashSet<>();
	private static int generation, scans;
	private record Facts(String id, Set<Kind> kinds, int resolution, String compat, Map<String, Tex> textures) {}
	private boolean built;

	private int column, row;
	/** "Try": the diamond under the mouse, shown as if chosen (row, column), or -1. */
	private int tryRow = -1, tryCol = -1;
	private boolean presetsOpen, holdMouse, reloading;
	private float pitch = 71.4f, col0 = 123, trackEnd;
	private final List<Ui.Rect> colBoxes = new ArrayList<>(), unusedBoxes = new ArrayList<>(), presetBoxes = new ArrayList<>();
	private Ui.Rect presetBox, saveBox, serverBox, holdBox, leftBox, rightBox, takeBox, reloadBox;

	public PrismScreen() { this(null); }

	public PrismScreen(Screen parent) { super("Nocten Prism", parent); }

	/** Built once when the screen opens; a resize (which runs init again) keeps the columns and never rescans. */
	@Override
	protected void init() {
		super.init();
		if (!built) { built = true; rebuild(); }
	}

	/** Test hooks: true while packs are being read in the background, and how many background scans have run. */
	public static boolean scanning() { return !pending.isEmpty(); }
	public static int scans() { return scans; }

	/** Re-reads the repository and the mix (on open, after a reload, after every change). */
	private void rebuild() {
		Minecraft mc = Minecraft.getInstance();
		repo = mc.getResourcePackRepository();
		mix = PrismRuntime.effective();
		List<String> selected = PrismRuntime.selectedIds(repo);
		locked = PrismRuntime.lockedIds(repo);
		inUse = mix.inUse(selected, locked, new HashSet<>(repo.getAvailableIds()));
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
		cols.add(new Col(server == null ? null : server.getId(), "Server pack", "Locked", false, true));
		unused.clear();
		for (Pack p : repo.getAvailablePacks()) {
			if (inUse.contains(p.getId()) || PrismRuntime.locked(p)) continue;
			if (!compat.containsKey(p.getId())) need.put(p.getId(), p);
			String note = cachedCompat(p.getId());
			unused.add(new String[] {p.getId(), p.getTitle().getString(), note});
		}
		column = 0;
		for (int i = 0; i < cols.size(); i++) if (cols.get(i).id() != null && cols.get(i).id().equals(focusId)) column = i;
		if (focusId == null) column = Math.max(0, cols.size() - 2);
		scanAsync(need.values());
	}

	private static String cachedCompat(String id) { return compat.getOrDefault(id, java.util.Optional.empty()).orElse(null); }

	/**
	 * Reads what each pack brings, its resolution, its format range and the preview textures on the IO pool, never on
	 * the render thread, and only for packs not read since the last reload. The screen shows "Scanning packs" meanwhile
	 * and rebuilds when the results are in.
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
			for (Pack p : todo) out.add(facts(p));
			return out;
		}, net.minecraft.util.Util.ioPool()).whenComplete((facts, error) -> mc.execute(() -> {
			if (gen != generation) return; // a reload cleared the caches meanwhile; that scan is stale
			for (Pack p : todo) pending.remove(p.getId());
			if (facts != null) for (Facts f : facts) {
				brings.put(f.id(), f.kinds());
				if (f.resolution() > 0) resolution.put(f.id(), f.resolution() + "×");
				compat.put(f.id(), java.util.Optional.ofNullable(f.compat()));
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
		return new Facts(p.getId(), k, res[0], c, tex);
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
	/** The pack id you see for this kind (with the tried diamond, if any). */
	private String shown(int k) {
		if (tryRow == k && tryCol >= 0 && tryCol < cols.size() && cols.get(tryCol).id() != null)
			return mix.choose(KINDS[k], cols.get(tryCol).id()).winner(KINDS[k], inUse, locked, brings);
		return mix.winner(KINDS[k], inUse, locked, brings);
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

	private static String clip(String s, float maxW) {
		if (Ui.width(s, Ui.STRONG) <= maxW) return s;
		while (s.length() > 1 && Ui.width(s + "…", Ui.STRONG) > maxW) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	/** Gu centre of a row's diamond under a column (for the game test's real mouse clicks). */
	public float[] cell(int kind, String packTitle) {
		for (int i = 0; i < cols.size(); i++) if (cols.get(i).title().equals(packTitle)) return new float[] {col0 + i * pitch, 93 + kind * 18};
		return null;
	}

	private boolean holding() {
		return holdMouse || InputConstants.isKeyDown(InputConstants.KEY_H);
	}

	@Override
	protected boolean blurWorld() { return !holding(); }

	// ---- drawing ----
	@Override
	protected void paint(GuiGraphicsExtractor g) {
		if (holding()) return; // "Hold to see the world"
		Themes.Colors c = Ui.colors();
		Ui.veil(g, W, H, 0x50);
		float left = 35, right = W - 35;
		trackEnd = W - 120;
		int n = cols.size();
		pitch = n <= 1 ? 0 : Math.min(71.4f, (trackEnd - 39 - col0) / (n - 1));
		hover();
		header(g, c, left, right);
		// Columns.
		colBoxes.clear();
		for (int i = 0; i < n; i++) {
			Col col = cols.get(i);
			float x = col0 + i * pitch;
			boolean on = i == column;
			Ui.textCenter(g, clip(col.title(), Math.max(40, pitch - 4)), x, 62.4f, T, on ? Ui.link() : Ui.WHITE, Ui.STRONG);
			Ui.textCenter(g, col.sub(), x, 72f, 0.78f, col.warn() ? Ui.solid(c.dangerText()) : Ui.dim(), Ui.STRONG);
			colBoxes.add(new Ui.Rect(x - Math.max(18, pitch / 2), 58, Math.max(36, pitch), 24));
		}
		// The focused pack's line, down to the lowest row it supplies.
		int lowest = -1;
		for (int k = 0; k < KINDS.length; k++) if (colOf(shown(k)) == column) lowest = k;
		if (n > 0 && column > 0) {
			float sx = col0 + column * pitch;
			Ui.rect(g, sx - 0.35f, 83.4f, 0.7f, (lowest < 0 ? KINDS.length - 1 : lowest) * 18 + 9.6f, Ui.alpha(0xC0, 0xFFFFFF));
		}
		// Rows.
		for (int k = 0; k < KINDS.length; k++) {
			float cy = 93 + k * 18;
			Ui.text(g, KINDS[k].label(), left, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
			String win = shown(k);
			int wc = colOf(win);
			Ui.rect(g, col0, cy - 0.35f, trackEnd - col0, 0.7f, Ui.alpha(0x48, 0xFFFFFF));
			if (wc >= 0) Ui.rect(g, col0 + wc * pitch, cy - 0.6f, trackEnd - col0 - wc * pitch, 1.2f, Ui.solid(c.structure()));
			for (int i = 0; i < n; i++) {
				float x = col0 + i * pitch;
				Col col = cols.get(i);
				boolean has = col.id() != null && brings.getOrDefault(col.id(), Set.of()).contains(KINDS[k]);
				boolean focus = k == row && i == column;
				if (i == wc) {
					Ui.diamond(g, x, cy, 10.6f, Ui.alpha(Ui.shade(0.6f), c.shadow()));
					Ui.diamond(g, x, cy, 8.6f, Ui.solid(Ui.mix(c.structure(), 0xFFFFFF, 0.12f)));
					Ui.diamondRing(g, x, cy, 8.6f, tryRow == k ? Ui.WHITE : Ui.alpha(0x50, 0xFFFFFF));
				} else if (has && i > 0) {
					Ui.diamond(g, x, cy, 5, Ui.solid(Ui.mix(c.deep(), c.background(), 0.5f)));
					Ui.diamondRing(g, x, cy, 5, Ui.alpha(0xE0, 0xFFFFFF));
				} else Ui.diamond(g, x, cy, 2.2f, Ui.alpha(0xA0, 0xFFFFFF));
				if (focus) Ui.diamondRing(g, x, cy, 13, Ui.solid(c.selection()));
			}
			// What you see: a preview crop of the real texture, then the pack's name.
			float lx = trackEnd + 5.7f;
			if (THUMBS[k].length > 0 && win != null) {
				if (k == 0) {
					drawTex(g, texture(win, THUMBS[k][0]), lx, cy - 4.5f, 22, 9, 0x79C05A);
					lx += 28.3f;
				} else {
					for (String path : THUMBS[k]) { drawTex(g, texture(win, path), lx + 0.6f, cy - 4.5f, 9, 9, 0xFFFFFF); lx += 11.6f; }
					lx += 5;
				}
			}
			Ui.text(g, clip(title(win), right - lx), lx, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
		}
		footer(g, c, left, right);
		if (presetsOpen) presets(g, c);
	}

	private void header(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		float k = 1.16f;
		float tw = Ui.text(g, mix.name(), left, 44, k, Ui.WHITE, Ui.TITLE);
		Ui.caret(g, left + tw + 7, 47.6f, 6, Ui.solid(c.structure()));
		presetBox = new Ui.Rect(left - 2, 40, tw + 14, 16);
		float x = left + tw + 18;
		float sw = Ui.text(g, "Save as new", x, 45.4f, T, Ui.WHITE, Ui.STRONG);
		saveBox = new Ui.Rect(x - 3, 42, sw + 6, 14);
		x += sw + 12;
		String srv = PrismRuntime.server();
		boolean onServer = srv != null && mix.name().equals(PrismRuntime.store().server(srv));
		float ow = Ui.text(g, "Only on this server", x, 45.4f, T, srv == null ? Ui.dim() : Ui.WHITE, Ui.STRONG);
		float tx = x + ow + 6;
		if (onServer) {
			Ui.rect(g, tx, 49, 18, 0.8f, Ui.solid(c.structure()));
			Ui.knob(g, tx + 18, 49.4f, 7, true);
		} else {
			Ui.rect(g, tx + 3, 49, 17, 0.8f, Ui.alpha(0x50, 0xFFFFFF));
			Ui.knob(g, tx + 3, 49.4f, 7, false);
		}
		serverBox = new Ui.Rect(x - 3, 42, ow + 30, 14);
		float hw = Ui.width("Hold to see the world", Ui.STRONG, T);
		Ui.text(g, "Hold to see the world", right - hw, 45.4f, T, Ui.link(), Ui.STRONG);
		holdBox = new Ui.Rect(right - hw - 3, 42, hw + 6, 14);
	}

	private void footer(GuiGraphicsExtractor g, Themes.Colors c, float left, float right) {
		float y = 201.6f;
		Col col = cols.isEmpty() ? null : cols.get(column);
		if (col != null) {
			float hw = Ui.text(g, col.title(), left, y, 1.02f, Ui.WHITE, Ui.TITLE);
			StringBuilder sees = new StringBuilder();
			List<String> kinds = new ArrayList<>();
			for (int k = 0; k < KINDS.length; k++) if (col.id() != null && col.id().equals(shown(k))) kinds.add(KINDS[k].label().toLowerCase(Locale.ROOT));
			for (int i = 0; i < kinds.size(); i++) sees.append(i == 0 ? "" : i == kinds.size() - 1 ? " and " : ", ").append(kinds.get(i));
			String line = col.id() == null ? "No server pack here." : kinds.isEmpty() ? "Everything it brings is covered by a pack above it." : "You see its " + sees + ".";
			Ui.text(g, line, left + hw + 6, y + 1.6f, T, Ui.WHITE, Ui.STRONG);
			boolean movable = col.id() != null && !locked.contains(col.id());
			float tw = Ui.width("Take out", Ui.STRONG, T);
			Ui.text(g, "Take out", right - tw, y + 2.2f, T, movable ? Ui.link() : Ui.faint(), Ui.STRONG);
			takeBox = movable ? new Ui.Rect(right - tw - 3, y - 1, tw + 6, 14) : null;
			Ui.text(g, "→", right - tw - 32, y + 2.2f, T, movable ? Ui.dim() : Ui.faint(), Ui.STRONG);
			Ui.text(g, "←", right - tw - 49, y + 2.2f, T, movable ? Ui.dim() : Ui.faint(), Ui.STRONG);
			leftBox = movable ? new Ui.Rect(right - tw - 52, y - 1, 13, 14) : null;
			rightBox = movable ? new Ui.Rect(right - tw - 35, y - 1, 13, 14) : null;
		}
		Ui.hairline(g, left, 217.4f, right - left);
		float ux = left, uy = 223.6f;
		ux += Ui.text(g, "Not in use", ux, uy, T, Ui.WHITE, Ui.STRONG) + 9;
		unusedBoxes.clear();
		if (unused.isEmpty()) Ui.text(g, "None", ux, uy, T, Ui.dim(), Ui.STRONG);
		String hint = "Point at an empty diamond to try it, press to keep it.";
		float limit = right - Ui.width(hint, Ui.STRONG, T) - 14;
		for (String[] u : unused) {
			String label = u[2] == null ? u[1] : u[1] + ", " + u[2];
			float w = Ui.width(label, Ui.STRONG, T);
			if (ux + w > limit) { Ui.text(g, "…", ux, uy, T, Ui.dim(), Ui.STRONG); break; }
			Ui.text(g, label, ux, uy, T, u[2] == null ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			unusedBoxes.add(new Ui.Rect(ux - 3, uy - 3, w + 6, 14));
			ux += w + 9;
		}
		reloadBox = null;
		if (reloading) Ui.textRight(g, "Reloading…", right, uy, T, Ui.dim(), Ui.STRONG);
		else if (scanning()) Ui.textRight(g, "Scanning packs…", right, uy, T, Ui.dim(), Ui.STRONG);
		else if (PrismRuntime.needsReload()) {
			String s = "Reload to apply";
			float w = Ui.width(s, Ui.STRONG, T);
			Ui.diamond(g, right - w - 7, uy + 4.4f, 5, Ui.solid(c.selection()));
			Ui.text(g, s, right - w, uy, T, Ui.link(), Ui.STRONG);
			Ui.rect(g, right - w, uy + 10.6f, w, 0.8f, Ui.solid(c.structure()));
			reloadBox = new Ui.Rect(right - w - 12, uy - 3, w + 15, 14);
		} else Ui.textRight(g, hint, right, uy, T, Ui.WHITE, Ui.STRONG);
		String err = PrismRuntime.lastError;
		if (err != null) Ui.text(g, err, left, uy + 14, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
	}

	private void presets(GuiGraphicsExtractor g, Themes.Colors c) {
		presetBoxes.clear();
		List<PrismMix> all = PrismRuntime.store().presets();
		float x = presetBox.x(), y = presetBox.y() + 18, w = 110, h = all.size() * 13 + 6;
		Ui.glass(g, x, y, w, h, 0xF0);
		for (int i = 0; i < all.size(); i++) {
			float cy = y + 9.5f + i * 13;
			Ui.Rect b = new Ui.Rect(x + 2, cy - 6.5f, w - 4, 13);
			if (b.hit(mx, my)) Ui.band(g, b.x(), b.y(), b.w(), b.h());
			Ui.marker(g, x + 8, cy, all.get(i).name().equals(mix.name()));
			Ui.text(g, all.get(i).name(), x + 15, cy - 4.6f, Ui.BODY, Ui.WHITE, Ui.STRONG);
			presetBoxes.add(b);
		}
	}

	// ---- changes ----
	private void change(PrismMix next) {
		PrismStore s = PrismRuntime.store();
		s.put(next);
		PrismRuntime.save();
		rebuild();
	}

	private void choose(int k, int c) {
		if (c < 0 || c >= cols.size() || cols.get(c).id() == null) return;
		String id = cols.get(c).id();
		boolean automatic = id.equals(mix.choose(KINDS[k], null).winner(KINDS[k], inUse, locked, brings));
		change(mix.choose(KINDS[k], automatic ? null : id)); // the pack that would win anyway needs no rule
	}

	private void move(int dir) {
		Col col = cols.get(column);
		if (col.id() == null || locked.contains(col.id())) return;
		change(mix.move(inUse, locked, col.id(), dir));
	}

	private void takeOut() {
		Col col = cols.get(column);
		if (col.id() == null || locked.contains(col.id())) return;
		change(mix.takeOut(col.id()));
	}

	private void reloadNow() {
		reloading = true;
		Minecraft mc = Minecraft.getInstance();
		mc.reloadResourcePacks().thenRun(() -> mc.execute(() -> {
			reloading = false;
			generation++; // results of scans still running belong to the old resources
			brings.clear();
			resolution.clear();
			compat.clear();
			textures.clear();
			pending.clear();
			rebuild();
		}));
	}

	private void toggleServer() {
		String srv = PrismRuntime.server();
		if (srv == null) return;
		PrismStore s = PrismRuntime.store();
		s.server(srv, mix.name().equals(s.server(srv)) ? null : mix.name());
		PrismRuntime.save();
		rebuild();
	}

	// ---- input ----
	private void hover() {
		tryRow = tryCol = -1;
		for (int k = 0; k < KINDS.length; k++) {
			float cy = 93 + k * 18;
			if (Math.abs(my - cy) > 6) continue;
			for (int i = 0; i < cols.size(); i++) if (Math.abs(mx - (col0 + i * pitch)) <= 6) { tryRow = k; tryCol = i; }
		}
	}

	@Override
	protected boolean key(int key, int mods) {
		if (presetsOpen) { if (key == 256) { presetsOpen = false; return true; } return false; }
		int n = cols.size();
		switch (key) {
			case 263 -> { if (shift(mods)) move(-1); else column = Math.floorMod(column - 1, n); }
			case 262 -> { if (shift(mods)) move(1); else column = Math.floorMod(column + 1, n); }
			case 265 -> row = Math.floorMod(row - 1, KINDS.length);
			case 264 -> row = Math.floorMod(row + 1, KINDS.length);
			case 258 -> column = Math.floorMod(column + (shift(mods) ? -1 : 1), n);
			case 261, 'T' -> takeOut();
			case 'R' -> { if (PrismRuntime.needsReload() && !reloading) reloadNow(); }
			case 'S' -> { PrismRuntime.store().saveAsNew(mix); PrismRuntime.save(); rebuild(); }
			case 'P' -> presetsOpen = true;
			default -> {
				if (!activate(key)) return false;
				choose(row, column);
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		if (presetsOpen) {
			List<PrismMix> all = PrismRuntime.store().presets();
			for (int i = 0; i < presetBoxes.size(); i++) if (presetBoxes.get(i).hit(x, y)) {
				PrismRuntime.store().activate(all.get(i).name());
				PrismRuntime.save();
				rebuild();
			}
			presetsOpen = false;
			return true;
		}
		if (holdBox != null && holdBox.hit(x, y)) { holdMouse = true; return true; }
		if (presetBox != null && presetBox.hit(x, y)) { presetsOpen = true; return true; }
		if (saveBox != null && saveBox.hit(x, y)) { PrismRuntime.store().saveAsNew(mix); PrismRuntime.save(); rebuild(); return true; }
		if (serverBox != null && serverBox.hit(x, y)) { toggleServer(); return true; }
		if (reloadBox != null && reloadBox.hit(x, y)) { reloadNow(); return true; }
		if (takeBox != null && takeBox.hit(x, y)) { takeOut(); return true; }
		if (leftBox != null && leftBox.hit(x, y)) { move(-1); return true; }
		if (rightBox != null && rightBox.hit(x, y)) { move(1); return true; }
		if (tryRow >= 0) { row = tryRow; column = tryCol; choose(tryRow, tryCol); return true; }
		for (int i = 0; i < unusedBoxes.size(); i++) if (unusedBoxes.get(i).hit(x, y)) { change(mix.putIn(unused.get(i)[0])); return true; }
		for (int i = 0; i < colBoxes.size(); i++) if (colBoxes.get(i).hit(x, y)) { column = i; return true; }
		return false;
	}

	@Override
	protected void release(double x, double y) { holdMouse = false; }
}
