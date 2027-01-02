package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.Burst;
import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.Ease;
import dev.caspel.nocten.core.HitFeedback;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.Knot;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.SlotSwitchController;
import dev.caspel.nocten.core.ThemeStyle;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.Trail;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Version-independent HUD drawing. Layout comes from core on the 360 gu design grid; one gu is
 * guiHeight/360 GUI units. Anything that differs between Minecraft releases goes through HudBridge.
 */
final class NoctenHud {
	private static final ItemStack[] shown = new ItemStack[9];
	private static final long[] hashes = new long[9];
	private static long lastFrame, combatUntil;
	private static int lastSelected = -1;

	/** GUI-unit lift for vanilla status rows so they sit 35.5 gu above the thread, like the design. */
	static float statusLift(int guiHeight) {
		return -(float) (44.5 * guiHeight / 360.0 - 34.5);
	}

	/**
	 * GUI units per gu. Automatic: the screen is 360 gu tall. Settings > HUD > Size fixes it at 2, 3 or 4 physical pixels
	 * per gu instead (never larger than the screen allows); the bottom group then stays anchored to the bottom edge.
	 */
	static double unit(GuiGraphicsExtractor g) { return unit(g.guiHeight()); }

	/** {@link #unit(GuiGraphicsExtractor)} for a screen {@code guiHeight} GUI units tall (menus convert with it, MenuSpace). */
	static double unit(int guiHeight) {
		int size = NoctenState.settings().active().features().size();
		double auto = guiHeight / 360.0;
		if (size == 0) return auto;
		return Math.min(size / (double) Minecraft.getInstance().getWindow().getGuiScale(), guiHeight / 320.0);
	}

	/** Vertical shift (GUI units) that keeps bottom-anchored HUD parts on the bottom edge when the size is fixed. */
	static float bottomShift(GuiGraphicsExtractor g, double u) { return (float) (g.guiHeight() - 360 * u); }

	/** The hotbar layout for this frame: the profile's curve and spacing, narrowed when the screen is too narrow. */
	static HotbarLayout layout(GuiGraphicsExtractor g, Settings.Profile prof) {
		return layout(g.guiHeight(), g.guiWidth() / unit(g), prof);
	}

	static HotbarLayout layout(int guiHeight, double widthGu, Settings.Profile prof) {
		return HotbarLayout.fitted(guiHeight, prof.curvature(), prof.features().spacing(), widthGu);
	}

	/** Counts HUD frames (the minimap and waypoints gather and paint once per frame), and the last frame's length. */
	static long frame;
	static double frameDt;

	// ---- cost of the HUD, only while a test or a profile asks for it (one boolean read otherwise) ----
	private static final long[] cost = new long[1024], wall = new long[1024], alloc = new long[1024];
	/**
	 * Bytes the render thread has allocated so far, when the game test supplies a probe (it uses the JDK's
	 * com.sun.management bean; the mod itself never touches it). Null: allocations are not recorded.
	 */
	private static java.util.function.LongSupplier allocProbe;

	/** Test hook: the allocation probe (see {@link #allocProbe}), or null. */
	public static void allocProbe(java.util.function.LongSupplier probe) { allocProbe = probe; }

	/** Sorted bytes allocated by each of the last up-to-1024 HUD extractions (empty without a probe). */
	public static long[] extractionAlloc() { return allocProbe == null ? new long[0] : sorted(alloc); }
	private static long costN;
	private static boolean profiling;
	private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();

	/** Starts (or stops) recording the CPU and wall time of each HUD extraction on the render thread. */
	public static void profile(boolean on) { profiling = on && THREADS.isCurrentThreadCpuTimeSupported(); costN = 0; java.util.Arrays.fill(LAP, 0); }

	/** Sorted CPU times (ns) of the last up-to-1024 HUD extractions (thread CPU time, not wall time). */
	public static long[] extractionCosts() { return sorted(cost); }

	/** Sorted wall-clock times (ns) of the same extractions; larger than CPU time when the thread was descheduled. */
	public static long[] extractionWall() { return sorted(wall); }

	private static long[] sorted(long[] a) {
		long[] c = java.util.Arrays.copyOf(a, (int) Math.min(costN, a.length));
		java.util.Arrays.sort(c);
		return c;
	}

	// time per section of a frame, summed (ns): 1 set-up, 2 thread, 3 node, items and numbers, 4 extras (hearts, minimap, effects), 5 nexus and pennant
	private static final long[] LAP = new long[8];
	private static long lapT, baseline, baselineN;

	/** Mean ms the engine itself needs for 470 plain fills (a calibration of this machine), or 0. */
	/** Frames recorded since profiling started (not capped at the ring size). */
	public static long frames() { return costN; }

	public static double baselineMillis() { return baselineN == 0 ? 0 : baseline / 1e6 / baselineN; }

	private static void lap(int i) {
		if (!profiling) return;
		long n = System.nanoTime();
		if (i > 0) LAP[i] += n - lapT;
		lapT = n;
	}

	/** Mean milliseconds per frame spent in each section of {@link #extract0} (see the LAP comment), for the profile. */
	public static double[] sectionMillis() {
		double[] r = new double[LAP.length];
		for (int i = 0; i < r.length; i++) r[i] = costN == 0 ? 0 : LAP[i] / 1e6 / Math.min(costN, 1 << 30);
		return r;
	}

	static void extract(GuiGraphicsExtractor g) {
		if (!Guard.on(Guard.HOTBAR)) { hideItems = false; pennantShown = 0; HudSignals.chatLift(0); return; } // the game's own hotbar is back (HudBridge)
		// the HUD is always drawn for the world, never on a menu's light surface (the Theme screen draws it in its scenes)
		boolean lit = Ui.light(false);
		float op = Fx.opacity;
		int depth = Guard.depth(g);
		try { extractTimed(g); }
		catch (RuntimeException | LinkageError e) { Guard.unwind(g, depth); hideItems = false; Guard.fail(Guard.HOTBAR, e); } // a broken item or mod: never the end of the session
		finally { Fx.restore(op); Ui.light(lit); }
	}

	private static void extractTimed(GuiGraphicsExtractor g) {
		if (!profiling) { extract0(g); return; }
		if ((costN & 63) == 0) { // every 64th frame: the engine's own price of 470 fills with a matrix push each, drawn almost clear
			long b0 = THREADS.getCurrentThreadCpuTime();
			for (int i = 0; i < 470; i++) { g.pose().pushMatrix(); g.pose().translate(i % 7, 0); g.pose().scale(2, 2); g.fill(0, 0, 1, 1, 0x01000000); g.pose().popMatrix(); }
			baseline += THREADS.getCurrentThreadCpuTime() - b0; baselineN++;
		}
		var probe = allocProbe;
		long a0 = probe == null ? 0 : probe.getAsLong();
		long c0 = THREADS.getCurrentThreadCpuTime(), w0 = System.nanoTime();
		try { extract0(g); } finally {
			long w1 = System.nanoTime(), c1 = THREADS.getCurrentThreadCpuTime();
			int k = (int) (costN++ & (cost.length - 1));
			cost[k] = c1 - c0;
			wall[k] = w1 - w0;
			alloc[k] = probe == null ? 0 : probe.getAsLong() - a0;
		}
	}

	private static void extract0(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Player p = mc.player;
		if (p == null) return;
		Guard.probe(Guard.HOTBAR);
		frame++;
		Settings.Profile prof = NoctenState.settings().active();
		Ui.sync();
		try { Ui.pixelsPerGu(unit(g) * mc.getWindow().getGuiScale()); } catch (RuntimeException ignored) { /* no window */ } // the HUD's own Size
		PrismRuntime.tick();
		ContainerSkin.release();
		ThemeStyle style = NoctenState.style();
		// Follow the world: the accent leans toward the time of day, the weather and the dimension (never in the Theme editor)
		if (mc.gui.screen() instanceof ThemeScreen) HudSignals.tint().off(); else HudSignals.updateTint(mc, prof.features());
		Themes.Colors c = HudSignals.hud(NoctenState.shownColors());
		float wt = (float) style.shape().weightScale();
		int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, sel = p.getInventory().getSelectedSlot();
		long now = Fx.millis();
		if (p.hurtTime > 0) combatUntil = now + 5000;
		// the fight itself (a hit taken in the last 5 s, or Shift's fight window), not the profile: Combat kept by hand
		// (pause rail, a server's fixed profile) must not hide the compass, minimap and clock for good
		boolean combat = now < combatUntil || ShiftController.fighting();
		SlotSwitchController ctl = NoctenState.controller(sel);
		ctl.setReducedMotion(!Fx.travel() || prof.reducedMotion());
		double dt = lastFrame == 0 ? 0 : Math.clamp((now - lastFrame) / 1000.0, 0, 0.1);
		lastFrame = now;
		frameDt = dt;
		shimmerLag += dt * 1000 * (1 - HudSignals.tint().shimmer()); // rain and thunder slow the shimmer down
		float hp = p.getHealth();
		if (lastHp >= 0 && hp < lastHp - 0.01f) hurtAt = now;
		lastHp = hp;
		// Recording mode: the whole Nocten HUD fades out over 200 ms (the hand and the crosshair are the game's)
		float rec = HudSignals.recordingOpacity(dt);
		hideItems = rec < 0.5f;
		float recPrev = Fx.fade(rec);
		try {
			if (rec > 0.001f) draw(g, mc, p, prof, style, c, wt, w, h, cx, sel, now, combat, ctl, dt);
			else { sync(mc, p, ctl, sel, now); ctl.step(dt * style.motion().scale()); pennantShown = 0; }
		} finally {
			Fx.restore(recPrev);
			hideItems = false;
		}
		recordingToast(g, c, cx, unit(g), now);
	}

	private static float lastHp = -1;
	/** 1 normally, 0 while a skinned container is open (the thread and its items fade out under it). */
	private static float containerVeil = 1;
	private static long hurtAt = Long.MIN_VALUE / 2;
	private static double shimmerLag;
	/** True while recording mode fades the HUD: item models cannot fade, so they leave at half opacity. */
	private static boolean hideItems;

	/** "HUD hidden" the first time recording mode is used in a session, with the key that brings it back. */
	private static void recordingToast(GuiGraphicsExtractor g, Themes.Colors c, int cx, double u, long now) {
		long age = HudSignals.toastAge(now);
		if (age < 0) return;
		float a = (float) Math.min(Ease.clamp01(age / 180.0), Ease.clamp01((HudSignals.TOAST_MS - age) / 400.0));
		String key = NoctenClient.recordHud == null || NoctenClient.recordHud.isUnbound() ? "the same key"
			: NoctenClient.recordHud.getTranslatedKeyMessage().getString();
		String t = "HUD hidden for recording. Press " + key + " to bring it back.";
		float k = 0.9f, tw = Ui.width(t, Ui.STRONG, k), bw = tw + 22, x = (float) (cx / u - bw / 2), y = 18;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float prev = Fx.fade(a);
		Ui.glassShape(g, x, y, bw, 15, Ui.alpha(Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f)), Ui.alpha(Ui.edge(0x18), 0xFFFFFF));
		Ui.diamond(g, x + 8, y + 7.5f, 3.6f, Ui.solid(c.selection()));
		Ui.text(g, t, x + 14, y + 4, k, Ui.WHITE, Ui.STRONG);
		Fx.restore(prev);
		g.pose().popMatrix();
	}

	private static final float[] BREAKS = new float[512];

	private static void draw(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Profile prof, ThemeStyle style, Themes.Colors c,
			float wt, int w, int h, int cx, int sel, long now, boolean combat, SlotSwitchController ctl, double dt) {

		lap(0);
		HotbarLayout lay = layout(g, prof);
		double u = unit(g);
		float dy = bottomShift(g, u);
		// The Nocten inventory owns the items, stats and pennant while it is open; the thread and knot lift 42 gu above it.
		boolean inv = InventorySkin.owning();
		if (inv) dy -= (float) (dev.caspel.nocten.core.InventoryLayout.HUD_LIFT * u);
		// A skinned container (chest, furnace...) shows the hotbar as wells in its card: the thread, its items and the
		// vitals on it fade out (160 ms) instead of being drawn twice, crisp, over the card.
		containerVeil = Ui.approach(containerVeil, ContainerSkin.owning() ? 0 : 1, dt, 160, false);
		float veilPrev = Fx.fade(containerVeil);
		boolean hidePrev = hideItems;
		if (containerVeil < 0.5f) hideItems = true;
		sync(mc, p, ctl, sel, now);
		double motionDt = dt * style.motion().scale();
		ctl.step(motionDt);
		if (p.isSpectator()) {
			// A spectator has no hotbar of items: the game's spectator menu (the number keys) owns that row. No thread,
			// items, node or pennant under it; the compass, minimap and the other top widgets stay.
			Fx.restore(veilPrev);
			hideItems = hidePrev;
			pennantShown = 0;
			tagAlpha = 0;
			HudSignals.chatLift(0);
			HudExtras.draw(g, mc, p, prof, lay, c, cx, u, dy, combat, now);
			return;
		}

		g.pose().pushMatrix();
		// a hit makes the thread (and what hangs on it) shiver for 200 ms; not with Reduced motion
		float shiver = prof.reducedMotion() ? 0 : (float) (HitFeedback.shiver(now - hurtAt) * u);
		g.pose().translate(0, dy + shiver);
		boolean crit = HudExtras.critical(p);
		boolean strong = prof.features().strongSelection();
		// Thread (DESIGN_SPEC): dark under-stroke 3.4 gu, white 1 gu at 62%, experience 2 gu in the structure colour,
		// and the node: a diamond of half-diagonal 15 gu, deep inside, which the thread itself rises into (the knot).
		double nodeX = NexusController.open() ? lay.slotX(NexusController.cursor() + 1) : lay.fromNominal(ctl.nodeX());
		boolean redLeft = crit && prof.features().criticalBorders();
		float xp = p.experienceProgress, xe = (float) lay.xpExtent(), xpEnd = -xe + 2 * xe * xp;
		boolean square = style.shape().slot() == ThemeStyle.Node.SQUARE;
		boolean lights = Fx.lights(), travel = Fx.travel() && !prof.reducedMotion();
		boolean animate = travel && !NexusController.open();
		float arrival = animate ? (float) ctl.arrival() : 0;
		float lift = animate ? (float) ctl.lift() : 0;
		if (animate && lights) {
			// A reversal must not leave the comet in front of the knot.
			if (sel != trailSlot && (nodeX - trail.tail()) * (lay.slotX(sel + 1) - nodeX) < 0) trail.jump(nodeX);
			trail.follow(nodeX, motionDt);
		} else trail.jump(nodeX);
		trailSlot = sel;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float cxg = (float) (cx / u);
		float gap = square ? 0 : (float) Knot.breakDistance(HALF);
		if (lights) threadLight(g, lay, cxg, c, xp > 0 ? xpEnd : -999, now, travel);
		// The thread as joined strokes: about 8 gu apart (2.5 gu in the faded ends), with extra breaks at the experience
		// ends, the red part and the knot gap. It used to be one rectangle per screen pixel, about 3500 fills a frame.
		float ext = (float) lay.threadExtent();
		int nb = 0;
		for (float gx = -ext; gx < ext && nb < BREAKS.length - 8; gx += ext - Math.abs(gx) < 40 ? 2.5f : 8f) BREAKS[nb++] = gx;
		BREAKS[nb++] = ext;
		BREAKS[nb++] = -xe;
		BREAKS[nb++] = xpEnd;
		if (redLeft) BREAKS[nb++] = -18;
		if (gap > 0) { BREAKS[nb++] = (float) nodeX - gap; BREAKS[nb++] = (float) nodeX + gap; }
		java.util.Arrays.sort(BREAKS, 0, nb);
		for (int bi = 0; bi + 1 < nb; bi++) {
			float ax = BREAKS[bi], bx = BREAKS[bi + 1];
			if (bx - ax < 1e-3f || ax < -ext || bx > ext + 1e-3f) continue;
			float mid = (ax + bx) / 2;
			if (gap > 0 && Math.abs(mid - nodeX) < gap) continue; // the knot draws the thread here
			float ya = (float) lay.base(ax) + 0.5f, yb = (float) lay.base(bx) + 0.5f;
			float fade = (float) Math.max(0, Math.min(1, (ext - Math.abs(mid)) / 40));
			Ui.bar(g, cxg + ax, ya, cxg + bx, yb, 3.4f * wt, alpha(Ui.shade(0.42f) * fade, c.shadow()));
			boolean red = redLeft && mid < -18;
			if (mid >= -xe && mid <= xpEnd && xp > 0 && !red) Ui.bar(g, cxg + ax, ya, cxg + bx, yb, 2 * wt, alpha(fade, c.structure()));
			else Ui.bar(g, cxg + ax, ya, cxg + bx, yb, wt, alpha((red ? 1f : 0.62f) * fade, red ? c.danger() : 0xFFFFFF));
		}
		lap(2);
		if (animate && lights) comet(g, lay, cxg, c, nodeX, gap);
		levelSweep(g, lay, cxg, c, now, travel);
		if (xp > 0 && Math.abs(xpEnd - nodeX) > 13) Ui.diamond(g, cxg + xpEnd, (float) lay.base(xpEnd), 2, Ui.alpha(Ui.highContrast() ? 255 : 170, Ui.WHITE));
		float nx = cxg + (float) nodeX, ny = (float) (lay.base(nodeX) - 14.5 - 1.35 * lift);
		// The node's light: a soft halo in the selection colour, stronger with Strong selection.
		if (lights) {
			Fx.glowDiamond(g, nx, ny, 54 + 12 * arrival, alpha((strong ? .30f : .18f) + .32f * arrival, c.selection()));
			if (arrival > 0) Fx.glow(g, nx, ny - 11, 34, 13, alpha(.42f * arrival, c.selection()));
		}
		int stroke = lights ? Ui.solid(Ui.mix(c.selection(), Ui.WHITE, .52f * arrival)) : Ui.WHITE;
		// Shape > Slot: the diamond of the design, or the same node turned into a square.
		if (square) {
			g.pose().pushMatrix();
			g.pose().translate(nx, ny);
			g.pose().rotate((float) (Math.PI / 4));
			g.pose().scale(0.9f, 0.9f);
			g.pose().translate(-nx, -ny);
		}
		Ui.diamond(g, nx, ny, strong ? 35 : 33.4f, alpha(lights ? Ui.shade(0.45f) : 1f, c.shadow()));
		// the well under the held item: the glass tone, or on Paper (the light theme) the paper well of its inventory
		int well = Ui.paper() ? Ui.lightPalette().well() : c.deep();
		Ui.diamond(g, nx, ny, 30, alpha(lights ? Math.min(1f, (Ui.paper() ? 0.92f : 0.84f) * (float) style.material().tintScale()) : 1f, well));
		if (lights && (strong || arrival > 0)) Ui.diamond(g, nx, ny, 30, alpha((strong ? .22f : 0) + .12f * arrival, c.selection()));
		if (square) {
			if (strong) Ui.diamondRing(g, nx, ny, 32, stroke);
			Ui.diamondRing(g, nx, ny, 30, stroke);
			g.pose().popMatrix();
		} else knot(g, lay, cxg, (float) nodeX, ny, c, wt, strong, stroke);
		if (!NexusController.open()) {
			ItemStack held = p.getInventory().getItem(sel);
			if (Durability.ringShown(prof.features().heldDurability(), held.isDamageableItem(), held.getDamageValue(), held.getMaxDamage()))
				durabilityRing(g, nx, ny, Durability.left(held.getDamageValue(), held.getMaxDamage()), c, now, prof.reducedMotion(), square);
			if (animate && lights) rareSweep(g, nx, ny, now);
		}
		g.pose().popMatrix();

		double restFit = heldFit(square, (strong ? 2.3 : 1.8) * wt, HELD_REST_MARGIN), peakFit = heldFit(square, (strong ? 2.3 : 1.8) * wt, HELD_PEAK_MARGIN);
		boolean nexus = NexusController.open();
		for (int s = 1; s <= 9; s++) {
			ItemStack st = p.getInventory().getItem(s - 1);
			if (nexus) { NexusController.slotIcon(g, s, cx + lay.slotX(s) * u, lay.slotY(s) * u, u, c); continue; }
			float breathe = (float) Ease.swell(breaths[s - 1].progress(now));
			if (travel && breathe > 0 && lights) {
				g.pose().pushMatrix();
				g.pose().scale((float) u, (float) u);
				Fx.glow(g, cxg + (float) lay.slotX(s), (float) lay.slotY(s), 30, 30, alpha(0.45f * breathe, c.structure()));
				g.pose().popMatrix();
			}
			double grow = travel ? 1 + 0.14 * breathe : 1;
			// Fit (the node's own geometry, see heldFit): the item under the node shrinks to the room inside the knot's
			// stroke, with a margin that its arrival and lift accent never use up; the neighbours make room by easing
			// up to 2.6 gu outwards.
			double dn = Math.abs(lay.slotX(s) - nodeX), pitch = Math.max(1, lay.pitch());
			double under = Ease.inOutSine(Math.max(0, 1 - dn / (0.6 * pitch)));
			double push = Math.signum(lay.slotX(s) - nodeX) * 2.6 * Math.max(0, 1 - dn / (2 * pitch)) * Math.min(1, dn / (0.5 * pitch));
			// Only the destination responds. Passing beneath the knot never lifts a skipped item.
			boolean active = s == sel + 1;
			// it rises with the node (the same 1.35 gu lift), so it stays centred on the diamond
			double rise = active ? 1.35 * lift : 0;
			// the accent: it dips 3 % while the knot sets off (lift < 1) and swells to peakFit on contact (arrival); at
			// rest (lift 1, arrival 0) and with Reduced motion it is restFit exactly
			double accent = active && animate ? (peakFit - restFit) * arrival - .03 * (1 - lift) : 0;
			double fit = Math.min(grow * (1 - (1 - restFit) * under) + accent, 1.14 - (1.14 - peakFit) * under);
			float ix = cx + (float) ((lay.slotX(s) + (active ? 0 : push) - 8 * fit) * u);
			float iy = (float) ((lay.slotY(s) - rise - 8 * fit) * u);
			if (!inv) item(g, mc, st, ix, iy, u * fit, ItemOverlay.Shape.hotbar(active, square));
		}
		if (inv) {
			g.pose().popMatrix();
			Fx.restore(veilPrev);
			hideItems = hidePrev;
			pennantShown = 0;
			return;
		}
		if (mc.gameMode != null && mc.gameMode.canHurtPlayer() && Guard.on(Guard.STATUS)) {
			int depth = Guard.depth(g);
			float op = Fx.opacity;
			try { Guard.probe(Guard.STATUS); StatusRows.draw(g, p, lay, c, cx, u, now, prof.reducedMotion()); }
			catch (RuntimeException | LinkageError e) { Guard.unwind(g, depth); Fx.restore(op); Guard.fail(Guard.STATUS, e); }
		}
		// the vanilla chat sits on "height - 40": lift it (ChatLiftMixin) until it clears the hearts row (survival, with
		// the absorption row when there is one) or, in creative, the top of the thread's items
		boolean vitals = mc.gameMode != null && mc.gameMode.canHurtPlayer();
		double topGu = vitals ? lay.heartY(0) - 5 - (p.getAbsorptionAmount() > 0 ? 8 : 0) : lay.slotY(1) - 10;
		double leftGu = vitals ? lay.heartsLeft() : lay.slotX(1) - 16;
		double chatRight = 12 + net.minecraft.client.gui.components.ChatComponent.getWidth(mc.options.chatWidth().get()) * mc.options.chatScale().get();
		HudSignals.chatLift(chatRight < cx + leftGu * u ? 0 : (int) Math.ceil((h - 40) - (topGu * u + dy) + 2));
		if (p.experienceLevel > 0) {
			String lv = Ui.num(p.experienceLevel);
			int col = c.structure() == 0xB9A0E7 ? 0xD9C6FF : c.highlight();
			double lp = levelUp.progress(now);
			float pop = travel && lp < 1 ? (float) (1 + 0.32 * Ease.swell(Math.min(1, lp * levelUp.durationMs() / 420.0))) : 1f;
			if (lp < 1) col = Ui.mix(col, 0xFFFFFF, (float) (1 - lp));
			float k = 1.02f * pop, lw = Ui.width(lv, Ui.STRONG, k);
			text(g, lv, cx / u - lw / 2, lay.levelY() - 5.4 - (pop - 1) * 4.5, k, Ui.solid(col), u);
		}
		g.pose().popMatrix();
		Fx.restore(veilPrev);
		hideItems = hidePrev;
		lap(3);
		HudExtras.draw(g, mc, p, prof, lay, c, cx, u, dy, combat, now);
		lap(4);
		int depth = Guard.depth(g);
		float op = Fx.opacity;
		if (Guard.on(Guard.NEXUS)) {
			try {
				g.pose().pushMatrix();
				g.pose().translate(0, dy);
				Guard.probe(Guard.NEXUS);
				NexusController.draw(g, mc, lay, c, cx, u);
				g.pose().popMatrix();
			} catch (RuntimeException | LinkageError e) { Guard.unwind(g, depth); Fx.restore(op); NexusController.close(); Guard.fail(Guard.NEXUS, e); }
		}
		// the item-lore pill is not drawn over a skinned container (the Nocten tooltip there names the item)
		boolean lore = !(mc.gui.screen() instanceof ThemeScreen) && !nexus && !ContainerSkin.owning() && Guard.on(Guard.LORE);
		try {
			g.pose().pushMatrix();
			g.pose().translate(0, dy);
			if (lore) Guard.probe(Guard.LORE);
			heldTagUpdate(p, prof, sel, lore, now, dt);
			if (lore) pennant(g, mc, ctl, lay, c, prof, sel + 1, cx, u, combat, now, travel ? motionDt : dt, travel);
			else pennantShown = 0;
			if (tagAlpha > 0.001f && lore) heldTag(g, mc, ctl, lay, c, prof, sel + 1, cx, u, now, travel);
			g.pose().popMatrix();
		} catch (RuntimeException | LinkageError e) {
			Guard.unwind(g, depth); Fx.restore(op);
			pennantShown = 0; lName = null; animOpen = 1; animW = -1; animLines = Long.MAX_VALUE / 4; animTravel = false; animSweep = -1;
			Guard.fail(Guard.LORE, e);
		}
		lap(5);
	}

	// ---- signature light (impact pass): every piece is a tinted sprite; nothing allocates per frame ----
	private static final double HALF = 15;
	/**
	 * How far an item's opaque pixels reach from the slot centre in the diamond's own measure (|x| + |y|, gu at scale
	 * 1): a sword's tip and hilt, a trident's ends, the outer corner of the corner pixel (a bow reaches 14, a pickaxe
	 * 13, a shovel 12; measured on the vanilla textures).
	 */
	private static final double ITEM_REACH = 16;
	/** What the held item keeps clear of the inner edge of the knot's stroke: at rest, and at the top of its accent. */
	private static final double HELD_REST_MARGIN = 0.45, HELD_PEAK_MARGIN = 0.1;

	/**
	 * The held item's scale for the node: the inner edge of the knot's Selection stroke ({@code th} gu, centred on the
	 * diamond of half-diagonal {@link #HALF}) lies at |x| + |y| = HALF - th / 2 * sqrt 2, and the item's corners must
	 * stay {@code margin} inside it (about 0.83 at rest, 0.85 at the accent's peak with the default 1.8 gu stroke). The
	 * square node (the diamond turned 45 degrees at 90%) measures by the larger of |x| and |y| instead, and keeps 90%.
	 */
	static double heldFit(boolean square, double th, double margin) {
		if (square) return Math.min(0.9, (HALF * 0.9 / Math.sqrt(2) - th / 2 - margin) / 8); // it always had room: 90% as before
		return (HALF - th / 2 * Math.sqrt(2) - margin) / ITEM_REACH;
	}
	private static final float[] KX = new float[Knot.MAX_POINTS], KY = new float[Knot.MAX_POINTS];
	private static int trailSlot;
	private static final Trail trail = new Trail(0);
	private static final Burst levelUp = new Burst(900);
	private static final Burst[] breaths = new Burst[9];
	static { for (int i = 0; i < 9; i++) breaths[i] = new Burst(340); }
	private static int lastLevel = -1;
	/** One shimmer every 8 s takes 2.8 s to run the thread from left to right. */
	private static final int SHIMMER_PERIOD = 8000, SHIMMER_RUN = 2800;

	/**
	 * Light along the thread: a soft lilac band under the experience part, a fainter one under the rest, and every few
	 * seconds a slow travelling shimmer (not with Reduced motion).
	 */
	private static void threadLight(GuiGraphicsExtractor g, HotbarLayout lay, float cxg, Themes.Colors c, float xpEnd, long now, boolean travel) {
		float e = (float) lay.threadExtent(), seg = 15, xe = (float) lay.xpExtent();
		for (float x = -e + 10; x < e - 10; x += seg) {
			float x1 = Math.min(x + seg, e - 10), mid = (x + x1) / 2;
			float fade = (float) Math.min(1, (e - Math.abs(mid)) / 50);
			boolean lit = mid >= -xe && mid <= xpEnd;
			Fx.glowLine(g, cxg + x, (float) lay.base(x) + 0.5f, cxg + x1, (float) lay.base(x1) + 0.5f, lit ? 9 : 7,
				alpha((lit ? 0.32f : 0.12f) * fade, c.structure()));
			if (lit) // a hot core on the part that carries the experience: the thread reads as light, not as a line
				Ui.line(g, cxg + x, (float) lay.base(x) + 0.5f, cxg + x1, (float) lay.base(x1) + 0.5f, 0.9f, alpha(0.55f * fade, Ui.mix(c.selection(), 0xFFFFFF, 0.5f)));
		}
		if (!travel) return;
		long ph = Math.floorMod(now - (long) shimmerLag, (long) SHIMMER_PERIOD);
		if (ph >= SHIMMER_RUN) return;
		double t = Ease.inOutSine(ph / (double) SHIMMER_RUN);
		float sx = (float) (-e + 2 * e * t);
		float fade = (float) Math.min(1, (e - Math.abs(sx)) / 45);
		float x0 = sx - 22, x1 = sx + 22;
		Fx.streak(g, cxg + x0, (float) lay.base(x0) + 0.5f, cxg + x1, (float) lay.base(x1) + 0.5f, 5, alpha(0.55f * fade, c.selection()));
		Fx.streak(g, cxg + sx - 7, (float) lay.base(sx - 7) + 0.5f, cxg + sx + 7, (float) lay.base(sx + 7) + 0.5f, 2.2f, alpha(0.7f * fade, 0xFFFFFF));
	}

	/** The comet: light on the thread between the lagging tail and the gliding node, brightest at the node. */
	private static void comet(GuiGraphicsExtractor g, HotbarLayout lay, float cxg, Themes.Colors c, double head, float gap) {
		// Stop at the join and limit the wake to two pitches, even across a full wrap.
		double lag = head - trail.tail(), dir = Math.signum(lag);
		double tail = head - dir * Math.min(Math.abs(lag), 2 * lay.pitch());
		double end = head - dir * gap;
		float k = (float) Ease.clamp01((Math.abs(lag) - gap) / 14);
		if (k < 0.02f) return;
		int n = 8;
		for (int i = 0; i < n; i++) {
			double a = tail + (end - tail) * i / n, b = tail + (end - tail) * (i + 1) / n;
			float w = (float) Math.pow((i + 1) / (double) n, 1.6);
			float ya = (float) lay.base(a) + 0.5f, yb = (float) lay.base(b) + 0.5f;
			Fx.glowLine(g, cxg + (float) a, ya, cxg + (float) b, yb, 8, alpha(0.6f * k * w, c.selection()));
			Ui.line(g, cxg + (float) a, ya, cxg + (float) b, yb, 0.7f + w, alpha(.85f * k * w, c.selection()));
		}
	}

	/** Level up: two lights run out from the level number along the thread (a brief glow without Reduced motion's travel). */
	private static void levelSweep(GuiGraphicsExtractor g, HotbarLayout lay, float cxg, Themes.Colors c, long now, boolean travel) {
		if (!levelUp.active(now)) return;
		double p = levelUp.progress(now);
		float e = (float) lay.threadExtent();
		if (!travel) {
			float a = (float) (1 - p) * 0.35f;
			for (float x = -e + 10; x < e - 10; x += 20)
				Fx.glowLine(g, cxg + x, (float) lay.base(x) + 0.5f, cxg + x + 20, (float) lay.base(x + 20) + 0.5f, 9, alpha(a, c.selection()));
			return;
		}
		float r = (float) (e * Ease.outCubic(p)), a = (float) Math.min(1, (1 - p) * 1.6);
		// the thread itself brightens behind the two lights
		for (float x = -r; x < r - 1; x += 20) {
			float x1 = Math.min(x + 20, r);
			Fx.glowLine(g, cxg + x, (float) lay.base(x) + 0.5f, cxg + x1, (float) lay.base(x1) + 0.5f, 7, alpha(0.30f * a, c.selection()));
		}
		for (int side = -1; side <= 1; side += 2) {
			float sx = side * r, x0 = sx - side * 34;
			Fx.streak(g, cxg + x0, (float) lay.base(x0) + 0.5f, cxg + sx, (float) lay.base(sx) + 0.5f, 9, alpha(0.9f * a, c.selection()));
			Fx.streak(g, cxg + sx - side * 12, (float) lay.base(sx - side * 12) + 0.5f, cxg + sx, (float) lay.base(sx) + 0.5f, 3f, alpha(a, 0xFFFFFF));
		}
	}

	// ---- durability ring: the diamond's own upper edges become a gauge for the held item's durability ----
	private static final double[] RP = new double[2], RQ = new double[2];
	/** The gauge runs inside the knot's stroke (half-diagonal 15): no new geometry next to the hearts and food rows. */
	private static final double RING = HALF;

	/**
	 * The durability left, inlaid in the knot's upper edges (from its left vertex over the top to its right one),
	 * centred on the top vertex and shrinking toward it, so what is left stays where the eye looks. A white rim of the
	 * knot stays around the inlay. At 15% left the inlay turns amber and a soft light breathes along the edges; at 5%
	 * it turns to the danger colour and pulses faster (steady with Reduced motion; no light with High contrast).
	 * Shares its thresholds with the equipment module (core Durability).
	 */
	private static void durabilityRing(GuiGraphicsExtractor g, float nx, float ny, double left, Themes.Colors c, long now, boolean reduced, boolean square) {
		int level = Durability.level(left);
		double pulse = Durability.pulse(level, now / 1000.0, reduced);
		int rgb = level == Durability.CRIT ? c.danger() : level == Durability.LOW ? c.durabilityLow() : c.structure();
		if (square) {
			g.pose().pushMatrix();
			g.pose().translate(nx, ny);
			g.pose().rotate((float) (Math.PI / 4));
			g.pose().scale(0.9f, 0.9f);
			g.pose().translate(-nx, -ny);
		}
		if (level != Durability.OK && Fx.lights()) {
			ringGlow(g, nx, ny, 0, 1, Ui.alpha((float) (0.22 + 0.38 * pulse), rgb));
			Fx.glowDiamond(g, nx, ny - (float) RING, 14 + 8 * (float) pulse, Ui.alpha((float) (0.4 * pulse), rgb));
		}
		double f0 = 0.5 - left / 2, f1 = 0.5 + left / 2;
		// the depleted part of the edges dims a little, so the gauge reads at a glance even when it is long
		// (a clear dark cut through the knot's stroke: at 60% the old faint dimming did not read in captures)
		if (left < 0.999) { ringPath(g, nx, ny, 0, f0, 1.9f, Ui.alpha(0.88f, c.deep())); ringPath(g, nx, ny, f1, 1, 1.9f, Ui.alpha(0.88f, c.deep())); }
		ringPath(g, nx, ny, f0, f1, 1.5f, Ui.alpha(level == Durability.OK ? 1f : (float) (0.8 + 0.2 * pulse), rgb));
		if (square) g.pose().popMatrix();
	}

	/** The ring from {@code f0} to {@code f1} (0 left vertex, 0.5 top, 1 right vertex) as at most two straight strokes. */
	private static void ringPath(GuiGraphicsExtractor g, float nx, float ny, double f0, double f1, float th, int argb) {
		if (f1 <= f0) return;
		double mid = Math.min(f1, 0.5);
		if (f0 < 0.5) {
			Durability.ringPoint(f0, RING, RP); Durability.ringPoint(mid, RING, RQ);
			Ui.line(g, nx + (float) RP[0], ny + (float) RP[1], nx + (float) RQ[0], ny + (float) RQ[1], th, argb);
		}
		if (f1 > 0.5) {
			Durability.ringPoint(Math.max(f0, 0.5), RING, RP); Durability.ringPoint(f1, RING, RQ);
			Ui.line(g, nx + (float) RP[0], ny + (float) RP[1], nx + (float) RQ[0], ny + (float) RQ[1], th, argb);
		}
	}

	private static void ringGlow(GuiGraphicsExtractor g, float nx, float ny, double f0, double f1, int argb) {
		Durability.ringPoint(f0, RING, RP); Durability.ringPoint(Math.min(f1, 0.5), RING, RQ);
		Fx.glowLine(g, nx + (float) RP[0], ny + (float) RP[1], nx + (float) RQ[0], ny + (float) RQ[1], 7, argb);
		if (f1 > 0.5) {
			Durability.ringPoint(0.5, RING, RP); Durability.ringPoint(f1, RING, RQ);
			Fx.glowLine(g, nx + (float) RP[0], ny + (float) RP[1], nx + (float) RQ[0], ny + (float) RQ[1], 7, argb);
		}
	}

	// ---- held item durability tag: a small chip on the pennant's stem, over the selected slot ----
	/** The tag's height and how far the pennant rises over it while it shows, in gu. */
	private static final float TAG_H = 12, TAG_LIFT = 12, TAG_GAUGE = 16;
	private static float tagAlpha;
	private static long tagSince = Long.MIN_VALUE / 4;
	private static int tagSel = -1;
	private static Object tagItem;
	private static float tagLeft = 1;
	private static int tagLevel = Durability.OK;

	/**
	 * Settings > HUD > Held item durability: whether the tag shows this frame (core Durability.tagShown: for a moment
	 * after a damaged item is picked, for as long as it is at 15% or less), faded in over 160 ms and out over 220 ms.
	 */
	private static void heldTagUpdate(Player p, Settings.Profile prof, int sel, boolean allowed, long now, double dt) {
		ItemStack held = p.getInventory().getItem(sel);
		Object item = held.isEmpty() ? null : held.getItem();
		if (sel != tagSel || item != tagItem) { tagSel = sel; tagItem = item; tagSince = now; }
		boolean show = allowed && !p.isSpectator() && Durability.tagShown(prof.features().heldDurability(), held.isDamageableItem(),
			held.getDamageValue(), held.getMaxDamage(), now - tagSince);
		if (show) { tagLeft = (float) Durability.left(held.getDamageValue(), held.getMaxDamage()); tagLevel = Durability.level(tagLeft); }
		tagAlpha = Ui.approach(tagAlpha, show ? 1 : 0, dt, show ? 160 : 220, false);
	}

	/**
	 * The tag: a glass chip centred over the selected slot where the pennant's stem rises (the pennant sits on it while
	 * both show), with a diamond, a short gauge and the percentage left. Fine: a small solid diamond in the selection
	 * colour. At 15% or less: amber, an outlined diamond, and a soft light breathing under the gauge; at 5%: red, a solid
	 * red diamond, faster. Never colour alone: the diamond's shape and the number say it too. Reduced motion: steady
	 * light. High contrast: opaque chip, no light.
	 */
	private static void heldTag(GuiGraphicsExtractor g, Minecraft mc, SlotSwitchController ctl, HotbarLayout lay, Themes.Colors c,
			Settings.Profile prof, int slot, int cx, double u, long now, boolean travel) {
		boolean hc = Ui.highContrast();
		int level = tagLevel;
		String pct = Ui.percent(Durability.percent(tagLeft));
		float k = 0.84f, tw = Ui.width(pct, Ui.STRONG, k);
		float w = 6 + 5 + 4 + TAG_GAUGE + 4 + tw + 6;
		double offset = travel ? Math.clamp(lay.fromNominal(ctl.nodeX()) - lay.slotX(slot), -12, 12) : 0;
		float slotCx = (float) (cx / u + lay.slotX(slot) + offset * .5);
		float screenW = (float) (g.guiWidth() / u);
		float bottom = (float) (lay.pennantBase(slot, mc.player.getAbsorptionAmount() > 0, false, false) - 2
			- (mc.player.getMaxHealth() > 20 || mc.player.getAbsorptionAmount() > 20 ? 10 : 0));
		float x = (float) HotbarLayout.clampSpan(slotCx, w, screenW, 4);
		bottom = HudExtras.clearGear(x, w, bottom, TAG_H);
		float y = bottom - TAG_H, cy = y + TAG_H / 2;
		int rgb = level == Durability.CRIT ? c.danger() : level == Durability.LOW ? c.durabilityLow() : Ui.mix(c.selection(), 0xFFFFFF, 0.25f);
		int textRgb = level == Durability.CRIT ? c.dangerText() : level == Durability.LOW ? c.durabilityLow() : 0xFFFFFF;
		double pulse = Durability.pulse(level, now / 1000.0, prof.reducedMotion());
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float prev = Fx.fade(tagAlpha);
		int fill = Ui.alpha(hc ? 255 : Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f));
		int ring = level == Durability.OK ? Ui.alpha(hc ? 0x90 : Ui.edge(0x18), 0xFFFFFF) : Ui.alpha(hc ? 1f : (float) (0.55 + 0.35 * pulse), rgb);
		Ui.glassShape(g, x, y, w, TAG_H, fill, ring);
		float mx = x + 6 + 2.5f;
		if (level == Durability.LOW) Ui.diamondRing(g, mx, cy, 5.4f, Ui.solid(rgb));
		else Ui.diamond(g, mx, cy, level == Durability.CRIT ? 5f : 4f, Ui.solid(rgb));
		float gx = x + 6 + 5 + 4, gy = cy - 0.8f;
		if (level != Durability.OK && Fx.lights() && !hc)
			Fx.glowLine(g, gx, cy, gx + Math.max(TAG_GAUGE * tagLeft, 2), cy, 6, Ui.alpha((float) (0.18 + 0.3 * pulse), rgb));
		Ui.rect(g, gx, gy, TAG_GAUGE, 1.6f, Ui.solid(Ui.mix(Ui.mix(c.background(), c.deep(), 0.4f), 0xFFFFFF, hc ? 0.45f : 0.25f)));
		Ui.rect(g, gx, gy, Math.max(0.8f, TAG_GAUGE * tagLeft), 1.6f, Ui.solid(rgb));
		Ui.text(g, pct, gx + TAG_GAUGE + 4, y + 2.9f, k, Ui.solid(textRgb), Ui.STRONG);
		// the stem: the same small diamond as the pennant's, toward the slot
		float sx = Math.max(x + 6, Math.min(x + w - 6, slotCx));
		Ui.diamond(g, sx, bottom, 3, Ui.solid(rgb));
		Fx.restore(prev);
		g.pose().popMatrix();
	}

	// ---- rare item shimmer: a sparkle runs over the diamond, then across the pennant's first line ----
	private static final Burst rare = new Burst(250), rareLine = new Burst(250);
	private static boolean rarePending;
	private static long rareAt = -1;

	/** Enchanted, or carries lore: worth a glint when it is selected. */
	private static boolean rare(ItemStack st) {
		if (st.isEmpty()) return false;
		if (st.isEnchanted()) return true;
		var lore = st.get(net.minecraft.core.component.DataComponents.LORE);
		return lore != null && !lore.lines().isEmpty();
	}

	/**
	 * A light that sweeps once across the inside of the diamond, left to right (each slice exactly as tall as the
	 * diamond is there), with a soft halo and a small star that flares on the top vertex as it passes.
	 */
	private static void rareSweep(GuiGraphicsExtractor g, float nx, float ny, long now) {
		if (!rare.active(now)) return;
		double p = rare.progress(now), t = Ease.inOutSine(p);
		float a = (float) Math.sin(Math.PI * p), inner = (float) HALF - 2.2f;
		float sx = (float) (-inner + 2 * inner * t);
		for (int i = -2; i <= 2; i++) {
			float x = sx + i * 1.6f, hh = inner - Math.abs(x);
			if (hh <= 0.5f) continue;
			float k = 1 - Math.abs(i) / 3f;
			Fx.streak(g, nx + x, ny - hh, nx + x, ny + hh, 2.6f, Ui.alpha(0.42f * a * k, 0xFFFFFF));
		}
		Fx.glowDiamond(g, nx, ny, 46, Ui.alpha(0.2f * a, 0xFFFFFF));
		float star = (float) Math.max(0, 1 - Math.abs(sx) / 6) * a, r = 5.5f * star;
		if (star > 0.02f) {
			float sy = ny - (float) HALF;
			Fx.glow(g, nx, sy, 9 * star, 9 * star, Ui.alpha(0.8f * star, 0xFFFFFF));
			Fx.streak(g, nx - r, sy, nx + r, sy, 1.4f, Ui.alpha(star, 0xFFFFFF));
			Fx.streak(g, nx, sy - r, nx, sy + r, 1.4f, Ui.alpha(star, 0xFFFFFF));
		}
	}

	/**
	 * The knot (audit #12): one stroke that leaves the thread on the left, turns up into the diamond, runs round it and
	 * comes back down into the thread on the right; a dark keyline under a 1.8-gu Selection stroke.
	 */
	private static void knot(GuiGraphicsExtractor g, HotbarLayout lay, float cxg, float nodeX, float ny, Themes.Colors c, float wt, boolean strong, int stroke) {
		double br = Knot.breakDistance(HALF);
		int n = Knot.build(cxg + nodeX, ny, HALF, lay.base(nodeX - br) + 0.5, lay.base(nodeX + br) + 0.5, 1.6, KX, KY);
		float th = (strong ? 2.3f : 1.8f) * wt;
		int key = alpha(Ui.highContrast() ? 1f : Ui.shade(0.55f), c.shadow());
		for (int i = 1; i < n; i++) Ui.line(g, KX[i - 1], KY[i - 1], KX[i], KY[i], th + 1.4f, key);
		for (int i = 1; i < n; i++) Ui.line(g, KX[i - 1], KY[i - 1], KX[i], KY[i], th, stroke);
		// round the joins: a small diamond at every inner point hides the notches between rotated segments
		for (int i = 1; i < n - 1; i++) Ui.diamond(g, KX[i], KY[i], th * 1.15f, stroke);
	}

	/** Item at 16 gu with Nocten's count (Plex, bottom right) and durability bar and cooldown veil. */
	static void item(GuiGraphicsExtractor g, Minecraft mc, ItemStack st, float x, float y, double u, ItemOverlay.Shape shape) {
		if (st.isEmpty() || hideItems) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale((float) u, (float) u);
		g.item(st, 0, 0);
		ItemOverlay.draw(g, mc, st, shape, null);
		g.pose().popMatrix();
		if (st.getCount() > 1) {
			String n = Ui.num(st.getCount());
			text(g, n, x / u + 17.5 - Ui.width(n, Ui.STRONG, 0.86f), y / u + 9.4, 0.86f, Ui.WHITE, u);
		}
	}

	/** HUD text in gu with a soft shadow, in the Nocten data face (IBM Plex Sans Condensed). */
	static void text(GuiGraphicsExtractor g, String s, double xGu, double yGu, float k, int argb, double u) {
		text(g, s, xGu, yGu, k, argb, u, Ui.STRONG);
	}

	static void text(GuiGraphicsExtractor g, String s, double xGu, double yGu, float k, int argb, double u, Style st) {
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.text(g, s, (float) xGu, (float) yGu, k, argb, st, true);
		g.pose().popMatrix();
	}

	/** Pushes inventory changes into the controller as events, not every frame. */
	private static SlotSwitchController synced;
	/** Tooltip models per hotbar slot, rebuilt only when the stack, the language or the advanced-tooltips option changes. */
	private static final ItemStack[] lmStack = new ItemStack[9];
	private static final LoreModel[] lm = new LoreModel[9];
	private static final long[] lmHash = new long[9];
	private static String lmLang;
	private static boolean lmAdvanced;
	private static java.lang.ref.WeakReference<Object> lmLevel = new java.lang.ref.WeakReference<>(null);

	private static void sync(Minecraft mc, Player p, SlotSwitchController ctl, int sel, long now) {
		if (ctl != synced) { // a new controller (settings or profile changed) starts empty: refill it
			java.util.Arrays.fill(shown, null);
			lastSelected = sel;
			synced = ctl;
			trail.jump(ctl.nodeX());
			trailSlot = sel;
		}
		// the tooltip models depend on the language, the advanced-tooltips option and the level (compared in place, no key object)
		String lang = mc.getLanguageManager().getSelected();
		boolean adv = mc.options.advancedItemTooltips;
		boolean rebuild = !java.util.Objects.equals(lang, lmLang) || adv != lmAdvanced || mc.level != lmLevel.get();
		lmLang = lang;
		lmAdvanced = adv;
		if (mc.level != lmLevel.get()) lmLevel = new java.lang.ref.WeakReference<>(mc.level);
		for (int i = 0; i < 9; i++) {
			ItemStack st = p.getInventory().getItem(i);
			if (rebuild || lmStack[i] == null || !ItemStack.matches(lmStack[i], st)) { // only when the stack (item, components, count) changed
				lmStack[i] = st.copy();
				lm[i] = st.isEmpty() ? null : model(mc, p, st);
				lmHash[i] = lm[i] == null ? 0 : lm[i].contentHash();
			}
			LoreModel m = lm[i];
			long hash = lmHash[i];
			if (shown[i] == null) {
				ctl.setItem(i + 1, m, now - 100000); // initial fill, no preview
				shown[i] = st.copy();
				hashes[i] = hash;
			} else if (hashes[i] != hash || shown[i].getCount() != st.getCount()) {
				// a pickup: the slot breathes once (an item arrived, or the stack grew)
				if (!st.isEmpty() && (shown[i].isEmpty() || (ItemStack.isSameItem(shown[i], st) && st.getCount() > shown[i].getCount())))
					breaths[i].fire(now);
				if (hashes[i] != hash) {
					boolean sameItem = m != null && !shown[i].isEmpty() && ItemStack.isSameItem(shown[i], st);
					if (sameItem) ctl.updateItem(i + 1, m, now); else ctl.setItem(i + 1, m, now);
				}
				shown[i] = st.copy();
				hashes[i] = hash;
			}
		}
		if (sel != lastSelected) {
			if (lastSelected >= 0) {
				ctl.select(sel + 1, now);
				boolean glint = Fx.travel() && Fx.lights() && rare(p.getInventory().getItem(sel));
				rare.cancel(); rareLine.cancel();
				rarePending = glint;
				rareAt = -1;
				if (glint) rare.fire(now);
			}
			lastSelected = sel;
		}
		if (lastLevel >= 0 && p.experienceLevel > lastLevel) levelUp.fire(now);
		lastLevel = p.experienceLevel;
	}

	/**
	 * The lore model of a stack, or null when it has no tooltip to show: a server's menu item or filler pane with
	 * {@code tooltip_display={hide_tooltip:true}} returns no lines at all outside creative (vanilla shows nothing for it,
	 * so Nocten shows no pennant either), and a modded item whose tooltip code throws gets no pennant instead of
	 * taking the HUD down.
	 */
	static LoreModel model(Minecraft mc, Player p, ItemStack st) {
		List<Component> tip;
		try { tip = st.getTooltipLines(Item.TooltipContext.of(mc.level), p, TooltipFlag.NORMAL); }
		catch (RuntimeException e) { return null; }
		if (tip == null || tip.isEmpty()) return null;
		List<List<LoreModel.Segment>> lines = new ArrayList<>();
		for (int i = 1; i < tip.size(); i++) lines.add(segments(tip.get(i)));
		List<String> enchants = new ArrayList<>();
		for (var type : List.of(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
				net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS)) {
			var values = st.get(type);
			if (values != null) for (var key : values.keySet())
				enchants.add(net.minecraft.world.item.enchantment.Enchantment.getFullname(key, values.getLevel(key)).getString());
		}
		return LoreModel.parse(merge(segments(tip.get(0))), lines, enchants);
	}

	private static LoreModel.Segment merge(List<LoreModel.Segment> segs) {
		if (segs.isEmpty()) return new LoreModel.Segment("", 0xFFFFFF, false, false);
		StringBuilder sb = new StringBuilder();
		for (var s : segs) sb.append(s.text());
		var f = segs.get(0);
		return new LoreModel.Segment(sb.toString(), f.color(), f.bold(), f.italic());
	}

	static List<LoreModel.Segment> segments(Component comp) {
		List<LoreModel.Segment> out = new ArrayList<>();
		net.minecraft.network.chat.FormattedText.StyledContentConsumer<net.minecraft.util.Unit> sink = (style, text) -> {
			if (!text.isEmpty()) {
				var col = style.getColor();
				out.add(new LoreModel.Segment(text, col == null ? 0xFFFFFF : col.getValue() & 0xFFFFFF, style.isBold(), style.isItalic()));
			}
			return java.util.Optional.empty();
		};
		HudBridge.visitStyled(comp, sink);
		return out;
	}

	// ---- pennant motion: unfurls from the node (135 ms), lines fade in 30 ms apart, retracts (150 ms) when lore ends ----
	static float pennantShown;
	private static int penSlot;
	private static float pennantW = -1;
	private static long linesSince = -1;
	private static LoreModel penItem;
	private static LoreModel.Segment lName;
	private static List<LoreModel.Row> lRows = List.of();
	private static boolean lExpanded, lOriginal;
	private static int lHidden;
	private static float lSlotCx, lBottom;
	/** Animation inputs read by {@link #drawPennant}; the defaults draw a still pennant (Theme previews). */
	private static float animOpen = 1, animW = -1, lastNaturalW;
	private static long animLines = Long.MAX_VALUE / 4;
	private static boolean animTravel;
	/** The rare item glint across the pennant's first line, 0..1, or -1 for none. */
	private static float animSweep = -1;

	/** A soft diagonal light crossing the first line of the pennant (x..x+w, y..y+h), clipped to it. */
	private static void sweep(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		if (animSweep < 0) return;
		float t = (float) Ease.inOutSine(animSweep), a = (float) Math.sin(Math.PI * animSweep);
		float sx = x - 10 + (w + 20) * t;
		Fx.clip(g, x + 1, y + 1, x + w - 1, y + h - 1);
		Fx.streak(g, sx - 5, y + h + 3, sx + 5, y - 3, 18, Ui.alpha(0.32f * a, 0xFFFFFF));
		Fx.streak(g, sx - 3, y + h + 3, sx + 3, y - 3, 4.5f, Ui.alpha(0.85f * a, 0xFFFFFF));
		Fx.unclip(g);
	}

	private static void pennant(GuiGraphicsExtractor g, Minecraft mc, SlotSwitchController ctl, HotbarLayout lay, Themes.Colors c,
			Settings.Profile prof, int slot, int cx, double u, boolean combat, long now, double dt, boolean travel) {
		LoreModel item = ctl.visibleItem(now);
		boolean alt = NoctenClient.expandLore != null && NoctenClient.expandLore.isDown();
		LoreModel.View v = item == null ? null : item.view(slot, prof.loreMode(), combat, alt, ctl.nameOnly(), 0);
		float screenW = (float) (g.guiWidth() / u);
		if (v != null && v.visible()) {
			boolean fresh = pennantShown <= 0.01f;
			// Replace the label at its natural width immediately. Keep an open pennant open through a scroll.
			if (slot != penSlot) {
				penSlot = slot;
				pennantW = -1;
				linesSince = -1;
			}
			if (item != penItem) { penItem = item; linesSince = -1; }
			double base = lay.pennantBase(slot, mc.player.getAbsorptionAmount() > 0, alt, false);
			LoreModel.Line changed = ctl.changedLine(now);
			boolean lines = ctl.linesReady(now);
			List<LoreModel.Row> rows = changed != null ? List.of(new LoreModel.Row(changed, false)) : (lines ? v.rows() : List.of());
			if (rows.isEmpty()) linesSince = -1; else if (linesSince < 0) linesSince = now;
			lName = v.name(); lRows = rows; lExpanded = alt || prof.loreMode() != LoreModel.Mode.COMPACT;
			// while the lines are still on their way (the 110 ms dwell) the count waits with them
			lHidden = rows.isEmpty() && !ctl.nameOnly() ? 0 : lExpanded ? v.hiddenLines() : item.moreEnchantments(rows);
			lOriginal = v.originalFont();
			double offset = travel ? Math.clamp(lay.fromNominal(ctl.nodeX()) - lay.slotX(slot), -12, 12) : 0;
			lSlotCx = (float) (cx / u + lay.slotX(slot) + offset * .5);
			lBottom = (float) (base - 5 - (mc.player.getMaxHealth() > 20 || mc.player.getAbsorptionAmount() > 20 ? 10 : 0)
				- TAG_LIFT * Ease.inOutSine(tagAlpha)); // the held item's tag sits under it, on the stem
			pennantShown = (float) Math.min(1, pennantShown + dt * 1000 / (travel ? 135 : 90));
			if (fresh) pennantW = -1;
		} else {
			penItem = null;
			if (pennantShown <= 0 || lName == null) { pennantShown = 0; lName = null; return; }
			pennantShown = (float) Math.max(0, pennantShown - dt * 1000 / (slot == penSlot ? 150 : 65));
			if (pennantShown <= 0) { lName = null; return; }
		}
		boolean opening = penItem != null;
		// the pennant's glint waits until it has unfurled and its first line has arrived (its width settles)
		if (opening && rarePending && pennantShown >= 1) {
			if (rareAt < 0) rareAt = now + 160;
			else if (now >= rareAt) { rarePending = false; rareAt = -1; rareLine.fire(now); }
		}
		animSweep = travel && Fx.lights() && rareLine.active(now) ? (float) rareLine.progress(now) : -1;
		animOpen = (float) (opening ? Ease.outCubic(pennantShown) : 1 - Ease.inCubic(1 - pennantShown));
		animTravel = travel;
		animLines = opening ? (linesSince < 0 ? -1 : now - linesSince) : Long.MAX_VALUE / 4;
		// The compact bar's width follows its content (the first line arriving widens it), ω 26 as in MOTION.md.
		boolean snap = pennantW < 0 || !travel;
		animW = snap ? -1 : (pennantW = (float) Ease.approach(pennantW, lastNaturalW, 26, dt, 0.05));
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		try {
			drawPennant(g, lName, lRows, lExpanded, lHidden, lOriginal, lSlotCx, lBottom, screenW, c, true);
		} finally {
			g.pose().popMatrix();
			if (snap) pennantW = lastNaturalW; // first frame: the natural width becomes the start
			animOpen = 1; animW = -1; animLines = Long.MAX_VALUE / 4; animTravel = false; animSweep = -1;
		}
	}

	/** Opacity of lore row {@code i} while the lines arrive (30 ms apart, 140 ms each). */
	private static float rowIn(int i) {
		if (animLines < 0) return 0;
		return (float) Ease.outCubic(Ease.stagger(animLines, i, 0, 30, 140));
	}

	/**
	 * Begins the unfurl transform around the pennant box: a reveal from the slot's centre outward, rising from the stem
	 * (no scale with Reduced motion, a fade only). Returns the opacity to restore.
	 */
	private static float unfurl(GuiGraphicsExtractor g, float slotCx, float x, float y, float w, float bottom) {
		float o = animOpen;
		float prev = Fx.fade(Ui.highContrast() ? 1 : Math.min(1, o * 1.5f));
		if (animTravel && o < 1) {
			float half = (Math.max(slotCx - x, x + w - slotCx) + 2) * (0.32f + 0.68f * o);
			Fx.clip(g, Math.max(x - 2, slotCx - half), y - 3, Math.min(x + w + 2, slotCx + half), bottom + 2);
			g.pose().pushMatrix();
			g.pose().translate(slotCx, bottom);
			g.pose().scale(1, 0.85f + 0.15f * o);
			g.pose().translate(-slotCx, -bottom);
		}
		return prev;
	}

	private static void furled(GuiGraphicsExtractor g, float prev) {
		if (animTravel && animOpen < 1) { g.pose().popMatrix(); Fx.unclip(g); }
		Fx.restore(prev);
	}

	/** The Theme screen's sample: the held item's full lore (or a sample) in the browsed theme, above the hotbar. */
	static void previewPennant(GuiGraphicsExtractor g, float cxGu, float screenW) {
		boolean lit = Ui.light(false); // the sample is the HUD's pennant, over the world
		try { previewPennant0(g, cxGu, screenW); } finally { Ui.light(lit); }
	}

	private static void previewPennant0(GuiGraphicsExtractor g, float cxGu, float screenW) {
		Minecraft mc = Minecraft.getInstance();
		LoreModel m = null;
		if (mc.player != null && !mc.player.getMainHandItem().isEmpty()) m = model(mc, mc.player, mc.player.getMainHandItem());
		if (m == null) m = LoreModel.parse(new LoreModel.Segment("Diamond Sword", 0x55FFFF, false, false), List.of(
			List.of(new LoreModel.Segment("Sharpness V", 0xAAAAAA, false, false)),
			List.of(new LoreModel.Segment("Looting III", 0xAAAAAA, false, false)),
			List.of(new LoreModel.Segment("Unbreaking III", 0xAAAAAA, false, false))));
		LoreModel.View v = m.view(5, LoreModel.Mode.EXPANDED, false, true, false, 0);
		if (!v.visible()) return;
		drawPennant(g, v.name(), v.rows(), true, v.hiddenLines(), false, cxGu, 296, screenW, NoctenState.colors(), false);
	}

	/**
	 * Pennant as drawn in ui/01, ui/04 and ui/09: a rounded glass bar centred over the slot, the name in its server colour
	 * with a diamond, and a short stem in the name colour on the bottom edge. Compact: name, divider, first line, "+n".
	 * Expanded: a block with every line. Fight: the name only. Coordinates in gu. Never wider than the screen less 4 gu
	 * on each side: the name and lines that would not fit end with "…" (core TextFit).
	 */
	static void drawPennant(GuiGraphicsExtractor g, LoreModel.Segment name, List<LoreModel.Row> rows, boolean expanded, int hidden,
			boolean original, float slotCx, float bottom, float screenW, Themes.Colors c, boolean live) {
		boolean lit = Ui.light(false); // a pennant belongs to the HUD, never to a menu's light surface
		try { drawPennant0(g, name, rows, expanded, hidden, original, slotCx, bottom, screenW, c, live); } finally { Ui.light(lit); }
	}

	private static void drawPennant0(GuiGraphicsExtractor g, LoreModel.Segment name, List<LoreModel.Row> rows, boolean expanded, int hidden,
			boolean original, float slotCx, float bottom, float screenW, Themes.Colors c, boolean live) {
		Style face = original ? Style.EMPTY : Ui.STRONG;
		Style nameFace = original ? Style.EMPTY : Ui.ITEM;
		String title = original || Ui.ITEM == Ui.NAMES ? name.text() : name.text().toUpperCase(java.util.Locale.ROOT);
		int nameRgb = Ui.solid(lift(name.color(), c));
		float nk = original ? 1f : 1.05f, lk = original ? 1f : 0.92f;
		float maxW = Math.max(40, screenW - 8);
		String more = hidden > 0 ? "+" + hidden + " more" : null;
		float moreW = more == null ? 0 : Ui.width(more, face, lk);
		int glass = Ui.alpha(Ui.highContrast() ? 255 : Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f));
		int ring = Ui.alpha(Ui.edge(0x18), 0xFFFFFF);
		if (!expanded || rows.isEmpty()) {
			LoreModel.Line first = rows.isEmpty() ? null : rows.get(0).line();
			float budget = maxW - 22 - (more != null ? 8 + moreW : 0); // room for the name, the divider and the line
			float nameW = Ui.width(title, nameFace, nk);
			if (first != null) {
				float lineW = lineWidth(first, face, lk);
				if (nameW + 13 + lineW > budget) {
					// the name keeps at least half the room; the line gets the rest
					float nameMax = Math.max(budget / 2, budget - 13 - lineW);
					if (nameW > nameMax) { title = clip(title, nameFace, nk, nameMax); nameW = Ui.width(title, nameFace, nk); }
					first = clip(first, face, lk, budget - nameW - 13);
				}
			} else if (nameW > budget) { title = clip(title, nameFace, nk, budget); nameW = Ui.width(title, nameFace, nk); }
			float w = 8 + 6 + nameW + 8;
			if (first != null) w += 13 + lineWidth(first, face, lk);
			if (more != null) w += 8 + moreW;
			lastNaturalW = w;
			float bw = animW > 0 ? Math.min(animW, maxW) : w;
			boolean grow = bw < w - 0.05f;
			float h = 15, x = (float) HotbarLayout.clampSpan(slotCx, bw, screenW, 4);
			if (live) bottom = HudExtras.clearGear(x, bw, bottom, h);
			float y = bottom - h;
			float prev = unfurl(g, slotCx, x, y, bw, bottom);
			Ui.glassShape(g, x, y, bw, h, glass, ring);
			if (grow) Fx.clip(g, x, y, x + bw - 3, bottom);
			Ui.diamond(g, x + 9, y + h / 2, 4.2f, nameRgb);
			float tx = x + 15;
			tx += Ui.text(g, title, tx, y + 3.4f, nk, nameRgb, nameFace);
			float row = first == null ? 1 : rowIn(0);
			float rp = Fx.fade(row);
			if (first != null) {
				Ui.rect(g, tx + 6, y + 3.5f, 0.7f, 8, Ui.alpha(0x50, 0xFFFFFF));
				tx += 13;
				tx += drawLine(g, first, tx, y + 4.2f, lk, face, c);
			}
			if (more != null) Ui.text(g, more, tx + 8, y + 4.2f, lk, Ui.dim(), face);
			Fx.restore(rp);
			sweep(g, x, y, bw, h);
			if (grow) Fx.unclip(g);
			stem(g, slotCx, x, bw, bottom, nameRgb);
			furled(g, prev);
			return;
		}
		float lead = 9.6f, content = maxW - 16;
		float titleMax = content - 15 - (more != null ? 10 + moreW : 0);
		if (Ui.width(title, nameFace, nk * 1.08f) > titleMax) title = clip(title, nameFace, nk * 1.08f, titleMax);
		float w = Ui.width(title, nameFace, nk) + 15 + (more != null ? 10 + moreW : 0);
		float bodyH = 0;
		List<LoreModel.Line> lines = new ArrayList<>(rows.size());
		for (var r : rows) {
			LoreModel.Line l = r.line().blank() ? r.line() : clip(r.line(), face, lk, content);
			lines.add(l);
			if (l != null) w = Math.max(w, lineWidth(l, face, lk));
			bodyH += r.line().blank() ? lead / 2 : lead;
		}
		w = Math.min(w + 16, maxW);
		lastNaturalW = w;
		float h = 8 + 11 + 2 + bodyH + 5, x = (float) HotbarLayout.clampSpan(slotCx, w, screenW, 4);
		if (live) bottom = HudExtras.clearGear(x, w, bottom, h);
		float y = bottom - h;
		float prev = unfurl(g, slotCx, x, y, w, bottom);
		Ui.glassShape(g, x, y, w, h, glass, ring);
		Ui.diamond(g, x + 10, y + 12, 4.4f, nameRgb);
		Ui.text(g, title, x + 16, y + 7, nk * 1.08f, nameRgb, nameFace);
		if (more != null) Ui.textRight(g, more, x + w - 8, y + 8, lk, Ui.dim(), face);
		sweep(g, x, y, w, 20);
		float ty = y + 21;
		for (int i = 0; i < rows.size(); i++) {
			LoreModel.Line l = lines.get(i);
			boolean blank = rows.get(i).line().blank();
			float o = rowIn(i);
			if (!blank && l != null && o > 0) {
				float rp = Fx.fade(o);
				drawLine(g, l, x + 8, ty + (animTravel ? (1 - o) * 2.5f : 0), lk, face, c);
				Fx.restore(rp);
			}
			ty += blank ? lead / 2 : lead;
		}
		stem(g, slotCx, x, w, bottom, nameRgb);
		furled(g, prev);
	}

	/** The short stem under the slot, kept on the pennant's bottom edge. */
	private static void stem(GuiGraphicsExtractor g, float slotCx, float x, float w, float bottom, int rgb) {
		float sx = w > 16 ? Math.max(x + 8, Math.min(x + w - 8, slotCx)) : x + w / 2;
		Ui.diamond(g, sx, bottom, 3, rgb);
	}

	/** The style a lore segment is drawn in (see {@link #drawLine}). */
	private static Style segStyle(Style face, LoreModel.Segment s) {
		// cached per face: a fresh Style per segment per frame defeated Ui's run cache (it is keyed by Style identity)
		Style[] forFace = SEG_STYLES.get(face);
		if (forFace == null) {
			if (SEG_STYLES.size() > 16) SEG_STYLES.clear();
			SEG_STYLES.put(face, forFace = new Style[4]);
		}
		int i = (s.bold() ? 2 : 0) | (s.italic() ? 1 : 0);
		Style st = forFace[i];
		return st != null ? st : (forFace[i] = face.withBold(s.bold() && face == Style.EMPTY).withItalic(s.italic()));
	}

	private static final java.util.IdentityHashMap<Style, Style[]> SEG_STYLES = new java.util.IdentityHashMap<>();

	private static String clip(String s, Style st, float k, float maxW) {
		return dev.caspel.nocten.core.TextFit.clip(s, maxW, t -> Ui.width(t, st, k));
	}

	private static LoreModel.Line clip(LoreModel.Line line, Style face, float k, float maxW) {
		return dev.caspel.nocten.core.TextFit.clip(line, maxW, (seg, t) -> Ui.width(t, segStyle(face, seg), k));
	}

	private static float lineWidth(LoreModel.Line line, Style face, float k) {
		float w = 0;
		for (var s : line.segments()) w += Ui.width(s.text(), segStyle(face, s), k);
		return w;
	}

	/** One lore line, segment by segment in the server's colours (lifted for contrast). Returns its width. */
	private static float drawLine(GuiGraphicsExtractor g, LoreModel.Line line, float x, float y, float k, Style face, Themes.Colors c) {
		float x0 = x;
		for (var s : line.segments()) {
			x += Ui.text(g, s.text(), x, y, k, Ui.solid(lift(s.color(), c)), segStyle(face, s));
		}
		return x - x0;
	}

	/** Lifts unreadable server colours toward white (core, contrast 5.2:1 on the pennant tint). */
	private static int lift(int rgb, Themes.Colors c) { return LoreModel.lift(rgb, c.deep()); }

	private static int alpha(float a, int rgb) { return (Math.max(0, Math.min(255, (int) (a * 255))) << 24) | (rgb & 0xFFFFFF); }
}
