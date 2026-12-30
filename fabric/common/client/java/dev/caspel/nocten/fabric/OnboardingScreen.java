package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.Ease;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.HashMap;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The introduction (audit #33): three short steps you do rather than read, on a 300-gu card at the top, so the live HUD
 * stays in view under it.
 * <ol>
 *   <li>Pick your night: five theme cards, each a miniature HUD, previewed on the real HUD;</li>
 *   <li>Shape the HUD: layout, spacing, size and motion;</li>
 *   <li>Try it: switch slots, hold the full-lore key, open Nexus (its real key) and pick a harmless command.</li>
 * </ol>
 * Every key named is the player's own binding. Back, Next, Use defaults and Skip are always there; Esc skips. Choices
 * are a draft until Finish; Skip leaves the settings as they were. Settings > Accessibility > Replay introduction opens
 * it again.
 */
public final class OnboardingScreen extends Canvas {
	private static final int STEPS = 3;
	/** Paper's own card and ink (core InventoryPalette's light mapping), for its miniature among the theme cards. */
	private static final dev.caspel.nocten.core.InventoryPalette PAPER_PAL = dev.caspel.nocten.core.InventoryPalette.of(Themes.PAPER.colors(), true, false, true);

	/** Only the card is paper (it lights itself); the cinematic around it stays on the night. */
	@Override
	protected boolean lightSurface() { return false; }
	private static final int PAPER_CARD = PAPER_PAL.card(), PAPER_INK = PAPER_PAL.ink();
	private static final String[] TITLES = {"Pick your night", "Shape the HUD", "Try it"};
	private static final String[] MOODS = {"Violet dusk, the default.", "Warm embers.", "Cold, clear water.", "Orchard green.", "Light, for daytime."};
	private static final HotbarLayout.Spacing[] SPACINGS = HotbarLayout.Spacing.values();
	private static final String[] LAYOUTS = {"Minimal", "Balanced", "Detailed"};
	private static final String[] LAYOUT_HELP = {"Hotbar, vitals and item info. No compass or map.", "Adds the compass and the minimap. The default.",
		"Adds FPS and ping, the full item info and Strong selection."};
	private static final String[] SIZES = {"Auto", "2×", "3×", "4×"};

	private final Settings orig;
	private int step, layout = 1, theme, size, focusRow, spacing = 1;
	private boolean reduced, motionTouched;
	private int switches = 0;
	private boolean readLore, nexusOpen, nexusPicked;
	private int nexusCursor = 3, lastSlot = -1;
	private String nexusResult;
	private Ui.Rect nextBox, backBox, skipBox, defaultsBox;
	private final Ui.Rect[] layoutBoxes = new Ui.Rect[3], themeBoxes = new Ui.Rect[Themes.values().length], sizeBoxes = new Ui.Rect[4],
		motionBoxes = new Ui.Rect[2], spacingBoxes = new Ui.Rect[3], dotBoxes = new Ui.Rect[STEPS];
	private Ui.Rect nexusBox;
	private boolean finished;
	private double pickedAt = -1e9, finishAt = -1;
	private static final int READY_MS = 900;

	public OnboardingScreen() { this(null); }

	/** {@code parent}: where Finish and Skip return (Settings when replayed); null returns to the game. */
	public OnboardingScreen(Screen parent) {
		super("Welcome to Nocten", parent);
		NoctenState.cancelDraft();
		orig = NoctenState.saved();
		var p = orig.active();
		theme = p.theme().ordinal();
		size = Math.max(0, p.features().size() - 1);
		reduced = p.reducedMotion();
		var f = p.features();
		layout = !f.compass() ? 0 : f.performance() || p.loreMode() == LoreModel.Mode.EXPANDED ? 2 : 1;
		spacing = f.spacing() == null ? 1 : f.spacing().ordinal();
	}

	@Override
	protected boolean crispHud() { return true; }

	@Override
	boolean hudChrome() { return step >= 0; }

	// ---- test hooks ----
	public int step() { return step; }
	public int layout() { return layout; }
	public int theme() { return theme; }
	public int spacing() { return spacing; }
	public boolean triedSlots() { return switches >= 2; }
	public boolean triedLore() { return readLore; }
	public boolean triedNexus() { return nexusPicked; }
	public float[] spacingPoint(int i) { return center(spacingBoxes[i]); }
	public float[] nextPoint() { return center(nextBox); }
	public float[] backPoint() { return center(backBox); }
	public float[] defaultsPoint() { return center(defaultsBox); }
	public float[] layoutPoint(int i) { return center(layoutBoxes[i]); }
	public float[] themePoint(int i) { return center(themeBoxes[i]); }
	private static float[] center(Ui.Rect r) { return r == null ? null : new float[] {r.x() + r.w() / 2, r.y() + r.h() / 2}; }

	/** The choices of this introduction, applied to every profile. */
	private Settings chosen() {
		var profiles = new HashMap<>(orig.profiles());
		Themes t = Themes.values()[theme];
		profiles.replaceAll((id, p) -> {
			var f = p.features();
			f = switch (layout) {
				case 0 -> f.withCompass(false).withPerformance(false).withStrongSelection(false)
					.withMap(f.map().withShown(false));
				case 2 -> f.withCompass(true).withPerformance(true).withStrongSelection(true)
					.withMap(f.map().withShown(true));
				default -> f.withCompass(true).withPerformance(false).withStrongSelection(false)
					.withMap(f.map().withShown(true));
			};
			f = f.withSpacing(SPACINGS[spacing]);
			f = f.withSize(size == 0 ? 0 : size + 1);
			Settings.Profile q = p.withFeatures(f);
			if (motionTouched) q = q.withReducedMotion(reduced); // never overwrite accessibility settings the player did not touch
			if (p.theme() != t) q = q.withTheme(t);
			LoreModel.Mode m = layout == 2 ? LoreModel.Mode.EXPANDED : LoreModel.Mode.COMPACT;
			if (p.loreMode() == LoreModel.Mode.COMPACT || p.loreMode() == LoreModel.Mode.EXPANDED) q = q.withLoreMode(m);
			return q;
		});
		return new Settings(orig.activeProfile(), profiles);
	}

	private void preview() { NoctenState.draft(chosen()); }

	private void go(int s) {
		if (Math.clamp(s, 0, STEPS - 1) != step) Fx.sound(Fx.Sound.CLICK);
		step = Math.clamp(s, 0, STEPS - 1);
		focusRow = 0;
		narrate("Step " + (step + 1) + " of " + STEPS + ": " + TITLES[step]);
	}

	private void next() { if (step == STEPS - 1) finish(true); else go(step + 1); }

	/** Finish (apply the choices) or Skip (leave everything as it was). Both mark the introduction as seen. */
	private void finish(boolean apply) {
		if (apply && Fx.travel() && finishAt < 0 && !finished) { // a short "you are set" before the card leaves
			finishAt = Fx.millis();
			Fx.sound(Fx.Sound.APPLY);
			preview();
			return;
		}
		if (finishAt >= 0 && Fx.millis() - finishAt < READY_MS && apply) return;
		finished = true;
		Fx.sound(apply ? Fx.Sound.APPLY : Fx.Sound.BACK);
		if (apply) { preview(); NoctenState.commitDraft(); } else NoctenState.cancelDraft();
		release();
		NoctenState.markOnboarded();
		HudBridge.show(Minecraft.getInstance(), parent);
	}

	private void useDefaults() {
		layout = 1;
		spacing = HotbarLayout.Spacing.DEFAULT.ordinal();
		theme = Themes.DEFAULT.ordinal();
		size = 0;
		finish(true);
	}

	private static KeyMapping expand() { return NoctenClient.expandLore; }

	// ---- drawing ----
	@Override
	protected boolean ownEntrance() { return true; }

	// ---- the opening (impact pass): the mark draws itself, the thread sweeps across, the name and the tagline, then
	// the card. 1.5 s, or 0.5 s of fades with Reduced motion; any key or click skips it (and still acts). ----
	private static final int INTRO_MS = 1500, INTRO_REDUCED_MS = 500;
	private double skipped;

	private double introT() { return sinceOpen() + skipped; }

	private int introLength() { return Fx.travel() ? INTRO_MS : INTRO_REDUCED_MS; }

	/** Fast-forwards the opening so the card is there (input during the opening also acts on the card). */
	private void skipIntro() { if (introT() < introLength()) skipped += introLength() - introT(); }

	private void intro(GuiGraphicsExtractor g, Themes.Colors c, double t) {
		float cx = W / 2, size = 84, mx0 = cx - size / 2, my0 = 62;
		boolean travel = Fx.travel();
		float out = (float) (1 - Ease.inCubic(Ease.progress(t, introLength() - 320, 320)));
		if (out <= 0) return;
		float prev = Fx.fade(out);
		g.pose().pushMatrix();
		if (travel) g.pose().translate(0, -(1 - out) * 14);
		if (!travel) {
			float a = (float) Ease.outCubic(Ease.progress(t, 0, 260));
			float p2 = Fx.fade(a);
			Ui.spriteF(g, "mark_arcs", mx0, my0, size, size, Ui.solid(c.structure()));
			Ui.spriteF(g, "mark_base", mx0, my0, size, size, Ui.solid(c.selection()));
			Ui.spriteF(g, "mark_core", mx0, my0, size, size, Ui.solid(c.selection()));
			Ui.rect(g, cx - 120, my0 + size + 10, 240, 1, Ui.alpha(0.8f, c.structure()));
			Ui.textCenter(g, "Nocten", cx, my0 + size + 22, 2.4f, Ui.WHITE, Ui.TITLE);
			Ui.textCenter(g, "Your world, in focus.", cx, my0 + size + 52, Ui.BODY, Ui.dim(), Ui.STRONG);
			Fx.restore(p2);
		} else {
			// the arcs grow upward from their feet
			float pa = (float) Ease.inOutSine(Ease.progress(t, 80, 520));
			if (pa > 0) {
				Fx.clip(g, mx0, my0 + size * (0.585f - 0.46f * pa), mx0 + size, my0 + size * 0.585f);
				Ui.spriteF(g, "mark_arcs", mx0, my0, size, size, Ui.solid(c.structure()));
				Fx.unclip(g);
			}
			// the base opens from the centre
			float pb = (float) Ease.outCubic(Ease.progress(t, 0, 420));
			if (pb > 0) {
				Fx.clip(g, cx - size * 0.38f * pb, my0 + size * 0.6f, cx + size * 0.38f * pb, my0 + size * 0.8f);
				Ui.spriteF(g, "mark_base", mx0, my0, size, size, Ui.solid(c.selection()));
				Fx.unclip(g);
			}
			// the diamond lands last, with a small overshoot and a halo
			double pc = Ease.progress(t, 460, 300);
			if (pc > 0) {
				float k = (float) Ease.outBack(pc, 1.6), ccy = my0 + size * 0.45f;
				if (Fx.lights()) Fx.glowDiamond(g, cx, ccy, size * 0.9f, Ui.alpha((float) (0.55 * Ease.swell(Math.min(1, pc * 0.8 + 0.2))), c.selection()));
				g.pose().pushMatrix();
				g.pose().translate(cx, ccy);
				g.pose().scale(k, k);
				g.pose().translate(-cx, -ccy);
				float p3 = Fx.fade((float) Math.min(1, pc * 3));
				Ui.spriteF(g, "mark_core", mx0, my0, size, size, Ui.solid(c.selection()));
				Fx.restore(p3);
				g.pose().popMatrix();
			}
			// the thread sweeps out to both sides with a light at each end
			float ps = (float) Ease.outQuint(Ease.progress(t, 520, 560));
			if (ps > 0) {
				float ly = my0 + size + 10, half = 150 * ps;
				if (Fx.lights()) Fx.glowLine(g, cx - half, ly + 0.5f, cx + half, ly + 0.5f, 7, Ui.alpha(0.25f, c.structure()));
				Ui.fadeRight(g, cx, ly, half, 1, Ui.alpha(0.9f, c.structure()));
				// the left half turned half a circle (a mirrored pose flips the quad's winding and it was culled)
				g.pose().pushMatrix();
				g.pose().translate(cx, ly + 0.5f);
				g.pose().rotate((float) Math.PI);
				Ui.fadeRight(g, 0, -0.5f, half, 1, Ui.alpha(0.9f, c.structure()));
				g.pose().popMatrix();
				Ui.rect(g, cx - Math.min(half, 60), ly, 2 * Math.min(half, 60), 1, Ui.alpha(0.9f, c.structure()));
				float head = (float) (1 - ps) * 0.9f + 0.1f;
				if (Fx.lights() && ps < 1) for (int side = -1; side <= 1; side += 2)
					Fx.streak(g, cx + side * (half - 24), ly + 0.5f, cx + side * half, ly + 0.5f, 4, Ui.alpha(head, c.selection()));
			}
			// the name and the tagline
			float pn = (float) Ease.outCubic(Ease.progress(t, 720, 360));
			if (pn > 0) {
				float p4 = Fx.fade(pn);
				Ui.textCenter(g, "Nocten", cx, my0 + size + 22 + (1 - pn) * 8, 2.4f, Ui.WHITE, Ui.TITLE);
				Fx.restore(p4);
			}
			float pt = (float) Ease.outCubic(Ease.progress(t, 880, 360));
			if (pt > 0) {
				float p5 = Fx.fade(pt);
				Ui.textCenter(g, "Your world, in focus.", cx, my0 + size + 52 + (1 - pt) * 6, Ui.BODY, Ui.dim(), Ui.STRONG);
				Fx.restore(p5);
			}
		}
		g.pose().popMatrix();
		Fx.restore(prev);
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		double t = introT();
		float veil = (float) Ease.outCubic(Ease.progress(t, 0, 220));
		float vp = Fx.fade(veil);
		// Only the upper part is veiled: the HUD below stays as you will see it. The opening veils a little more.
		float cine = (float) (1 - Ease.progress(t, introLength() - 300, 400));
		Ui.rect(g, 0, 0, W, H, Ui.alpha(Ui.highContrast() ? 0x90 : 0x50 + (int) (0x40 * cine), c.background()));
		Ui.fadeDown(g, 0, 0, W, 230, Ui.alpha(Ui.highContrast() ? 0xE0 : 0xA8, c.background()));
		aurora(g, W / 2 - 220, -40, 440, 260, 0.9f);
		Fx.restore(vp);
		if (t < introLength()) intro(g, c, t);
		// The card arrives as the opening leaves; it is laid out from the first frame, so input works at once.
		float card = (float) Ease.outCubic(Ease.progress(t, introLength() - 260, 320));
		if (finishAt >= 0) {
			double ft = Fx.millis() - finishAt;
			card *= (float) (1 - Ease.outCubic(Ease.progress(ft, 0, 260)));
			ready(g, c, ft);
			if (ft >= READY_MS) finish(true);
		}
		float cp = enter(g, card, 0, 12);
		// Paper is the light theme: its card is paper with ink on it, like the inventory (Ui's light surface)
		boolean lit = Ui.light(Ui.paper());
		try { if (card > 0.01f) card(g, c); } finally { Ui.light(lit); leave(g, cp); }
	}

	/** The moment after Finish: the mark lands in the theme's colours, a ring leaves it, and the HUD below is yours. */
	private void ready(GuiGraphicsExtractor g, Themes.Colors c, double t) {
		float cx = W / 2, cy = 96, size = 56;
		float in = (float) Ease.outBack(Ease.progress(t, 120, 380), 1.4);
		float out = (float) (1 - Ease.inCubic(Ease.progress(t, READY_MS - 260, 260)));
		float pf = Fx.fade(Math.min(1, Math.max(0, in)) * out);
		if (Fx.lights()) Fx.glowDiamond(g, cx, cy + size * 0.45f, size * 1.8f, Ui.alpha(0.5f, c.selection()));
		g.pose().pushMatrix();
		g.pose().translate(cx, cy + size / 2);
		g.pose().scale(Math.max(0.01f, in), Math.max(0.01f, in));
		g.pose().translate(-cx, -(cy + size / 2));
		Ui.spriteF(g, "mark_arcs", cx - size / 2, cy, size, size, Ui.solid(c.structure()));
		Ui.spriteF(g, "mark_base", cx - size / 2, cy, size, size, Ui.solid(c.selection()));
		Ui.spriteF(g, "mark_core", cx - size / 2, cy, size, size, Ui.solid(c.selection()));
		g.pose().popMatrix();
		Ui.textCenter(g, "You're set.", cx, cy + size + 10, 1.5f, Ui.WHITE, Ui.TITLE);
		Ui.textCenter(g, "Esc or N opens the Nocten menu.", cx, cy + size + 32, Ui.BODY, Ui.dim(), Ui.STRONG);
		double rp = Ease.progress(t, 200, 600);
		if (rp > 0 && rp < 1 && Fx.lights()) Ui.diamondRing(g, cx, cy + size * 0.45f, 30 + (float) Ease.outCubic(rp) * 150, Ui.alpha((float) (1 - rp) * 0.7f, c.selection()));
		Fx.restore(pf);
	}

	private void card(GuiGraphicsExtractor g, Themes.Colors c) {
		trackSlots();
		// 42 gu down: the accent on the card's top edge stays clear of the compass and the coordinates (they stay in view
		// for the Balanced and Detailed previews)
		float cw = 300, cx = W / 2, x = cx - cw / 2, y = 42;
		float p0 = 14;
		java.util.List<String> lines = Ui.wrap(body(), Ui.STRONG, Ui.BODY, cw - 2 * p0);
		float bodyH = lines.size() * 10.5f; // at most two lines
		float h = p0 + 29 + bodyH + new float[] {100, 116, 98}[step] + 8 + 1 + 8 + 15 + 12;
		float a = anim("card" + step, 1, Ui.PANEL_MS, false);
		float slide = Ui.reducedMotion() ? 0 : (1 - Ui.ease(a)) * 6;
		Ui.panel(g, x, y + slide, cw, h);
		if (Fx.lights()) Fx.glowLine(g, x + 20, y + slide + 0.5f, x + cw - 20, y + slide + 0.5f, 5, Ui.alpha(0.22f, Ui.accent()));
		float p = 14, ty = y + slide + p;
		Ui.text(g, (step + 1) + " of " + STEPS + (step == 0 ? " · Welcome to Nocten" : ""), x + p, ty, Ui.SMALL, Ui.link(), Ui.STRONG);
		float mx = x + cw - p - 12, my = ty - 2; // the emblem in the theme's own colours
		Ui.spriteF(g, "mark_arcs", mx, my, 12, 12, Ui.solid(Ui.light() ? c.secondary() : c.structure()));
		Ui.spriteF(g, "mark_base", mx, my, 12, 12, Ui.solid(Ui.light() ? Ui.fg() : c.selection()));
		Ui.spriteF(g, "mark_core", mx, my, 12, 12, Ui.solid(Ui.light() ? Ui.fg() : c.selection()));
		Ui.text(g, TITLES[step], x + p, ty + 10, 1.36f, Ui.ink(), Ui.TITLE);
		float by = ty + 29;
		for (String l : lines) { Ui.text(g, l, x + p, by, Ui.BODY, Ui.dim(), Ui.STRONG); by += 10.5f; }
		by += 4;
		switch (step) {
			case 0 -> themeStep(g, c, x + p, by, cw - 2 * p);
			case 1 -> layoutStep(g, c, x + p, by, cw - 2 * p);
			default -> { tryStep(g, c, x + p, by, cw - 2 * p); nexusStep(g, c, x + p, by + 46, cw - 2 * p); }
		}
		float fy = y + slide + h - 12 - 15;
		Ui.rect(g, x + p, fy - 8, cw - 2 * p, 0.7f, Ui.alpha(Ui.light() ? 0x50 : 0x38, Ui.accent()));
		controls(g, c, x + p, fy, cw - 2 * p);
	}

	/** The step's explanation, with the player's real key names. */
	private String body() {
		String key = NexusController.keyName(NoctenClient.openNexus);
		return switch (step) {
			case 0 -> "Five moods for the same thread. The HUD behind follows your pick, and you can fine-tune it later.";
			case 1 -> "Choose how much to show and how close the slots sit.";
			default -> "Switch slots with " + NexusController.slotKeys() + " or the wheel; " + key + " opens Nexus. This is a preview: nothing runs.";
		};
	}

	/** Step 1: five theme cards, each a miniature of the HUD in that theme. They arrive one after the other. */
	private void themeStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		Themes[] all = Themes.values();
		int n = all.length;
		float gap = 5, cwid = (w - gap * (n - 1)) / n, chei = 66;
		for (int i = 0; i < n; i++) {
			Themes.Colors tc = all[i].colors();
			boolean on = i == theme;
			boolean paper = all[i] == Themes.PAPER;
			float in = (float) Ease.outCubic(Ease.progress(introT(), introLength() - 120 + i * 55, 320));
			// the chosen card is lit: it rises a little and its own light glows behind it (brighter while the keyboard is on
			// this row); no outline, no tick
			float lift = anim("themeLift" + i, on ? 1 : 0, 180, true);
			float bx = x + i * (cwid + gap), by = y + 2 + (Fx.travel() ? (1 - in) * 10 : 0) - 2 * Ui.ease(lift);
			float pf = Fx.fade(in);
			Ui.Rect r = new Ui.Rect(bx, y + 2, cwid, chei);
			if (lift > 0.01f && Fx.lights()) {
				float glow = (focusRow == 0 && keyboard ? 0.5f : 0.36f) * Ui.ease(lift);
				Fx.glowDiamond(g, bx + cwid / 2, by + 30, cwid * 1.8f, Ui.alpha(glow, Ui.light() ? tc.secondary() : tc.selection())); // a white light vanishes on paper
				Fx.glow(g, bx + cwid / 2, by + chei + 2, cwid * 1.3f, 14, Ui.alpha(glow * 0.8f, tc.structure()));
			}
			int bg = paper ? PAPER_CARD : Ui.mix(Ui.mix(tc.background(), tc.deep(), 0.35f), tc.structure(), 0.2f + 0.08f * lift); // tinted by the thread, so Orchard and Paper read apart from Lilac
			Ui.glassShape(g, bx, by, cwid, chei, Ui.solid(bg), Ui.highContrast() ? (on ? Ui.ink() : Ui.alpha(0x90, Ui.fg()))
				: Ui.alpha(Math.round((Ui.light() ? 0x60 : 0x38) + 0x48 * lift), paper ? PAPER_INK : Ui.light() ? tc.secondary() : tc.structure()));
			// a miniature HUD: arc thread with the node, four slots, hearts
			float mid = bx + cwid / 2;
			Ui.rect(g, bx + 6, by + 6, cwid - 12, 0.7f, Ui.alpha(0x50, tc.structure()));
			for (int k = 0; k < 5; k++) Ui.diamond(g, bx + 9 + k * (cwid - 18) / 4, by + 17, k == 2 ? 0 : 4, Ui.alpha(0xB0, tc.highlight()));
			float ly = by + 35;
			Ui.line(g, bx + 5, ly + 2.2f, mid - 7, ly + 0.2f, 0.9f, Ui.solid(tc.structure()));
			Ui.line(g, mid + 7, ly + 0.2f, bx + cwid - 5, ly + 2.2f, 0.9f, Ui.alpha(0x90, tc.structure()));
			Ui.diamond(g, mid, ly - 3.5f, 11, Ui.solid(Ui.mix(tc.structure(), 0xFFFFFF, 0.4f)));
			Ui.diamond(g, mid, ly - 3.5f, 5.5f, Ui.solid(tc.background()));
			for (int k = 0; k < 4; k++) Ui.diamond(g, bx + 8 + k * 4.6f, by + 47, 3.6f, Ui.solid(tc.danger()));
			float nk = Math.min(Ui.SMALL, Ui.SMALL * (cwid - 10) / Ui.width(all[i].displayName(), Ui.TITLE, Ui.SMALL));
			Ui.text(g, all[i].displayName(), bx + 5, by + chei - 11 + (Ui.SMALL - nk) * 3, nk, Ui.solid(paper ? PAPER_INK : Ui.mix(tc.highlight(), 0xFFFFFF, 0.5f)), Ui.TITLE);
			Fx.restore(pf);
			themeBoxes[i] = r;
		}
		float ny = y + chei + 10;
		Ui.text(g, all[theme].displayName(), x, ny, Ui.BODY, Ui.ink(), Ui.TITLE);
		Ui.text(g, MOODS[theme], x + Ui.width(all[theme].displayName(), Ui.TITLE, Ui.BODY) + 8, ny, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.text(g, "No telemetry. Your settings stay on this computer.", x, ny + 15, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	private void layoutStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		float cy = y, cardW = (w - 12) / 3;
		for (int i = 0; i < 3; i++) {
			float bx = x + i * (cardW + 6);
			boolean on = i == layout;
			Ui.Rect r = new Ui.Rect(bx, cy, cardW, 50);
			// the chosen layout is lit (a filled face); the keyboard on this row adds a soft light behind it
			float lit = anim("layoutLit" + i, on ? 1 : 0, 180, false);
			if (on && focusRow == 0 && keyboard) Ui.halo(g, bx + cardW / 2, cy + 25, cardW, 50, 1);
			if (lit > 0.01f) Ui.litFace(g, r.x(), r.y(), r.w(), r.h(), lit);
			if (lit < 0.99f) Ui.glassShape(g, r.x(), r.y(), r.w(), r.h(), Ui.alpha((1 - lit) * (Ui.light() ? 0.6f : 0x22 / 255f), Ui.light() ? Ui.glassFill() : 0xFFFFFF), Ui.alpha((1 - lit) * (Ui.highContrast() ? 0.56f : 0.25f), Ui.fg()));
			Ui.text(g, LAYOUTS[i], bx + 6, cy + 6, Ui.BODY, on ? Ui.ink() : Ui.alpha(0.88f, Ui.fg()), Ui.TITLE);
			// the help always ends inside the card (it spilled past the border on narrow windows): smaller type if needed
			float hk = Ui.SMALL;
			while (hk > 0.66f && 19 + Ui.wrap(LAYOUT_HELP[i], Ui.STRONG, hk, cardW - 10).size() * 8.6f * hk / Ui.SMALL > 48) hk -= 0.04f;
			Ui.paragraph(g, LAYOUT_HELP[i], bx + 6, cy + 19, hk, cardW - 10, 8.6f * hk / Ui.SMALL, Ui.dim(), Ui.STRONG);
			layoutBoxes[i] = r;
		}
		float ry = cy + 62;
		String[] sp = {"Compact", "Comfortable", "Airy"};
		// keyboard focus on a row: the backlight behind it (one cue); the chosen option is lit by its underline
		for (int k = 1; k <= 3; k++) Ui.backlight(g, x - 4, ry + 4 + (k - 1) * 20, w + 8, 17, anim("rowLight" + k, focusRow == k && keyboard ? 1 : 0, 180, false));
		// the same names as in Settings > HUD and Accessibility
		float col = Math.max(52, Ui.width("Hotbar spacing", Ui.STRONG, Ui.BODY) + 10);
		label(g, "Hotbar spacing", x, ry, focusRow == 1);
		segmented(g, c, x + col, ry, sp, spacing, spacingBoxes);
		ry += 20;
		label(g, "Size", x, ry, focusRow == 2);
		segmented(g, c, x + col, ry, SIZES, size, sizeBoxes);
		ry += 20;
		label(g, "Motion", x, ry, focusRow == 3);
		segmented(g, c, x + col, ry, new String[] {"Full", "Reduced"}, reduced ? 1 : 0, motionBoxes);
	}

	private void tryStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		String slots = NexusController.slotKeys(), alt = NexusController.keyName(expand());

		check(g, c, x, y + 2, "Switch slots", switches >= 2, Math.min(2, switches) + " of 2");
		check(g, c, x, y + 16, "Hold " + alt + " to read the full lore", readLore, null);
		check(g, c, x, y + 30, "Open Nexus (" + NexusController.keyName(NoctenClient.openNexus) + ") and pick a command", nexusPicked, null);
	}

	private void check(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, String label, boolean done, String note) {
		float a = anim("check:" + label, done ? 1 : 0, Ui.TOGGLE_MS, false);
		Ui.diamondRing(g, x + 5, y + 4, 9, Ui.alpha(0xC0, Ui.fg()));
		if (a > 0.01f) {
			Ui.diamond(g, x + 5, y + 4, 9, Ui.alpha(a, Ui.accent()));
			Ui.icon2(g, "check", x + 1.5f, y + 0.5f, 7, Ui.alpha(a, Ui.light() ? Ui.lightPalette().card() : c.background()));
		}
		float tw = Ui.text(g, label, x + 14, y, Ui.BODY, done ? Ui.ink() : Ui.dim(), Ui.STRONG);
		if (note != null && !done) Ui.text(g, note, x + 14 + tw + 6, y + 0.8f, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	private void nexusStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		String key = NexusController.keyName(NoctenClient.openNexus);

		float iy = y + 2, pitch = w / 9;
		nexusBox = new Ui.Rect(x, iy - 4, w, 26);
		float open = anim("nexusOpen", nexusOpen ? 1 : 0, Ui.PANEL_MS, false);
		for (int i = 0; i < 9; i++) {
			float ix = x + pitch * i + pitch / 2;
			boolean on = nexusOpen && i == nexusCursor;
			if (on) {
				Ui.diamond(g, ix, iy + 7, 20, Ui.alpha(0xC0, Ui.light() ? Ui.glassFill() : c.deep()));
				Ui.diamondRing(g, ix, iy + 7, 20, Ui.solid(Ui.lightTone()));
			}
			if (open > 0.01f) Ui.icon(g, NexusController.commandIcon(ClientPrefs.nexusCommand(i)), ix - 6, iy + 1, 12,
				Ui.alpha(open, on ? Ui.lightTone() : Ui.light() ? Ui.fg() : Ui.mix(0xFFFFFF, c.structure(), 0.35f)));
			else Ui.diamond(g, ix, iy + 7, 4, Ui.alpha(0x90, Ui.fg()));
			Ui.textCenter(g, NexusController.keyName(Minecraft.getInstance().options.keyHotbarSlots[i]), ix, iy + 18.5f, 0.62f, Ui.faint(), Ui.STRONG);
		}
		String line = nexusResult != null ? nexusResult : nexusOpen ? NexusController.commandName(ClientPrefs.nexusCommand(nexusCursor)) + ": "
			+ NexusController.commandHelp(ClientPrefs.nexusCommand(nexusCursor)) : "Press " + key + " to open it.";
		Ui.text(g, line, x, iy + 31, Ui.SMALL, nexusResult != null ? Ui.link() : Ui.ink(), Ui.STRONG);
	}

	private static void label(GuiGraphicsExtractor g, String s, float x, float y, boolean focus) {
		Ui.text(g, s, x, y, Ui.BODY, focus ? Ui.ink() : Ui.dim(), Ui.STRONG);
	}

	/** The Settings segmented choice: text on one shared baseline, the chosen option lit by its underline. */
	private void segmented(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, String[] opts, int chosen, Ui.Rect[] boxes) {
		Ui.Rect[] r = Ui.segments(g, x + 4, y, opts, chosen, Ui.BODY, mx, my);
		System.arraycopy(r, 0, boxes, 0, Math.min(r.length, boxes.length));
	}

	private void controls(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		// Back on the left, progress in the middle, Use defaults, Skip and Next on the right.
		backBox = null;
		if (step > 0) {
			backBox = new Ui.Rect(x - 2, y, 36, 15);
			Ui.actionLink(g, "← Back", x, y + 3.8f, Ui.BODY, backBox.hit(mx, my));
		}
		float tl = x + 52, tw = 46;
		Ui.line(g, tl - 6, y + 7.5f, tl + tw + 6, y + 7.5f, 0.8f, Ui.alpha(0xB0, Ui.accent()));
		for (int i = 0; i < STEPS; i++) {
			float dx = tl + tw * i / (STEPS - 1);
			boolean on = i == step;
			// progress: the step you are on is lit (filled, with its light), the steps done are filled, the rest hollow
			if (on && Fx.lights()) Fx.glowDiamond(g, dx, y + 7.5f, 22, Ui.alpha(Ui.light() ? 0.25f : 0.45f, Ui.lightTone()));
			int lit = Ui.light() ? Ui.fg() : Ui.mix(c.selection(), 0xFFFFFF, 0.2f);
			Ui.diamond(g, dx, y + 7.5f, on ? 8 : 5, on ? Ui.solid(lit) : i < step ? Ui.solid(Ui.accent()) : Ui.solid(Ui.light() ? Ui.lightPalette().card() : Ui.mix(c.deep(), c.background(), 0.4f)));
			if (!on && i > step) Ui.diamondRing(g, dx, y + 7.5f, 5, Ui.solid(Ui.accent()));
			if (on && Ui.highContrast()) Ui.diamondRing(g, dx, y + 7.5f, 8, Ui.ink());
			dotBoxes[i] = new Ui.Rect(dx - 6, y, 12, 15);
		}
		String next = step == STEPS - 1 ? "Finish" : "Next";
		float lw = Ui.width(next, Ui.TITLE, Ui.BODY), bw = lw + 40, bx = x + w - bw;
		nextBox = new Ui.Rect(bx, y, bw, 15);
		Ui.buttonSurface(g, nextBox, true, nextBox.hit(mx, my));
		Ui.text(g, next, bx + 7, y + 3.8f, Ui.BODY, Ui.solid(c.background()), Ui.TITLE);
		// the key hint on the lit button: dark enough to read on every theme's highlight (tan on cream in Paper was 2:1)
		Ui.text(g, "Enter", bx + bw - 26, y + 4.6f, Ui.SMALL, Ui.solid(Ui.mix(c.background(), c.highlight(), 0.28f)), Ui.STRONG);
		float sw = Ui.width("Skip", Ui.STRONG, Ui.BODY);
		float sx = bx - 10 - sw;
		skipBox = new Ui.Rect(sx - 3, y, sw + 6, 15);
		Ui.actionLink(g, "Skip", sx, y + 3.8f, Ui.BODY, skipBox.hit(mx, my));
		float dw = Ui.width("Use defaults", Ui.STRONG, Ui.BODY);
		float dx = sx - 10 - dw;
		defaultsBox = new Ui.Rect(dx - 3, y, dw + 6, 15);
		Ui.actionLink(g, "Use defaults", dx, y + 3.8f, Ui.BODY, defaultsBox.hit(mx, my));
	}

	/** Slot switches made from this screen (keys, wheel) count for step 2. */
	private void trackSlots() {
		var pl = Minecraft.getInstance().player;
		if (pl == null) return;
		int s = pl.getInventory().getSelectedSlot();
		if (lastSlot >= 0 && s != lastSlot && step == 2) switches++;
		lastSlot = s;
	}

	private void selectSlot(int i) {
		var pl = Minecraft.getInstance().player;
		if (pl != null) pl.getInventory().setSelectedSlot(Math.clamp(i, 0, 8));
	}

	// ---- input ----
	/** The bound-key actions of the hotbar step, for a key press or a mouse button (a key can be bound to either). */
	private boolean bound(java.util.function.Predicate<KeyMapping> hit) {
		var k = NoctenClient.openNexus;
		if (k != null && hit.test(k)) { nexusOpen = !nexusOpen; nexusResult = null; return true; }
		if (expand() != null && hit.test(expand())) { expand().setDown(true); readLore = true; return true; }
		var slots = Minecraft.getInstance().options.keyHotbarSlots;
		for (int i = 0; i < 9; i++) {
			if (!hit.test(slots[i])) continue;
			if (nexusOpen) { nexusCursor = i; pickNexus(); } else selectSlot(i);
			return true;
		}
		return false;
	}

	private static boolean down(KeyMapping k, KeyEvent e) { return k != null && !k.isUnbound() && k.matches(e); }
	private static boolean down(KeyMapping k, MouseButtonEvent e) { return k != null && !k.isUnbound() && k.matchesMouse(e); }

	@Override
	protected boolean key(int key, int mods) {
		if (finishAt >= 0 && key != 256) return true;
		skipIntro();
		if (key == 256) { finish(false); return true; }
		if (key == 257 || key == 335) {
			if (step == 2 && nexusOpen && nexusResult == null) { pickNexus(); return true; } // first Enter picks, the next goes on
			next();
			return true;
		}
		switch (step) {
			case 0 -> {
				if (key == 263 || key == 262) { pickTheme(Math.floorMod(theme + (key == 262 ? 1 : -1), Themes.values().length)); return true; }
				if (key == 32) { next(); return true; }
			}
			case 1 -> {
				switch (key) {
					case 265 -> { focusRow = Math.floorMod(focusRow - 1, 4); return true; }
					case 264 -> { focusRow = Math.floorMod(focusRow + 1, 4); return true; }
					case 263, 262 -> {
						int d = key == 262 ? 1 : -1;
						switch (focusRow) {
							case 0 -> { setLayout(Math.floorMod(layout + d, 3)); narrate(LAYOUTS[layout]); }
							case 1 -> { spacing = Math.floorMod(spacing + d, 3); narrate(SPACINGS[spacing].label); }
							case 2 -> { size = Math.floorMod(size + d, 4); narrate(SIZES[size]); }
							default -> { reduced = !reduced; motionTouched = true; narrate(reduced ? "Reduced motion" : "Full motion"); }
						}
						preview();
						return true;
					}
					case 32 -> { next(); return true; }
					default -> { }
				}
			}
			default -> {
				if (keyEvent != null && bound(k -> down(k, keyEvent))) return true;
				if (nexusOpen && (key == 263 || key == 262)) { nexusCursor = Math.floorMod(nexusCursor + (key == 262 ? 1 : -1), 9); nexusResult = null; narrate(NexusController.commandName(ClientPrefs.nexusCommand(nexusCursor))); return true; }
				if (!nexusOpen) {
					if (key == 263 || key == 262) { var pl = Minecraft.getInstance().player; if (pl != null) selectSlot(Math.floorMod(pl.getInventory().getSelectedSlot() + (key == 262 ? 1 : -1), 9)); return true; }
				}
			}
		}
		if (key == 258) { go(step + (shift(mods) ? -1 : 1)); return true; }
		return false;
	}

	/** A layout card also sets the spacing it goes with; the Spacing row can still override it. */
	private void setLayout(int l) {
		layout = l;
		spacing = l == 0 ? 0 : HotbarLayout.Spacing.DEFAULT.ordinal();
	}

	private void pickTheme(int i) {
		theme = i;
		pickedAt = Fx.millis();
		preview();
		Fx.sound(Fx.Sound.CLICK);
		narrate(Themes.values()[theme].displayName());
	}

	private void pickNexus() {
		nexusPicked = true;
		nexusResult = NexusController.commandName(ClientPrefs.nexusCommand(nexusCursor)) + " would open now (this is only a preview).";
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (down(expand(), e)) expand().setDown(false);
		return super.keyReleased(e);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (down(expand(), e)) expand().setDown(false);
		return super.mouseReleased(e);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		if (step != 2 || nexusOpen) return false;
		var pl = Minecraft.getInstance().player;
		if (pl != null) selectSlot(Math.floorMod(pl.getInventory().getSelectedSlot() + (amount < 0 ? 1 : -1), 9));
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (finishAt >= 0) return true;
		skipIntro();
		if (button != LEFT) return step >= 2 && mouseEvent != null && bound(k -> down(k, mouseEvent)); // a key bound to a mouse button
		if (nextBox != null && nextBox.hit(x, y)) { next(); return true; }
		if (backBox != null && backBox.hit(x, y)) { go(step - 1); return true; }
		if (skipBox != null && skipBox.hit(x, y)) { finish(false); return true; }
		if (defaultsBox != null && defaultsBox.hit(x, y)) { useDefaults(); return true; }
		for (int i = 0; i < STEPS; i++) if (dotBoxes[i] != null && dotBoxes[i].hit(x, y)) { go(i); return true; }
		if (step == 0) for (int i = 0; i < themeBoxes.length; i++) if (themeBoxes[i] != null && themeBoxes[i].hit(x, y)) { pickTheme(i); return true; }
		if (step == 1) {
			for (int i = 0; i < 3; i++) if (layoutBoxes[i] != null && layoutBoxes[i].hit(x, y)) { setLayout(i); focusRow = 0; preview(); return true; }
			for (int i = 0; i < 3; i++) if (spacingBoxes[i] != null && spacingBoxes[i].hit(x, y)) { spacing = i; focusRow = 1; preview(); return true; }
			for (int i = 0; i < 4; i++) if (sizeBoxes[i] != null && sizeBoxes[i].hit(x, y)) { size = i; focusRow = 2; preview(); return true; }
			for (int i = 0; i < 2; i++) if (motionBoxes[i] != null && motionBoxes[i].hit(x, y)) { reduced = i == 1; motionTouched = true; focusRow = 3; preview(); return true; }
		}
		if (step == 2 && nexusBox != null && nexusBox.hit(x, y)) {
			if (!nexusOpen) { nexusOpen = true; return true; }
			nexusCursor = Math.clamp((int) ((x - nexusBox.x()) / (nexusBox.w() / 9)), 0, 8);
			pickNexus();
			return true;
		}
		return step >= 2 && mouseEvent != null && bound(k -> down(k, mouseEvent));
	}

	private void release() { if (expand() != null) expand().setDown(false); }

	@Override
	public void onClose() { finish(false); }

	@Override
	public boolean isPauseScreen() { return false; }

	@Override
	public void removed() {
		if (!finished) NoctenState.cancelDraft();
		release();
		super.removed();
	}

	@Override
	public String toString() { return "Onboarding step " + (step + 1) + " " + TITLES[step].toLowerCase(Locale.ROOT); }
}
