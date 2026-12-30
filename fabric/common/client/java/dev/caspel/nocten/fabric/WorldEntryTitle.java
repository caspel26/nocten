package dev.caspel.nocten.fabric;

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

/** One arrival per client level or biome change. Sample the surroundings once, independently of the minimap. */
final class WorldEntryTitle {
	private enum Kind {
		LEAVES(0xBCE99F), FIREFLIES(0xFFF49A), SAND(0xFFD49D), SNOW(0xE2F8FF), WAVE(0x87E5FF),
		RAYS(0xFFECB2), EMBERS(0xFF9056), VOID(0xCDADFF), CAVE(0x96D8E9);

		final int tint;
		Kind(int tint) { this.tint = tint; }
	}

	private WeakReference<Level> previous = new WeakReference<>(null);
	private String key, name, caption;
	private Kind kind;
	private long start;

	private static Kind classify(ClientLevel level, BlockPos pos, Holder<Biome> biome, String path) {
		if (level.dimension() == Level.NETHER) return Kind.EMBERS;
		if (level.dimension() == Level.END) return Kind.VOID;
		int x = pos.getX(), z = pos.getZ();
		int roof = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
		if (path.contains("caves") || path.equals("deep_dark")
				|| (roof > pos.getY() + 8 && !biome.is(BiomeTags.IS_OCEAN)))
			return Kind.CAVE;
		if (biome.value().getBaseTemperature() < 0.15f) return Kind.SNOW;
		if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) return Kind.WAVE;
		if (path.contains("desert") || biome.is(BiomeTags.IS_BADLANDS)) return Kind.SAND;
		if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE)) {
			long time = Math.floorMod(level.getOverworldClockTime(), 24000L);
			return time >= 13000 && time < 23000 ? Kind.FIREFLIES : Kind.LEAVES;
		}
		return Kind.RAYS;
	}

	Ui.Rect draw(GuiGraphicsExtractor g, Minecraft mc, Player player, Themes.Colors colors, int cx, double u, long now, WorldEntry mode) {
		var level = mc.level;
		var pos = player.blockPosition();
		if (level == null || !level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return null;
		var biome = level.getBiome(pos);
		String current = biome.getRegisteredName();
		if (previous.get() != level || !current.equals(key)) {
			previous = new WeakReference<>(level);
			key = current;
			Identifier id = Identifier.parse(key);
			name = Component.translatableWithFallback("biome." + id.getNamespace() + "." + id.getPath(),
				SettingsScreen.cap(id.getPath().replace('_', ' '))).getString();
			String world = Waypoints.dimensionName(Waypoints.dimension(level)).toUpperCase(Locale.ROOT);
			caption = world.codePoints().mapToObj(Character::toString).collect(java.util.stream.Collectors.joining(" "));
			kind = classify(level, pos, biome, id.getPath());
			start = now;
		}
		long age = now - start;
		if (age < 0 || age >= 4200) return null;
		boolean contrast = Ui.highContrast(), motion = !contrast && Fx.travel();
		float enter = motion ? Ui.ease(age / 520f) : 1;
		float alpha = motion ? enter * Ui.ease((4200 - age) / 760f) : 1;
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
			boolean full = mode == WorldEntry.FULL;
			int tint = full ? Ui.mix(colors.structure(), kind.tint, 0.72f) : colors.structure();
			g.pose().translate(0, 30);
			thread(g, span * progress, alpha * progress, tint, full, motion ? age / 1000f : 0);
		}
		g.pose().popMatrix();
		var offset = NoctenState.offsets().get("biome");
		return new Ui.Rect(mid - span - 18 + (float) offset.dx(), y - 4 + (float) offset.dy(), 2 * span + 36, 42);
	}

	private void thread(GuiGraphicsExtractor g, float length, float a, int tint, boolean full, float t) {
		if (a <= 0) return;
		int ink = Ui.alpha(a, tint);
		if (full && kind == Kind.VOID) Ui.spriteF(g, "map_ring", -6, -6, 12, 12, ink);
		Ui.diamond(g, 0, 0, 4, Ui.alpha(a, Ui.WHITE));
		// Each half is drawn with explicit coordinates: a mirrored pose (scale -1) flips the quads' winding and the
		// left half was culled.
		for (int side = -1; side <= 1; side += 2) {
			boolean ripple = full && (kind == Kind.WAVE || kind == Kind.EMBERS);
			int segments = ripple ? 8 : 1;
			float x = 2, y = 0;
			for (int i = 1; i <= segments; i++) {
				float f = (float) i / segments;
				float nx = 2 + length * f;
				float ny = -2 * f * f;
				if (ripple) ny += (kind == Kind.WAVE ? 1.5f : 0.55f) * sin(f * 3.14f) * sin(f * 9 - t * (kind == Kind.WAVE ? 3 : 7));
				Ui.line(g, side * x, y, side * nx, ny, 1.25f, Ui.alpha(a * 0.48f, 0x171323));
				Ui.line(g, side * x, y, side * nx, ny, 0.65f, ink);
				x = nx;
				y = ny;
			}
			Ui.diamond(g, side * x, y, 2.6f, ink);
			if (full) ornaments(g, x, side, t, a, tint);
		}
	}

	private static float sin(float angle) { return (float) Math.sin(angle); }

	// Three fixed phase offsets per side. No particle list or random sampling in the render loop.
	private void ornaments(GuiGraphicsExtractor g, float edge, int side, float t, float a, int tint) {
		for (int i = 0; i < 3; i++) {
			float phase = (t * 0.36f + i * 0.33f + (side > 0 ? 0.22f : 0.09f)) % 1;
			float x = edge + 2 + i * 3, y = -5 - i * 6;
			float drift = 2 * sin(phase * 6.28f);
			int ink = Ui.alpha(a * sin(phase * 3.14f), tint);
			switch (kind) {
				case LEAVES -> {
					g.pose().pushMatrix();
					g.pose().translate(side * (x + drift), -26 + phase * 23);
					g.pose().rotate(side * (0.6f + drift * 0.45f));
					Ui.spriteF(g, "diamond", -1.2f, -2.6f, 2.4f, 5.2f, ink);
					g.pose().popMatrix();
				}
				case FIREFLIES, VOID -> {
					float px = side * (x + drift), py = y - phase * 6;
					Ui.diamond(g, px, py, 5, Ui.alpha((ink >>> 24) / 5, tint));
					Ui.diamond(g, px, py, 2.4f, ink);
				}
				case SAND -> Ui.line(g, side * (x + drift - 3), y, side * (x + drift + 5), y - 1, 0.8f, ink);
				case SNOW -> {
					float py = -27 + phase * 24;
					Ui.diamondRing(g, side * (x + drift), py, 4, ink);
					Ui.line(g, side * (x + drift), py - 3, side * (x + drift), py + 3, 0.6f, ink);
				}
				case RAYS -> Ui.line(g, side * x, -6 - i * 3, side * (x + 5), -16 - i * 4, 0.85f, ink);
				case EMBERS -> Ui.diamond(g, side * (x + drift), -3 - phase * 24, 1.6f + phase, ink);
				case CAVE -> {
					float py = -27 + phase * phase * 25;
					if (i == 1) Ui.line(g, side * x, py - 4, side * x, py, 0.6f, ink);
					Ui.diamond(g, side * x, py, i == 1 ? 2.6f : 1.3f, ink);
				}
				case WAVE -> { return; }
			}
		}
	}
}
