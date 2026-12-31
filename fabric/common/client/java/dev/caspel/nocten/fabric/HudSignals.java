package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Burst;
import dev.caspel.nocten.core.Ease;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.WorldMarker;
import dev.caspel.nocten.core.WorldTint;
import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The HUD's small quality-of-life signals that come from the world rather than from the inventory: the world-aware
 * accent ("Follow the world"), recording mode (the whole Nocten HUD fades away), the death marker, and the position
 * of the last thing that hurt the player. Session state only; nothing here is saved. Nothing allocates per frame.
 */
public final class HudSignals {
	private HudSignals() {}

	// ---- vanilla chat ----
	private static int chatLift;
	private static long chatLiftAt = Long.MIN_VALUE / 2;

	/**
	 * GUI pixels the vanilla chat moves up (ChatLiftMixin) so it clears the Nocten hearts row: set by the HUD each frame
	 * it draws, and 0 once the HUD has not drawn for 250 ms (hidden, recording mode, Nocten off).
	 */
	public static int chatLift() {
		return System.currentTimeMillis() - chatLiftAt < 250 ? chatLift : 0;
	}

	static void chatLift(int px) {
		chatLift = Math.max(0, px);
		chatLiftAt = System.currentTimeMillis();
	}

	// ---- boss bars ----
	/**
	 * Boss bars the game shows now (Ender Dragon, Wither, raids), kept by BossOverlayMixin on each boss event packet and
	 * on reset. The compass moves below them instead of hiding (see {@link #bossBottom}).
	 */
	public static int bossBars;

	/**
	 * The lowest GUI pixel the vanilla boss bars use (0 with none): they start at y 12 and step 19 (name above, 5-px bar),
	 * and vanilla stops adding bars past a third of the screen.
	 */
	static int bossBottom(int guiHeight) {
		int n = bossBars;
		if (n <= 0) return 0;
		int y = 12, last = 12;
		for (int i = 0; i < n && y < guiHeight / 3; i++) { last = y; y += 19; }
		return last + 5 + 3;
	}

	// ---- world-aware accent ----
	private static final WorldTint tint = new WorldTint();
	private static Themes.Colors tintBase, tinted;
	private static int tintKey = -1;

	/** Updates the world tint for this frame (once, from the HUD). Off with the switch, High contrast or no world. */
	static void updateTint(Minecraft mc, Settings.Features f) {
		if (!f.followWorld() || Ui.highContrast() || mc.level == null) { tint.off(); return; }
		Level lv = mc.level;
		WorldTint.Dimension d = lv.dimension() == Level.NETHER ? WorldTint.Dimension.NETHER
			: lv.dimension() == Level.END ? WorldTint.Dimension.END
			: lv.dimension() == Level.OVERWORLD ? WorldTint.Dimension.OVERWORLD : WorldTint.Dimension.OTHER;
		tint.update(lv.getOverworldClockTime(), lv.getRainLevel(1f), lv.getThunderLevel(1f), d);
	}

	static WorldTint tint() { return tint; }

	/** Test hook: the current world tint as "rgb@amount". */
	public static String tintInfo() { return String.format(java.util.Locale.ROOT, "%06X@%.3f shimmer %.2f", tint.rgb(), tint.amount(), tint.shimmer()); }

	/**
	 * The HUD's colours: {@code base} with the accent roles (structure, selection, highlight, secondary) leaned toward
	 * the world. Recomputed only when the theme or the (quantised) tint changes, so a frame normally allocates nothing.
	 */
	static Themes.Colors hud(Themes.Colors base) {
		if (tint.amount() <= 0) { tinted = null; return base; }
		int key = (tint.rgb() * 31) ^ (int) Math.round(tint.amount() * 2000);
		if (base == tintBase && key == tintKey && tinted != null) return tinted;
		tintBase = base;
		tintKey = key;
		tinted = new Themes.Colors(tint.apply(base.structure(), base.deep()), base.accent(), tint.apply(base.secondary(), base.background()),
			base.deep(), base.background(), tint.apply(base.highlight(), base.deep()), tint.apply(base.selection(), base.deep()),
			base.shadow(), base.danger(), base.dangerText());
		return tinted;
	}

	/** One accent colour leaned toward the world (the menus' aurora), against {@code ground}. */
	static int accent(int rgb, int ground) { return tint.apply(rgb, ground); }

	// ---- recording mode ----
	private static boolean recording, toldRecording;
	private static float shown = 1;
	private static long toastAt = Long.MIN_VALUE / 2;
	static final int RECORD_FADE_MS = 200, TOAST_MS = 2600;

	/** "Hide HUD (recording)": fades the whole Nocten HUD out, or back in. For this session only. */
	static void toggleRecording() {
		recording = !recording;
		if (recording && !toldRecording) { toldRecording = true; toastAt = Fx.millis(); }
		if (!recording) toastAt = Long.MIN_VALUE / 2; // the toast only explains hiding; showing again needs no words
		Fx.sound(recording ? Fx.Sound.OFF : Fx.Sound.ON);
	}

	public static boolean recording() { return recording; }

	/** Test hook: the key's action (with the first-use toast). */
	public static void toggleRecordingForTest() { toggleRecording(); }

	/** Test hook: recording mode on or off, without the toast. */
	public static void recording(boolean on) { recording = on; toldRecording = true; }

	/** The HUD's opacity for recording mode this frame, 0..1 (a 200 ms fade each way). */
	static float recordingOpacity(double dt) {
		float target = recording ? 0 : 1;
		shown = (float) (target < shown ? Math.max(target, shown - dt * 1000 / RECORD_FADE_MS) : Math.min(target, shown + dt * 1000 / RECORD_FADE_MS));
		return (float) Ease.inOutSine(shown);
	}

	/** Milliseconds since the first-use toast started, or -1 when there is none. */
	static long toastAge(long now) {
		long age = now - toastAt;
		return age >= 0 && age < TOAST_MS ? age : -1;
	}

	// ---- death marker ----
	static final WorldMarker death = new WorldMarker();

	/** Client tick: records a death and starts the marker on respawn; a closed world forgets it. */
	static void tick(Minecraft mc) {
		Waypoints.tick(mc);
		Player p = mc.player;
		if (mc.level == null || p == null) { death.clear(); tint.off(); return; }
		if (p.isDeadOrDying()) {
			if (!death.waiting()) {
				death.died(p.getX(), p.getY(), p.getZ(), dimension(mc.level));
				Waypoints.died(p, mc.level); // the world's Death waypoint moves here (stored)
			}
		} else if (death.waiting()) death.respawned(Fx.millis());
	}

	public static WorldMarker deathMarker() { return death; }

	private static Object dimKey;
	private static String dimName = "";

	/** The level's dimension id, cached per dimension so the HUD can compare it every frame without allocating. */
	static String dimension(Level lv) {
		if (lv.dimension() != dimKey) { dimKey = lv.dimension(); dimName = lv.dimension().identifier().toString(); }
		return dimName;
	}

	// ---- the last thing that hurt the player ----
	private static double srcX, srcZ;
	private static boolean hasSource;
	static final Burst hit = new Burst(dev.caspel.nocten.core.HitFeedback.ARC_MS);

	/** From the damage event (LivingEntityMixin): the source's position, when the damage has one. */
	public static void damaged(Entity target, DamageSource source) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || target != mc.player || source == null) return;
		Vec3 at = source.getSourcePosition();
		if (at == null && source.getEntity() != null) at = source.getEntity().position();
		hasSource = at != null;
		if (!hasSource) return;
		srcX = at.x;
		srcZ = at.z;
		hit.fire(Fx.millis());
	}

	static boolean hasSource() { return hasSource; }
	static double sourceX() { return srcX; }
	static double sourceZ() { return srcZ; }
}
