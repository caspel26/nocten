package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.caspel.nocten.core.Settings.WorldEntry;
import dev.caspel.nocten.core.Themes;
import java.lang.ref.WeakReference;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The title shown on joining a world, changing dimension or entering a biome. One arrival per client level or biome
 * change; the surroundings are sampled once, independently of the minimap.
 *
 * <p><b>Full</b> is a title card with the mood of an old late-night creature feature. There is no plate or band: the
 * pixel art of the place is drawn straight over the world with real alpha, and it builds itself around the name. The
 * ground grows out from the middle column by column; the far land and then the near things (trees, cacti, spires,
 * peaks, crags) rise row by row, the middle first and the tall framing pieces on both sides last; the sun or moon rises
 * into place, stars blink in one by one, clouds, ghasts and the dragon drift in, the lava glows up, embers, snow,
 * fireflies and drips start. Then a short hold (slow parallax, twinkle, the name's flicker) and, in the last second,
 * the art sinks away in reverse. The caption sits between two thin neon rules; the name is in widely tracked serif
 * capitals that ignite like a tube, glow slowly, bleed a little red and blue at their edges and push in very slowly;
 * a faint shadow hugs the letters (and a faint haze right behind them) for legibility. The canvas is wider than the
 * name (up to about 60% of the screen) and fades out softly where it is cut. The art comes from one sheet
 * (tools/gen_world_entry_sprites.py) drawn with nearest sampling at a whole number of screen pixels per art pixel,
 * snapped to the pixel grid; neighbouring columns in the same state are drawn as one quad, so a card is a few dozen
 * quads.
 *
 * <p><b>Simple</b> is the name and caption over the thread. <b>Reduced motion</b>: the art fully built and still, no
 * flicker, zoom or drift, one plain fade. <b>High contrast</b>: plain text on an opaque plate, no art, no glow.
 */
final class WorldEntryTitle {
	/** Where the arrival happens: picks the scene and the accent of the rules and the glow. */
	enum Kind {
		FOREST(0xBCE99F), PLAINS(0xFFE3A0), DESERT(0xFFC98A), SNOW(0xD6F2FF), OCEAN(0x87E5FF), NETHER(0xFF6A3D),
		END(0xCDADFF), CAVE(0x96D8E9), MUSHROOM(0xF2A6CF);

		final int tint;
		Kind(int tint) { this.tint = tint; }
	}

	private WeakReference<Level> previous = new WeakReference<>(null);
	private String key, name, caption, title;
	private float[] advance = new float[0];
	private Object lastBiome;
	private Kind kind;
	private boolean night, rain, thunder;
	private long start;
	/**
	 * The bottom of the compass block (strip, coordinates and the focused marker's label) in gu from the top of the
	 * screen, set by the HUD each frame before the card draws; negative infinity when the compass is hidden. The cave's
	 * ceiling hangs below it.
	 */
	static float compassFloor = Float.NEGATIVE_INFINITY;

	private static final int SIMPLE_MS = 4200, FULL_MS = 5200;

	static Kind classify(ClientLevel level, BlockPos pos, Holder<Biome> biome, String path) {
		if (level.dimension() == Level.NETHER) return Kind.NETHER;
		if (level.dimension() == Level.END) return Kind.END;
		int x = pos.getX(), z = pos.getZ();
		int roof = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
		if (path.contains("caves") || path.equals("deep_dark")
				|| (roof > pos.getY() + 8 && !biome.is(BiomeTags.IS_OCEAN)))
			return Kind.CAVE;
		if (path.contains("mushroom")) return Kind.MUSHROOM;
		if (biome.value().getBaseTemperature() < 0.15f) return Kind.SNOW;
		if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || path.contains("beach")) return Kind.OCEAN;
		if (path.contains("desert") || biome.is(BiomeTags.IS_BADLANDS)) return Kind.DESERT;
		if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE)) return Kind.FOREST;
		return Kind.PLAINS;
	}

	Ui.Rect draw(GuiGraphicsExtractor g, Minecraft mc, Player player, Themes.Colors colors, int cx, double u, long now, WorldEntry mode) {
		var level = mc.level;
		var pos = player.blockPosition();
		if (level == null || !level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return null;
		var biome = level.getBiome(pos);
		// the registered name is built as a new String on every call: compare the holder first (the same biome is the
		// same holder), and only look at the name when it changed
		boolean sameLevel = previous.get() == level;
		String current = sameLevel && biome == lastBiome ? key : biome.getRegisteredName();
		lastBiome = biome;
		if (!sameLevel || !current.equals(key)) {
			previous = new WeakReference<>(level);
			key = current;
			Identifier id = Identifier.parse(key);
			name = Component.translatableWithFallback("biome." + id.getNamespace() + "." + id.getPath(),
				SettingsScreen.cap(id.getPath().replace('_', ' '))).getString();
			String world = Waypoints.dimensionName(Waypoints.dimension(level)).toUpperCase(Locale.ROOT);
			title = name.toUpperCase(Locale.ROOT);
			// no caption that only repeats the name ("END" over "THE END"): the rules then meet in the middle
			caption = title.contains(world) ? "" : world.codePoints().mapToObj(Character::toString).collect(java.util.stream.Collectors.joining(" "));
			advance = new float[0];
			kind = classify(level, pos, biome, id.getPath());
			long time = Math.floorMod(level.getOverworldClockTime(), 24000L);
			night = level.dimension() == Level.OVERWORLD && time >= 13000 && time < 23000;
			start = now;
		}
		// the weather is read every frame: a shower that starts or stops during the card hides or brings back the sun
		rain = level.dimension() == Level.OVERWORLD && level.isRaining();
		thunder = rain && level.isThundering();
		long age = now - start;
		boolean contrast = Ui.highContrast();
		if (mode == WorldEntry.FULL && !contrast) {
			if (age < 0 || age >= FULL_MS) return null;
			return card(g, mc, colors, cx, u, age);
		}
		if (age < 0 || age >= SIMPLE_MS) return null;
		boolean motion = !contrast && Fx.travel();
		float enter = motion ? Ui.ease(age / 520f) : 1;
		float alpha = motion ? enter * Ui.ease((SIMPLE_MS - age) / 760f) : 1;
		float mid = (float) (cx / u), y = 44 + 4 * (1 - enter);
		float scale = Math.min(2.15f, 136 / Math.max(1, Ui.width(name, Ui.NAMES)));
		float half = Ui.width(name, Ui.NAMES, scale) / 2;
		float small = Math.min(0.82f, 136 / Math.max(1, Ui.width(caption, Ui.STRONG)));
		float label = Ui.width(caption, Ui.STRONG, small) / 2;
		float span = Math.max(30, Math.max(half, label)) + 5;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		g.pose().translate(mid, y);
		if (contrast) Ui.rect(g, -span, -3, span * 2, 33, 0xFF000000);
		Ui.text(g, caption, -label, 0, small, Ui.alpha(alpha, contrast ? Ui.WHITE : colors.selection()), Ui.STRONG, !contrast);
		Ui.text(g, name, -half, 9, scale, Ui.alpha(alpha, Ui.WHITE), Ui.NAMES, !contrast);
		if (!contrast) {
			float progress = motion ? Ui.ease((age - 170) / 700f) : 1;
			g.pose().translate(0, 30);
			thread(g, span * progress, alpha * progress, colors.structure());
		}
		g.pose().popMatrix();
		var offset = NoctenState.offsets().get("biome");
		return new Ui.Rect(mid - span - 18 + (float) offset.dx(), y - 4 + (float) offset.dy(), 2 * span + 36, 42);
	}

	/** Simple: the thread under the name, a diamond at its middle and at both ends. */
	private static void thread(GuiGraphicsExtractor g, float length, float a, int tint) {
		if (a <= 0) return;
		int ink = Ui.alpha(a, tint);
		Ui.diamond(g, 0, 0, 4, Ui.alpha(a, Ui.WHITE));
		// Each half is drawn with explicit coordinates: a mirrored pose (scale -1) flips the quads' winding and the
		// left half was culled.
		for (int side = -1; side <= 1; side += 2) {
			float nx = 2 + length, ny = -2;
			Ui.line(g, side * 2, 0, side * nx, ny, 1.25f, Ui.alpha(a * 0.48f, 0x171323));
			Ui.line(g, side * 2, 0, side * nx, ny, 0.65f, ink);
			Ui.diamond(g, side * nx, ny, 2.6f, ink);
		}
	}

	// ---- Full: the title card ----

	/**
	 * Card y (the caption's top) and the bottom of the canvas of art: its ground lies under the lower rule, and the
	 * tallest things in the middle stop 3 gu short of it (the rule never runs through the scenery).
	 */
	private static final float CARD_Y = 44, BAND_BOTTOM = 49;
	private static final int RED = 0xFF4D63, BLUE = 0x4DA8FF;
	/** With Reduced motion the art is shown as it stands at this point of the card (fully built, nothing moving). */
	private static final int HOLD = 2600;
	/** The dissolve: the art sinks away over the card's last second. */
	private static final int OUT = FULL_MS - 1050;

	private Ui.Rect card(GuiGraphicsExtractor g, Minecraft mc, Themes.Colors colors, int cx, double u, long age) {
		boolean motion = Fx.travel();
		float in = motion ? Ui.ease(age / 700f) : Ui.ease(age / 260f);
		float out = motion ? Ui.ease((FULL_MS - age) / 900f) : Ui.ease((FULL_MS - age) / 400f);
		float envelope = in * out;
		float mid = (float) (cx / u);
		int accent = Ui.mix(kind.tint, colors.selection(), 0.25f);
		int lit = Ui.mix(accent, 0xFFFFFF, 0.55f);

		// sizes: the name in tracked capitals, at most 200 gu wide; the caption small and tracked already
		if (advance.length != title.length()) measure();
		float raw = 0;
		for (float a : advance) raw += a;
		float k = Math.min(1.8f, 200 / Math.max(1, raw)), titleW = raw * k - TRACK * k;
		float small = Math.min(0.74f, 136 / Math.max(1, Ui.width(caption, Ui.STRONG)));
		float label = Ui.width(caption, Ui.STRONG, small) / 2;
		float span = Math.max(48, Math.max(titleW / 2, label + 26)) + 10;

		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		g.pose().translate(mid, CARD_Y);
		// the art, straight over the world: Reduced motion shows it built and still, under one plain fade
		float prev = motion ? Fx.fade(1) : Fx.fade(envelope);
		Ui.Rect band = scene(g, mc, motion ? age : HOLD, motion, (float) (g.guiWidth() / u));
		Fx.restore(prev);

		// no plate: a faint haze right behind the letters, a slow glow that catches the ignition
		float ignite = motion ? ignition(age) : Ui.ease(age / 420f);
		float breath = motion ? 0.82f + 0.18f * (float) Math.sin(age / 640.0) : 1;
		float titleA = ignite * out;
		Fx.glow(g, 0, 19, titleW + 30, 22, Ui.alpha(0.24f * envelope, colors.shadow()));
		Fx.glow(g, 0, 19, titleW + 60, 36, Ui.alpha(0.2f * titleA * breath, accent));
		Fx.glow(g, 0, 19, titleW * 0.7f + 24, 18, Ui.alpha(0.14f * titleA * breath, lit));

		// neon rules: drawn out from the middle, the caption between the upper pair
		float draw = motion ? Ui.ease((age - 280) / 820f) : 1;
		float rulesA = draw * out;
		float capA = (motion ? Ui.ease((age - 220) / 520f) : 1) * out;
		Ui.text(g, caption, -label + 0.5f, 0.7f, small, Ui.alpha(0.5f * capA, colors.shadow()), Ui.STRONG);
		Ui.text(g, caption, -label, 0.2f, small, Ui.alpha(capA, lit), Ui.STRONG, true);
		float gap = label + 6, reach = gap + (span - gap) * draw;
		for (int side = -1; side <= 1; side += 2) {
			neon(g, side * gap, 3, side * reach, 3, rulesA, accent, lit);
			if (draw > 0.02f) Ui.diamond(g, side * reach, 3, 2.4f, Ui.alpha(rulesA, lit));
			neon(g, side * 4, 31, side * span * draw, 31, rulesA, accent, lit);
			if (draw > 0.02f) Ui.diamond(g, side * span * draw, 31, 2.4f, Ui.alpha(rulesA, lit));
		}
		Ui.diamond(g, 0, 31, 5.2f, Ui.alpha(rulesA * 0.5f, colors.shadow()));
		Ui.diamond(g, 0, 31, 4, Ui.alpha(rulesA, Ui.WHITE));

		// the name: a slow push in; a faint shadow hugging each letter, red and blue bleeding at the edges, then the
		// warm white letters
		float zoom = !motion ? 1 : 1.06f - 0.06f * easeOut(age / 1500f) + 0.022f * Ui.ease((age - 1500) / (float) (FULL_MS - 1500))
				+ 0.03f * (1 - out);
		g.pose().pushMatrix();
		g.pose().translate(0, 19);
		g.pose().scale(zoom, zoom);
		float x0 = -titleW / 2, ty = -4.6f * k;
		int halo = Ui.alpha(0.3f * titleA, colors.shadow());
		letters(g, x0 - 0.8f, ty, k, halo);
		letters(g, x0 + 0.8f, ty, k, halo);
		letters(g, x0, ty - 0.8f, k, halo);
		letters(g, x0 + 0.7f, ty + 1.1f, k, Ui.alpha(0.6f * titleA, colors.shadow()));
		letters(g, x0 - 0.55f, ty, k, Ui.alpha(0.42f * titleA, RED));
		letters(g, x0 + 0.55f, ty, k, Ui.alpha(0.42f * titleA, BLUE));
		letters(g, x0, ty, k, Ui.alpha(titleA, Ui.mix(0xFFFFFF, kind.tint, 0.14f)));
		g.pose().popMatrix();

		g.pose().popMatrix();
		var offset = NoctenState.offsets().get("biome");
		float left = Math.min(-span - 8, band == null ? -span - 8 : band.x()), right = Math.max(span + 8, band == null ? span + 8 : band.x() + band.w());
		float top = band == null ? -4 : Math.min(-4, band.y());
		return new Ui.Rect(mid + left + (float) offset.dx(), CARD_Y + top + (float) offset.dy(), right - left, BAND_BOTTOM + 2 - top);
	}

	/** Letter spacing of the name, in gu at size 1. */
	private static final float TRACK = 2.1f;

	private void measure() {
		advance = new float[title.length()];
		for (int i = 0; i < advance.length; i++) advance[i] = Ui.width(title.substring(i, i + 1), Ui.NAMES) + TRACK;
	}

	private void letters(GuiGraphicsExtractor g, float x, float y, float k, int argb) {
		if ((argb >>> 24) == 0) return;
		for (int i = 0; i < advance.length; i++) {
			char ch = title.charAt(i);
			if (ch != ' ') Ui.text(g, ch < 0x80 && LETTERS[ch] != null ? LETTERS[ch] : String.valueOf(ch), x, y, k, argb, Ui.NAMES);
			x += advance[i] * k;
		}
	}

	private static final String[] LETTERS = new String[0x80];
	static { for (char c = ' '; c < 0x7F; c++) LETTERS[c] = String.valueOf(c); }

	/** A neon rule: a soft band of light under a thin bright line. */
	private static void neon(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float a, int accent, int lit) {
		if (a <= 0.01f || Math.abs(x1 - x0) < 0.5f) return;
		Fx.glowLine(g, x0, y0, x1, y1, 6, Ui.alpha(0.34f * a, accent));
		Ui.line(g, x0, y0, x1, y1, 0.7f, Ui.alpha(a, lit));
	}

	/**
	 * The name lights like a tube: dark until 380 ms, two stutters, then on by 900 ms; later two brief dips. Only with
	 * motion on (Reduced motion fades it in).
	 */
	static float ignition(long age) {
		if (age < 380) return 0;
		if (age < 900) {
			for (int i = 1; i < IGNITE_T.length; i++) {
				if (age < IGNITE_T[i]) {
					float t = (age - IGNITE_T[i - 1]) / (float) (IGNITE_T[i] - IGNITE_T[i - 1]);
					return IGNITE_A[i - 1] + (IGNITE_A[i] - IGNITE_A[i - 1]) * t;
				}
			}
		}
		if (age >= 2620 && age < 2700) return 0.6f;
		if (age >= 3380 && age < 3420) return 0.78f;
		return 1;
	}

	private static final int[] IGNITE_T = {380, 420, 470, 520, 560, 610, 660, 760, 820, 900};
	private static final float[] IGNITE_A = {0, 0.9f, 0.18f, 0.05f, 0.85f, 0.4f, 1, 0.72f, 1, 1};

	private static float easeOut(float t) { t = Math.clamp(t, 0f, 1f); return 1 - (1 - t) * (1 - t) * (1 - t); }

	private static float easeIn(float t) { t = Math.clamp(t, 0f, 1f); return t * t; }

	// ---- the scene: transparent pixel art that builds itself around the name ----

	/** The art sheet (tools/gen_world_entry_sprites.py): 10 scenes of three layers (far, near, ground), then sprites. */
	static final class Art {
		static final Identifier SHEET = Identifier.fromNamespaceAndPath("nocten", "textures/gui/world_entry/sheet.png");
		static final int W = 384, H = 72, SHEET_W = 384, SHEET_H = 2184, SPRITE_Y = 2160, LAYERS = 30;
		static final int FOREST_DAY = 0, FOREST_NIGHT = 1, PLAINS = 2, DESERT = 3, SNOW = 4, OCEAN = 5, NETHER = 6, END = 7,
			CAVE = 8, MUSHROOM = 9;
		static final int FAR = 0, NEAR = 1, GROUND = 2;
		/** Width of the columns that rise one after another, in art pixels. */
		static final int CH = 4, CHUNKS = W / CH;
		/** Sprite rectangles: u, v, width, height. */
		static final int[] SUN = {0, SPRITE_Y, 24, 24}, MOON = {24, SPRITE_Y, 20, 20}, GHAST = {48, SPRITE_Y, 20, 22},
			GHAST_SMALL = {72, SPRITE_Y, 12, 14}, DRAGON = {88, SPRITE_Y, 56, 22}, ISLAND = {148, SPRITE_Y, 48, 24},
			ISLAND_SMALL = {200, SPRITE_Y, 28, 14}, CLOUD = {232, SPRITE_Y, 40, 10};

		/**
		 * Per layer and column: the first opaque row from the top, and the row after the last opaque one (H and 0 for
		 * an empty column). A column rises over its own height, so a bush and a tall tree both take the whole build.
		 */
		static final byte[] TOP = new byte[LAYERS * CHUNKS], BOTTOM = new byte[LAYERS * CHUNKS];

		private static GpuTexture texture;
		private static GpuTextureView view;
		private static GpuSampler sampler;
		private static boolean failed;

		/** Uploads the sheet once into its own texture (sampled nearest). False if that failed: the card then has no art. */
		static boolean ready(Minecraft mc) {
			if (view != null) return true;
			if (failed) return false;
			try {
				var res = mc.getResourceManager().getResource(SHEET);
				if (res.isEmpty()) { failed = true; return false; }
				try (var in = res.get().open(); NativeImage img = NativeImage.read(in)) {
					if (img.getWidth() != SHEET_W || img.getHeight() != SHEET_H) { failed = true; return false; }
					for (int l = 0; l < LAYERS; l++) {
						for (int c = 0; c < CHUNKS; c++) {
							int top = H, bottom = 0;
							for (int x = c * CH; x < c * CH + CH; x++) {
								for (int y = 0; y < H; y++) {
									if ((img.getPixel(x, l * H + y) >>> 24) == 0) continue;
									top = Math.min(top, y);
									bottom = Math.max(bottom, y + 1);
								}
							}
							TOP[l * CHUNKS + c] = (byte) top;
							BOTTOM[l * CHUNKS + c] = (byte) bottom;
						}
					}
					var device = RenderSystem.getDevice();
					texture = device.createTexture(() -> "nocten_world_entry", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
						GpuFormat.RGBA8_UNORM, img.getWidth(), img.getHeight(), 1, 1);
					view = device.createTextureView(texture);
					sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
					HudBridge.upload(img, texture);
				}
				return true;
			} catch (Exception | LinkageError e) {
				failed = true;
				if (view != null) view.close();
				if (texture != null) texture.close();
				view = null;
				texture = null;
				return false;
			}
		}

		/** One sheet rectangle at whole art pixels (x, y) of the current pose. */
		static void blit(GuiGraphicsExtractor g, int u, int v, int w, int h, int x, int y, int argb) {
			int col = Fx.apply(argb);
			if ((col >>> 24) == 0 || w <= 0 || h <= 0) return;
			HudBridge.blitView(g, view, sampler, x, y, x + w, y + h, u / (float) SHEET_W, (u + w) / (float) SHEET_W,
				v / (float) SHEET_H, (v + h) / (float) SHEET_H, col);
		}
	}

	/** Night: the land in a cool moonlit multiply. */
	private static final int NIGHT_TINT = 0x8C9AD0;
	/** Stars of the night and the End: x, y in art pixels, in the order they blink in. */
	private static final int[] STARS = {150, 8, 236, 4, 118, 15, 270, 18, 96, 3, 198, 12, 312, 7, 60, 10, 172, 2, 254, 11,
		30, 16, 340, 13, 132, 21, 212, 22, 84, 20, 290, 2, 12, 5, 366, 4, 46, 2, 324, 21, 108, 9, 188, 19};

	/**
	 * How a layer's columns rise and sink: the middle column starts rising at {@code in}, the outermost {@code spread} ms
	 * later, each over {@code dur} ms; in the dissolve the outermost sinks first, at {@code out}, the middle
	 * {@code outSpread} ms later, each over {@code outDur} ms (the reverse of the build).
	 */
	private record Build(int in, int spread, int dur, int out, int outSpread, int outDur) {}

	private static final Build FAR = new Build(300, 560, 480, OUT + 160, 300, 420), NEAR = new Build(560, 760, 560, OUT, 300, 400);
	/** The ground grows out from the middle column by column, and draws back to it at the very end. */
	private static final int GROUND_IN = 80, GROUND_DUR = 820, GROUND_OUT = OUT + 520, GROUND_OUT_DUR = 480;
	/** Where the canvas fades out at its visible ends, in art pixels. */
	private static final int FADE = 44;

	private int px;
	private float artK, vis;
	/** Art rows the cave's ceiling is lowered by this frame (to clear the compass block). */
	private int drop;
	/** The art row just above the caption, and the row under which nothing hangs at the sides (above the ground). */
	private static final int CAPTION_ROW = (int) (Art.H - BAND_BOTTOM) - 1, HANG_ROW = 61;
	// the run of columns waiting to be drawn as one quad (columns in the same state merge)
	private int runX0 = -1, runX1, runY0, runY1, runV, runArgb;

	/**
	 * Draws the scene centred on the card (the pose is in gu, at the card's origin) at card time {@code t} and returns
	 * the canvas's visible part in card coordinates, or null when the art could not be loaded.
	 */
	private Ui.Rect scene(GuiGraphicsExtractor g, Minecraft mc, long t, boolean motion, float screenW) {
		if (t >= FULL_MS || !Art.ready(mc)) return null;
		// a whole number of screen pixels per art pixel, close to 1 gu
		double gs;
		try { gs = mc.getWindow().getGuiScale(); } catch (RuntimeException e) { gs = 1; }
		float sx = (float) Math.sqrt(g.pose().m00() * g.pose().m00() + g.pose().m01() * g.pose().m01());
		float ppg = (float) (sx * gs);
		px = Math.max(1, (int) Math.floor(ppg + 0.25f));
		artK = px / ppg; // gu per art pixel
		// the canvas takes at most about 60 % of the screen's width; its ends fade out wherever they are cut
		vis = Math.min(Art.W / 2f, 0.3f * screenW / artK);
		float bw = Art.W * artK, bh = Art.H * artK, left = -bw / 2, top = BAND_BOTTOM - bh;

		g.pose().pushMatrix();
		g.pose().translate(left, top);
		snap(g, gs);
		g.pose().scale(artK, artK);
		float drift = motion ? t / (float) FULL_MS : 0, sec = motion ? t / 1000f : HOLD / 1000f;
		float sky = motion ? 1 - Ui.ease((t - (OUT + 380)) / 600f) : 1;
		boolean dark = night && kind != Kind.CAVE;
		// a grey day dims the land a little, a storm a little more
		int land = night ? NIGHT_TINT : thunder ? STORM_TINT : rain ? RAIN_TINT : 0xFFFFFF;
		switch (kind) {
			case FOREST -> {
				sky(g, t, sec, drift, sky, true);
				layers(g, night ? Art.FOREST_NIGHT : Art.FOREST_DAY, t, drift, night ? 0xFFFFFF : land, false);
				if (night) fireflies(g, t, sec);
			}
			case PLAINS -> { sky(g, t, sec, drift, sky, true); layers(g, Art.PLAINS, t, drift, land, false); }
			case DESERT -> { sky(g, t, sec, drift, sky, false); layers(g, Art.DESERT, t, drift, land, false); }
			case SNOW -> { sky(g, t, sec, drift, sky, false); layers(g, Art.SNOW, t, drift, land, false); flakes(g, t, sec, sky); }
			case OCEAN -> { sky(g, t, sec, drift, sky, true); layers(g, Art.OCEAN, t, drift, land, false); }
			case MUSHROOM -> { sky(g, t, sec, drift, sky, true); layers(g, Art.MUSHROOM, t, drift, land, false); }
			case NETHER -> {
				// two ghasts drift in from the sides, bobbing
				float gx = -26 + 62 * easeOut((t - 1000) / 1400f) + 6 * drift;
				drawSprite(g, Art.GHAST, gx, 4 + bob(sec, 0.7f, 0), 0.72f * sky * Math.min(1, (t - 1000) / 500f));
				float hx = Art.W + 10 - 76 * easeOut((t - 1300) / 1400f) - 4 * drift;
				drawSprite(g, Art.GHAST_SMALL, hx, 14 + bob(sec, 0.9f, 2), 0.6f * sky * Math.min(1, (t - 1300) / 500f));
				// the lava glows up from dark: a low haze over the river, and the river's own colour
				float glow = Ui.ease((t - 200) / 1300f) * (motion ? 0.9f + 0.1f * (float) Math.sin(sec * 3.1f) : 1) * sky;
				Fx.glow(g, Art.W / 2f, Art.H - 4, Art.W * 0.9f, 20, Ui.alpha(0.2f * glow, 0xFF6A2A));
				layers(g, Art.NETHER, t, drift, 0xFFFFFF, false);
				embers(g, t, sec, sky);
			}
			case END -> {
				stars(g, t, sec, sky, motion);
				float rise = easeOut((t - 900) / 900f);
				drawSprite(g, Art.ISLAND, 24, 10 + Math.round(16 * (1 - rise)) + bob(sec, 0.45f, 0), 0.78f * rise * sky);
				float rise2 = easeOut((t - 1150) / 900f);
				drawSprite(g, Art.ISLAND_SMALL, 324, 20 + Math.round(12 * (1 - rise2)) + bob(sec, 0.6f, 3), 0.62f * rise2 * sky);
				// the dragon crosses the sky above the name, in from the left
				drawSprite(g, Art.DRAGON, -60 + Math.max(0, t - 1200) * 0.065f, 1 + bob(sec, 0.5f, 1), 0.9f * sky);
				layers(g, Art.END, t, drift, 0xFFFFFF, false);
			}
			case CAVE -> {
				// the ceiling hangs below the compass and the coordinates when it would cover them
				float biomeDy = (float) NoctenState.offsets().get("biome").dy();
				float clear = compassFloor - biomeDy - CARD_Y; // in card gu
				drop = clear == Float.NEGATIVE_INFINITY ? 0 : Math.clamp((int) Math.ceil((clear - top) / artK), 0, CAPTION_ROW);
				layers(g, Art.CAVE, t, drift, 0xFFFFFF, true);
				g.pose().pushMatrix();
				g.pose().translate(0, drop); // the drops fall from the lowered teeth
				drips(g, t, sec, sky);
				g.pose().popMatrix();
				drop = 0;
			}
		}
		if (dark && kind != Kind.FOREST && kind != Kind.END && kind != Kind.NETHER) fireflies(g, t, sec);
		g.pose().popMatrix();
		return new Ui.Rect(-vis * artK, top, 2 * vis * artK, bh);
	}

	/** Moves the current origin onto the screen's pixel grid, so whole art pixels land on whole screen pixels. */
	private static void snap(GuiGraphicsExtractor g, double gs) {
		var m = g.pose();
		float tx = m.m20(), ty = m.m21();
		float nx = (float) (Math.round(tx * gs) / gs), ny = (float) (Math.round(ty * gs) / gs);
		if (Math.abs(m.m00()) > 1e-6f && Math.abs(m.m11()) > 1e-6f) m.translate((nx - tx) / m.m00(), (ny - ty) / m.m11());
	}

	/** {@code art} art pixels, rounded to whole screen pixels (so things move smoothly yet stay crisp). */
	private float snapped(float art) { return Math.round(art * px) / (float) px; }

	private static int bob(float sec, float speed, float phase) { return (int) Math.round(Math.sin(sec * speed * Math.PI + phase)); }

	/** 1 inside the canvas's visible part, fading to 0 over FADE art pixels at its ends. */
	private float edge(float x) { return Ui.ease((vis - Math.abs(x - Art.W / 2f)) / FADE); }

	/** A sprite at art pixel (x, y), x rounded to whole screen pixels, faded where the canvas ends. */
	private void drawSprite(GuiGraphicsExtractor g, int[] r, float x, int y, float a) { drawSprite(g, r, x, y, a, 0xFFFFFF); }

	/** {@link #drawSprite}, multiplied by {@code rgb} (grey rain clouds). */
	private void drawSprite(GuiGraphicsExtractor g, int[] r, float x, int y, float a, int rgb) {
		a *= edge(x + r[2] / 2f);
		if (a <= 0.004f) return;
		g.pose().pushMatrix();
		g.pose().translate(snapped(x), 0);
		Art.blit(g, r[0], r[1], r[2], r[3], 0, y, Ui.alpha(Math.min(1, a), rgb));
		g.pose().popMatrix();
	}

	/** A scene's three layers: the ground grows out from the middle, then the far and the near layers rise. */
	private void layers(GuiGraphicsExtractor g, int scene, long t, float drift, int multiply, boolean ceiling) {
		ground(g, scene * 3 + Art.GROUND, t, multiply);
		rise(g, scene * 3 + Art.FAR, FAR, t, snapped(2 * drift), 0.9f, multiply, ceiling);
		rise(g, scene * 3 + Art.NEAR, NEAR, t, snapped(5 * drift), 1, multiply, false);
	}

	private void ground(GuiGraphicsExtractor g, int layer, long t, int multiply) {
		float grow = easeOut((t - GROUND_IN) / (float) GROUND_DUR) * (1 - easeIn((t - GROUND_OUT) / (float) GROUND_OUT_DUR));
		int reach = Math.round(grow * Art.W / 2f);
		if (reach <= 0) return;
		int v = layer * Art.H;
		for (int c = 0; c < Art.CHUNKS; c++) {
			int x0 = Math.max(c * Art.CH, Art.W / 2 - reach), x1 = Math.min(c * Art.CH + Art.CH, Art.W / 2 + reach);
			int top = Art.TOP[layer * Art.CHUNKS + c];
			if (x1 <= x0 || top >= Art.H) continue;
			float a = edge(c * Art.CH + Art.CH / 2f);
			if (a <= 0.004f) continue;
			column(g, x0, x1, 0, Art.H, v, Ui.alpha(a, multiply));
		}
		flush(g);
	}

	/**
	 * A layer whose columns rise row by row, the middle ones first (or grow down from the top, for a ceiling): each
	 * column shows the part of its own height it has reached, in whole rows, eased out without overshoot; in the
	 * dissolve they sink back the same way, the outermost first.
	 */
	private void rise(GuiGraphicsExtractor g, int layer, Build b, long t, float shift, float alpha, int multiply, boolean down) {
		int v = layer * Art.H;
		int lowered = down ? drop : 0;
		g.pose().pushMatrix();
		g.pose().translate(-shift, lowered);
		for (int c = 0; c < Art.CHUNKS; c++) {
			int i = layer * Art.CHUNKS + c, top = Art.TOP[i], bottom = Art.BOTTOM[i];
			float centre = c * Art.CH + Art.CH / 2f, d = Math.min(1, Math.abs(centre - Art.W / 2f) / (Art.W / 2f));
			if (lowered > 0) { // a lowered ceiling stops above the caption in the middle, above the ground at the sides
				float side = Ui.ease((Math.abs(centre - Art.W / 2f) - 104) / 56f);
				bottom = Math.min(bottom, Math.round(CAPTION_ROW + (HANG_ROW - CAPTION_ROW) * side) - lowered);
			}
			if (top >= bottom) continue;
			float up = easeOut((t - b.in() - d * b.spread()) / (float) b.dur());
			float sink = easeIn((t - b.out() - (1 - d) * b.outSpread()) / (float) b.outDur());
			float p = up * (1 - sink);
			int rows = Math.round(p * (bottom - top));
			if (rows <= 0) continue;
			float a = alpha * edge(centre - shift) * Math.min(1, 0.35f + p);
			if (a <= 0.004f) continue;
			int argb = Ui.alpha(a, multiply);
			if (rows >= bottom - top) column(g, c * Art.CH, c * Art.CH + Art.CH, 0, lowered > 0 ? bottom : Art.H, v, argb);
			else if (down) column(g, c * Art.CH, c * Art.CH + Art.CH, top, top + rows, v, argb);
			else column(g, c * Art.CH, c * Art.CH + Art.CH, bottom - rows, bottom, v, argb);
		}
		flush(g);
		g.pose().popMatrix();
	}

	/** Queues one column's rectangle; neighbours with the same rows and colour join it in a single quad. */
	private void column(GuiGraphicsExtractor g, int x0, int x1, int y0, int y1, int v, int argb) {
		if (runX0 >= 0 && x0 == runX1 && y0 == runY0 && y1 == runY1 && v == runV && argb == runArgb) {
			runX1 = x1;
			return;
		}
		flush(g);
		runX0 = x0; runX1 = x1; runY0 = y0; runY1 = y1; runV = v; runArgb = argb;
	}

	private void flush(GuiGraphicsExtractor g) {
		if (runX0 < 0) return;
		Art.blit(g, runX0, runV + runY0, runX1 - runX0, runY1 - runY0, runX0, runY0, runArgb);
		runX0 = -1;
	}

	/**
	 * The sky of an Overworld scene: the sun (and clouds drifting in) by day, the moon and stars blinking in by night.
	 * The sun and the moon stand well right of the middle, clear of the compass. In rain there is no sun, moon or star:
	 * grey clouds drift in over every scene instead (darker in a thunderstorm).
	 */
	private void sky(GuiGraphicsExtractor g, long t, float sec, float drift, float sky, boolean clouds) {
		float rise = easeOut((t - 850) / 900f), set = motion() ? easeIn((t - (OUT + 300)) / 700f) : 0;
		int y = Math.round(12 * (1 - rise) + 10 * set);
		float a = Math.min(1, rise * 1.6f) * (1 - set);
		if (rain) {
			int grey = thunder ? 0x7C8394 : 0xB4BAC8;
			drawSprite(g, Art.CLOUD, -40 + 104 * easeOut((t - 700) / 1500f) + 12 * drift, 8, 0.85f * sky, grey);
			drawSprite(g, Art.CLOUD, SKY_X - 14 + 6 * drift, 4 + y, 0.8f * a * sky, grey);
			drawSprite(g, Art.CLOUD, Art.W + 4 - 92 * easeOut((t - 1050) / 1500f) - 8 * drift, 18, 0.7f * sky, grey);
			return;
		}
		if (night) {
			stars(g, t, sec, sky, motion());
			Fx.glow(g, SKY_X + 10, 12 + y, 34, 34, Ui.alpha(0.2f * a, 0xD8E4FF));
			drawSprite(g, Art.MOON, SKY_X - 3 * drift, 2 + y, a);
		} else {
			Fx.glow(g, SKY_X + 12, 14 + y, 44, 44, Ui.alpha(0.22f * a, 0xFFE0A0));
			drawSprite(g, Art.SUN, SKY_X - 3 * drift, 2 + y, 0.95f * a);
			if (clouds) {
				drawSprite(g, Art.CLOUD, -40 + 104 * easeOut((t - 900) / 1500f) + 12 * drift, 9, 0.72f * sky);
				drawSprite(g, Art.CLOUD, Art.W + 4 - 92 * easeOut((t - 1250) / 1500f) - 8 * drift, 20, 0.55f * sky);
			}
		}
	}

	/** Where the sun and the moon stand, in art pixels: about 110 right of the middle, out past the compass's SW label. */
	private static final int SKY_X = 292;
	private static final int RAIN_TINT = 0xD2D6E0, STORM_TINT = 0xB0B6C6;

	private static boolean motion() { return Fx.travel(); }

	/** Stars blink in one by one (a short bright cross, then a twinkling pixel). */
	private static void stars(GuiGraphicsExtractor g, long t, float sec, float sky, boolean motion) {
		for (int i = 0; i < STARS.length; i += 2) {
			long s = t - (700 + i * 30L);
			if (s < 0) continue;
			int x = STARS[i], y = STARS[i + 1], col = i % 6 == 0 ? 0xFFF2D0 : 0xDDE6FF;
			if (s < 110) {
				float f = 1 - s / 110f;
				Ui.rect(g, x - 1, y, 3, 1, Ui.alpha(f * sky, col));
				Ui.rect(g, x, y - 1, 1, 3, Ui.alpha(f * sky, col));
			}
			float tw = motion ? 0.55f + 0.45f * (float) Math.sin(sec * 2.1f + i * 1.7f) : 0.85f;
			Ui.rect(g, x, y, 1, 1, Ui.alpha(sky * Math.max(tw, s < 110 ? 1 : 0), col));
		}
	}

	/** Fireflies over the land: a soft light and one bright pixel each, wandering slowly; they start one by one. */
	private static void fireflies(GuiGraphicsExtractor g, long t, float sec) {
		for (int i = 0; i < 8; i++) {
			float on0 = Ui.ease((t - 1600 - i * 140) / 400f) * (1 - Ui.ease((t - OUT) / 500f));
			if (on0 <= 0) continue;
			float x = 20 + i * 46 + 5 * (float) Math.sin(sec * 0.7f + i * 2.3f), y = 48 + 5 * (float) Math.sin(sec * 0.9f + i * 1.1f);
			float on = on0 * (0.5f + 0.5f * (float) Math.sin(sec * 2.4f + i * 2.9f));
			Fx.glow(g, x + 0.5f, y + 0.5f, 7, 7, Ui.alpha(0.45f * on, 0xFFF49A));
			Ui.rect(g, (int) x, (int) y, 1, 1, Ui.alpha(on0 * (0.4f + 0.6f * on), 0xFFF8C8));
		}
	}

	/** Embers rising from the lava river, fading as they climb; they start one after another once the lava glows. */
	private static void embers(GuiGraphicsExtractor g, long t, float sec, float sky) {
		for (int i = 0; i < 14; i++) {
			long s = t - (1400 + i * 110L);
			if (s < 0) continue;
			float p = (s / 1000f * (0.16f + 0.03f * (i % 4)) + i * 0.137f) % 1;
			int x = 8 + (i * 59) % 368 + (int) Math.round(3 * Math.sin(sec * 1.3 + i));
			int y = Art.H - 6 - (int) (p * 40);
			Ui.rect(g, x, y, 1, 1, Ui.alpha(sky * (1 - p), i % 3 == 0 ? 0xFFE08A : 0xFF8A3A));
		}
	}

	/** Snow starting to fall, slowly and slantwise. */
	private static void flakes(GuiGraphicsExtractor g, long t, float sec, float sky) {
		for (int i = 0; i < 24; i++) {
			long s = t - (1200 + i * 60L);
			if (s < 0) continue;
			float p = (s / 1000f * (0.09f + 0.02f * (i % 3)) + i * 0.173f) % 1;
			int x = (int) ((8 + i * 61 + p * 10) % 376), y = (int) (p * 66);
			Ui.rect(g, x, y, 1, 1, Ui.alpha(sky * 0.85f * Math.min(1, (1 - p) * 4), 0xF4F8FF));
		}
	}

	/** Drops falling from the cave's teeth, one after another. */
	private static void drips(GuiGraphicsExtractor g, long t, float sec, float sky) {
		for (int i = 0; i < 7; i++) {
			long s = t - (1700 + i * 160L);
			if (s < 0) continue;
			float p = (s / 1000f * 0.45f + i * 0.31f) % 1;
			int x = 22 + i * 56, y = 14 + (int) (p * p * 48);
			Ui.rect(g, x, y, 1, 2, Ui.alpha(sky * (1 - p * 0.6f), 0x9AD8FF));
		}
	}
}
