package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * The mark and the name drawn from their own textures, so they stay crisp at every GUI scale. GUI atlas sprites and
 * TrueType glyph sheets are sampled nearest without mipmaps, which is what made the large mark and title step. These
 * are white alpha masks (textures/gui/brand, written by tools/gen_brand_marks.py from the vector masters), uploaded
 * once with a full mip chain and drawn through the same texture-view blit as the minimap (HudBridge.blitView) with a
 * linear, mipmapped sampler: magnified they are smooth, minified they are averaged instead of dropping texels.
 * If a texture cannot be created the mark falls back to its 256-px atlas sprite and the name to the title face.
 */
final class BrandArt {
	private BrandArt() {}

	enum Art {
		/** The frame (two open brackets), 1024 px. */
		FRAME("frame", "mark_frame"),
		/** The optical frame for draws of 32 physical pixels or less, 256 px. */
		FRAME_OPTICAL("frame_optical", "mark_frame"),
		/** The frozen Axis: diamond and Subtle Arc base, 1024 px. */
		AXIS("axis", "mark_axis"),
		/** "Nocten" in Space Grotesk 600, 1024 x 256: cap height 192 px, baseline at y 216, centred. */
		WORDMARK("wordmark", null);

		final Identifier id;
		final String fallback;
		GpuTexture texture;
		GpuTextureView view;
		int width, height;
		boolean failed;

		Art(String file, String fallback) {
			this.id = Identifier.fromNamespaceAndPath("nocten", "textures/gui/brand/" + file + ".png");
			this.fallback = fallback;
		}
	}

	/** The wordmark texture's layout (see Art.WORDMARK). */
	private static final float WORD_CAP = 192, WORD_CAP_TOP = 24;
	/** At or below this many physical pixels the optical frame is drawn. */
	private static final float OPTICAL_PX = 32;

	private static GpuSampler sampler;

	/** Uploads the art once (with its mip chain); false if that failed. */
	private static boolean ready(Art a) {
		if (a.view != null) return true;
		if (a.failed) return false;
		try {
			var res = Minecraft.getInstance().getResourceManager().getResource(a.id);
			if (res.isEmpty()) { a.failed = true; return false; }
			try (var in = res.get().open(); NativeImage base = NativeImage.read(in)) {
				int w = base.getWidth(), h = base.getHeight();
				// the engine halves each side without clamping at 1, so the chain stops where the shorter side reaches 1
				int levels = 32 - Integer.numberOfLeadingZeros(Math.min(w, h));
				// every texel white, only the coverage varies: filtering never pulls a dark fringe into the edge
				for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) base.setPixel(x, y, (base.getPixel(x, y) & 0xFF000000) | 0xFFFFFF);
				var device = RenderSystem.getDevice();
				a.texture = device.createTexture(() -> "nocten_brand_" + a.name().toLowerCase(java.util.Locale.ROOT),
					GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, w, h, 1, levels);
				a.view = device.createTextureView(a.texture);
				if (sampler == null) sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
				HudBridge.uploadMip(base, a.texture, 0);
				NativeImage prev = base;
				for (int l = 1; l < levels; l++) {
					NativeImage next = halve(prev);
					HudBridge.uploadMip(next, a.texture, l);
					if (prev != base) prev.close();
					prev = next;
				}
				if (prev != base) prev.close();
				a.width = w;
				a.height = h;
			}
			return true;
		} catch (Exception | LinkageError e) {
			a.failed = true;
			org.slf4j.LoggerFactory.getLogger("Nocten").warn("Brand art {} unavailable, using the fallback", a.id, e);
			if (a.view != null) a.view.close();
			if (a.texture != null) a.texture.close();
			a.view = null;
			a.texture = null;
			return false;
		}
	}

	/** The next mip level: a 2x2 box average of the coverage (the colour is white throughout). */
	private static NativeImage halve(NativeImage src) {
		int sw = src.getWidth(), sh = src.getHeight(), w = Math.max(1, sw / 2), h = Math.max(1, sh / 2);
		NativeImage out = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int x0 = Math.min(sw - 1, 2 * x), x1 = Math.min(sw - 1, 2 * x + 1), y0 = Math.min(sh - 1, 2 * y), y1 = Math.min(sh - 1, 2 * y + 1);
				int a = ((src.getPixel(x0, y0) >>> 24) + (src.getPixel(x1, y0) >>> 24) + (src.getPixel(x0, y1) >>> 24) + (src.getPixel(x1, y1) >>> 24) + 2) >> 2;
				out.setPixel(x, y, (a << 24) | 0xFFFFFF);
			}
		}
		return out;
	}

	/** Draws one piece of art stretched over (x, y, w, h) of the current pose; false if it is unavailable. */
	static boolean draw(GuiGraphicsExtractor g, Art a, float x, float y, float w, float h, int argb) {
		if (!ready(a)) {
			if (a.fallback == null) return false;
			Ui.spriteF(g, a.fallback, x, y, w, h, argb);
			return true;
		}
		int col = Fx.apply(argb);
		if ((col >>> 24) == 0 || w <= 0 || h <= 0) return true;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		HudBridge.blitView(g, a.view, sampler, 0, 0, 1, 1, 0, 1, 0, 1, col);
		g.pose().popMatrix();
		return true;
	}

	/**
	 * The mark, {@code size} square at (x, y): the frame in {@code structure}, the Axis in {@code selection}. Small
	 * draws use the optical frame. {@code snap} puts a settled mark on whole physical pixels.
	 */
	static void mark(GuiGraphicsExtractor g, float x, float y, float size, int structure, int selection, boolean snap) {
		float px = Ui.pixel(g);
		if (snap && px > 0) { x = Math.round(x / px) * px; y = Math.round(y / px) * px; size = Math.max(px, Math.round(size / px) * px); }
		Art frame = size / px <= OPTICAL_PX ? Art.FRAME_OPTICAL : Art.FRAME;
		draw(g, frame, x, y, size, size, structure);
		draw(g, Art.AXIS, x, y, size, size, selection);
	}

	/**
	 * Where the name's pen starts in the wordmark texture: the word (3448 font units with the -0.015 em tracking, 945.7 px
	 * at 192 px caps) is centred in 1024 px.
	 */
	private static final float WORD_ORIGIN = 39.13f;

	/** "Nocten" with its pen at {@code x} (as a text draw would start), capitals from {@code capTop}. */
	static boolean wordmarkAt(GuiGraphicsExtractor g, float x, float capTop, float cap, int argb) {
		float k = cap / WORD_CAP;
		return draw(g, Art.WORDMARK, x - WORD_ORIGIN * k, capTop - WORD_CAP_TOP * k, 1024 * k, 256 * k, argb);
	}

	/** Width in the current pose of the wordmark drawn with capitals {@code cap} tall. */
	static float wordmarkWidth(float cap) { return 1024 * cap / WORD_CAP; }

	/**
	 * "Nocten" centred on {@code cx} with its capitals from {@code capTop}, {@code cap} tall. False if the texture is
	 * unavailable (the caller then sets the name in the title face).
	 */
	static boolean wordmark(GuiGraphicsExtractor g, float cx, float capTop, float cap, int argb) {
		float k = cap / WORD_CAP;
		return draw(g, Art.WORDMARK, cx - 512 * k, capTop - WORD_CAP_TOP * k, 1024 * k, 256 * k, argb);
	}
}
