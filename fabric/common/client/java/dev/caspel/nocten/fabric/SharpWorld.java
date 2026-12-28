package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A blur that covers only part of the screen (ui/02-pause.png: the rail side is blurred, the world on the right stays
 * sharp). Vanilla can only blur the whole frame once. So when a screen asks for it, the finished world frame is copied
 * just before the GUI draws (GameRendererMixin), vanilla blurs the whole frame as usual, and the sharp copy is laid
 * back over the right side in thin vertical strips whose opacity ramps from 0 to 1, which makes the blur fade out.
 * Costs one full-screen texture copy per frame, only while such a screen is open.
 */
public final class SharpWorld {
	private static TextureTarget copy;
	private static boolean wanted, ready;

	private SharpWorld() {}

	/** Render thread, before the GUI renders: copy the world if this frame's GUI asked for it. */
	public static void capture() {
		if (!wanted) { ready = false; return; }
		wanted = false;
		try {
			RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			if (main.getColorTexture() == null) return;
			if (copy == null || copy.width != main.width || copy.height != main.height) {
				if (copy != null) copy.destroyBuffers();
				copy = new TextureTarget("nocten_sharp_world", main.width, main.height, main.getColorTexture().getFormat(), null);
			}
			copy.copyColorFrom(main);
			ready = true;
		} catch (RuntimeException e) {
			// Unsupported backend or format: fall back to the full vanilla blur.
			ready = false;
		}
	}

	/**
	 * Draws the sharp world from {@code fadeStart} (fully blurred) to {@code fadeEnd} (fully sharp) and beyond, in GUI
	 * units. Must run right after the blur (Backdrop). Returns false when no copy is available (the blur stays full).
	 */
	static boolean draw(GuiGraphicsExtractor g, float fadeStart, float fadeEnd) {
		wanted = true;
		if (!ready || copy == null || copy.getColorTextureView() == null) return false;
		Minecraft mc = Minecraft.getInstance();
		int scale = mc.getWindow().getGuiScale();
		int pw = copy.width, ph = copy.height;
		int x0 = Math.max(0, Math.round(fadeStart * scale)), x1 = Math.min(pw, Math.round(fadeEnd * scale));
		var view = copy.getColorTextureView();
		var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		g.pose().pushMatrix();
		g.pose().scale(1f / scale, 1f / scale);
		int strip = Math.max(2, scale);
		for (int x = x0; x < x1; x += strip) {
			int xe = Math.min(x1, x + strip);
			float t = (x + strip / 2f - x0) / Math.max(1f, x1 - x0);
			t = t * t * (3 - 2 * t);
			int a = Math.round(t * 255);
			if (a > 0) HudBridge.blitView(g, view, sampler, x, 0, xe, ph, x / (float) pw, xe / (float) pw, 1, 0, (a << 24) | 0xFFFFFF);
		}
		if (x1 < pw) HudBridge.blitView(g, view, sampler, x1, 0, pw, ph, x1 / (float) pw, 1, 1, 0, 0xFFFFFFFF);
		g.pose().popMatrix();
		return true;
	}

	/**
	 * Frosted panels on a sharp world (ui/09): the whole frame was blurred, and the sharp copy is laid back everywhere
	 * except inside {@code frosted} ({x, y, w, h} in GUI units), so only the panels show blurred world behind their tint.
	 */
	static boolean drawExcept(GuiGraphicsExtractor g, java.util.List<float[]> frosted) {
		wanted = true;
		if (!ready || copy == null || copy.getColorTextureView() == null) return false;
		int scale = Minecraft.getInstance().getWindow().getGuiScale();
		int pw = copy.width, ph = copy.height;
		java.util.List<int[]> rs = new java.util.ArrayList<>();
		java.util.TreeSet<Integer> ys = new java.util.TreeSet<>(java.util.List.of(0, ph));
		for (float[] f : frosted) {
			int x0 = Math.clamp(Math.round(f[0] * scale), 0, pw), y0 = Math.clamp(Math.round(f[1] * scale), 0, ph);
			int x1 = Math.clamp(Math.round((f[0] + f[2]) * scale), 0, pw), y1 = Math.clamp(Math.round((f[1] + f[3]) * scale), 0, ph);
			if (x1 <= x0 || y1 <= y0) continue;
			rs.add(new int[] {x0, y0, x1, y1});
			ys.add(y0);
			ys.add(y1);
		}
		var view = copy.getColorTextureView();
		var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		g.pose().pushMatrix();
		g.pose().scale(1f / scale, 1f / scale);
		Integer prev = null;
		for (int y : ys) {
			if (prev != null && y > prev) {
				int y0 = prev, y1 = y;
				java.util.List<int[]> cut = new java.util.ArrayList<>();
				for (int[] r : rs) if (r[1] < y1 && r[3] > y0) cut.add(new int[] {r[0], r[2]});
				cut.sort((a, b) -> Integer.compare(a[0], b[0]));
				int x = 0;
				for (int[] c : cut) {
					if (c[0] > x) HudBridge.blitView(g, view, sampler, x, y0, c[0], y1, x / (float) pw, c[0] / (float) pw, 1 - y0 / (float) ph, 1 - y1 / (float) ph, 0xFFFFFFFF);
					x = Math.max(x, c[1]);
				}
				if (x < pw) HudBridge.blitView(g, view, sampler, x, y0, pw, y1, x / (float) pw, 1, 1 - y0 / (float) ph, 1 - y1 / (float) ph, 0xFFFFFFFF);
			}
			prev = y;
		}
		g.pose().popMatrix();
		return true;
	}
}
