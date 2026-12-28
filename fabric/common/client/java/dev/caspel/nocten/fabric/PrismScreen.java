package dev.caspel.nocten.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;

/**
 * Prism as in ui/07-prism.png: the active packs as columns (lowest priority on the left), and one row per kind of
 * asset. On each row a small diamond marks every pack that brings that kind; the large diamond is the pack you
 * actually see, and the lilac line runs on from it. Read from the packs on screen open; Nocten never edits your list.
 * "Change packs" opens the vanilla Resource Packs screen.
 */
public final class PrismScreen extends Canvas {
	private static final String[] KINDS = {"Blocks", "Items", "Interface", "Mobs", "Sounds", "Text"};
	private static final String[][] PATHS = {{"textures/block"}, {"textures/item"}, {"textures/gui"}, {"textures/entity"}, {"sounds"}, {"font", "lang"}};

	private final List<Pack> packs = new ArrayList<>();
	/** Mod resources (one pack per mod under Fabric) are folded into a single "Mods" column. */
	private final List<Pack> mods = new ArrayList<>();
	private int modsColumn = -1;
	private boolean[][] brings; // [pack][kind]
	private final List<String> unused = new ArrayList<>();
	private int column;
	private final List<Ui.Rect> colBoxes = new ArrayList<>();
	private Ui.Rect changeBox, backBox;

	public PrismScreen() { this(null); }

	public PrismScreen(Screen parent) { super("Nocten Prism", parent); }

	@Override
	protected void init() {
		super.init();
		var repo = Minecraft.getInstance().getResourcePackRepository();
		packs.clear();
		mods.clear();
		modsColumn = -1;
		for (Pack p : repo.getSelectedPacks()) { // lowest priority first
			if (modPack(p)) {
				if (mods.isEmpty()) { modsColumn = packs.size(); packs.add(p); }
				mods.add(p);
			} else packs.add(p);
		}
		brings = new boolean[packs.size()][KINDS.length];
		for (int i = 0; i < packs.size(); i++) {
			if (i == modsColumn) for (Pack m : mods) scan(i, m);
			else scan(i, packs.get(i));
		}
		unused.clear();
		var selected = repo.getSelectedPacks();
		for (Pack p : repo.getAvailablePacks()) if (!selected.contains(p) && !modPack(p)) unused.add(p.getTitle().getString());
		column = packs.size() - 1;
	}

	/** Which kinds of asset a pack brings (namespace minecraft). Vanilla brings everything. */
	static boolean modPack(Pack p) {
		String id = p.getId();
		return id.startsWith("fabric") || p.getTitle().getString().startsWith("Fabric Mod");
	}

	private void scan(int i, Pack p) {
		if ("vanilla".equals(p.getId())) { java.util.Arrays.fill(brings[i], true); return; }
		try (var stream = p.open()) {
			stream.forEach(res -> {
				try (res) {
					for (int k = 0; k < KINDS.length; k++) {
						if (brings[i][k]) continue;
						for (String path : PATHS[k]) {
							boolean[] hit = {false};
							res.listResources(PackType.CLIENT_RESOURCES, "minecraft", path, (id, supplier) -> hit[0] = true);
							if (hit[0]) { brings[i][k] = true; break; }
						}
					}
				} catch (Exception ignored) { /* an unreadable pack simply brings nothing we can show */ }
			});
		} catch (Exception ignored) { /* same */ }
	}

	private int winner(int kind) {
		for (int i = packs.size() - 1; i >= 0; i--) if (brings[i][kind]) return i;
		return -1;
	}

	private String title(int i) {
		if (i == modsColumn) return "Mods";
		Pack p = packs.get(i);
		return "vanilla".equals(p.getId()) ? "Default" : p.getTitle().getString();
	}

	private String sub(int i) {
		if (i == modsColumn) return mods.size() + (mods.size() == 1 ? " mod" : " mods");
		Pack p = packs.get(i);
		if ("vanilla".equals(p.getId())) return "Game";
		if (p.getCompatibility() == PackCompatibility.TOO_OLD) return "Older format";
		if (p.getCompatibility() == PackCompatibility.TOO_NEW) return "Newer format";
		if (p.isRequired() || p.isFixedPosition()) return "Locked";
		int n = 0, only = -1;
		for (int k = 0; k < KINDS.length; k++) if (brings[i][k]) { n++; only = k; }
		return n == 0 ? "Other files" : n == 1 ? KINDS[only] : n + " kinds";
	}

	private static String clip(String s, float maxW) {
		if (Ui.width(s, Ui.STRONG) <= maxW) return s;
		while (s.length() > 1 && Ui.width(s + "…", Ui.STRONG) > maxW) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, 0x78);
		float left = 35, right = W - 35, col0 = 123, colEnd = right - 115;
		int n = packs.size();
		float pitch = n <= 1 ? 0 : Math.min(71.4f, (colEnd - col0) / (n - 1));
		// Header.
		float tw = Ui.text(g, "Prism", left, 43, Ui.H1, Ui.WHITE, Ui.TITLE);
		int own = n - 1 - (modsColumn >= 0 ? 1 : 0);
		Ui.text(g, own <= 0 ? "No packs on top of the game" : own + (own == 1 ? " pack" : " packs") + " on top of the game", left + tw + 10, 45, Ui.BODY, Ui.dim(), Ui.STRONG);
		float cw = Ui.width("Change packs", Ui.STRONG, Ui.BODY);
		Ui.text(g, "Change packs", right - cw, 45, Ui.BODY, Ui.link(), Ui.STRONG);
		changeBox = new Ui.Rect(right - cw - 3, 41, cw + 6, 14);
		// Columns.
		colBoxes.clear();
		for (int i = 0; i < n; i++) {
			float x = col0 + i * pitch;
			boolean on = i == column;
			String sub = sub(i);
			boolean warn = sub.endsWith("format");
			Ui.textCenter(g, clip(title(i), Math.max(40, pitch - 6)), x, 62, 1f, on ? Ui.link() : Ui.WHITE, Ui.STRONG);
			Ui.textCenter(g, sub, x, 72, Ui.BODY, warn ? Ui.solid(c.dangerText()) : Ui.dim(), Ui.STRONG);
			colBoxes.add(new Ui.Rect(x - Math.max(20, pitch / 2), 58, Math.max(40, pitch), 145));
		}
		if (n > 0) {
			float sx = col0 + column * pitch;
			Ui.rect(g, sx - 0.4f, 83, 0.8f, 6 * 18 + 2, Ui.alpha(0xB0, 0xFFFFFF));
		}
		// Rows.
		for (int k = 0; k < KINDS.length; k++) {
			float cy = 93 + k * 18;
			Ui.text(g, KINDS[k], left, cy - 4.6f, 1f, Ui.WHITE, Ui.STRONG);
			int win = winner(k);
			float trackEnd = colEnd + 10;
			Ui.rect(g, col0, cy - 0.4f, trackEnd - col0, 0.8f, Ui.alpha(0x50, 0xFFFFFF));
			if (win >= 0) {
				float wx = col0 + win * pitch;
				Ui.rect(g, wx, cy - 0.6f, trackEnd - wx, 1.2f, Ui.solid(c.structure()));
			}
			for (int i = 0; i < n; i++) {
				float x = col0 + i * pitch;
				if (i == win) {
					Ui.diamond(g, x, cy, 10.5f, Ui.alpha(0xA0, c.shadow()));
					Ui.diamond(g, x, cy, 9, Ui.solid(Ui.mix(c.structure(), 0xFFFFFF, 0.15f)));
				} else if (brings[i][k]) {
					Ui.diamond(g, x, cy, 5.2f, Ui.solid(Ui.mix(c.deep(), c.background(), 0.5f)));
					Ui.diamondRing(g, x, cy, 5.2f, Ui.alpha(0xE0, 0xFFFFFF));
				} else Ui.diamond(g, x, cy, 2.4f, Ui.alpha(0x90, 0xFFFFFF));
			}
			Ui.text(g, win >= 0 ? clip(title(win), right - trackEnd - 12) : "Nothing", trackEnd + 9, cy - 4.6f, 1f, Ui.WHITE, Ui.STRONG);
		}
		// The focused pack, in words.
		float y = 93 + 6 * 18 + 8;
		if (n > 0) {
			StringBuilder sees = new StringBuilder();
			for (int k = 0; k < KINDS.length; k++) if (winner(k) == column) sees.append(sees.isEmpty() ? "" : ", ").append(KINDS[k].toLowerCase(java.util.Locale.ROOT));
			String line = sees.isEmpty() ? "Everything it brings is covered by a pack above it." : "You see its " + sees + ".";
			float hw = Ui.text(g, title(column), left, y, Ui.H1, Ui.WHITE, Ui.TITLE);
			Ui.text(g, line, left + hw + 8, y + 1.8f, 1f, Ui.WHITE, Ui.STRONG);
			Ui.textRight(g, "←   →", right, y + 1.8f, 1f, Ui.dim(), Ui.STRONG);
		}
		Ui.hairline(g, left, y + 17, right - left);
		float ux = left;
		float uy = y + 26;
		ux += Ui.text(g, "Not in use", ux, uy, 1f, Ui.WHITE, Ui.STRONG) + 10;
		if (unused.isEmpty()) Ui.text(g, "None", ux, uy, 1f, Ui.dim(), Ui.STRONG);
		for (String u : unused) {
			float w = Ui.width(u, Ui.STRONG);
			if (ux + w > right - 160) { Ui.text(g, "…", ux, uy, 1f, Ui.dim(), Ui.STRONG); break; }
			ux += Ui.text(g, u, ux, uy, 1f, Ui.dim(), Ui.STRONG) + 10;
		}
		Ui.textRight(g, "Read only. Nocten never edits your pack list.", right, uy, 1f, Ui.dim(), Ui.STRONG);
		float bw = Ui.text(g, "Back", left, uy + 18, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.text(g, "Esc", left + bw + 5, uy + 18, Ui.BODY, Ui.link(), Ui.STRONG);
		backBox = new Ui.Rect(left - 2, uy + 15, 40, 14);
	}

	private void changePacks() {
		Minecraft mc = Minecraft.getInstance();
		open(new PackSelectionScreen(mc.getResourcePackRepository(), repo -> {
			mc.options.updateResourcePacks(repo);
			HudBridge.show(mc, new PrismScreen(parent));
		}, mc.getResourcePackDirectory(), Component.translatable("resourcePack.title")));
	}

	@Override
	protected boolean key(int key, int mods) {
		if (packs.isEmpty()) return false;
		switch (key) {
			case 263 -> column = Math.floorMod(column - 1, packs.size());
			case 262, 258 -> column = Math.floorMod(column + 1, packs.size());
			default -> {
				if (!activate(key)) return false;
				changePacks();
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (changeBox != null && changeBox.hit(x, y)) { changePacks(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		for (int i = 0; i < colBoxes.size(); i++) if (colBoxes.get(i).hit(x, y)) { column = i; return true; }
		return false;
	}
}
