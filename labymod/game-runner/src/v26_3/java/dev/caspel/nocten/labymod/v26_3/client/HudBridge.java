package dev.caspel.nocten.labymod.v26_3.client;

import net.minecraft.resources.Identifier;

/**
 * LabyMod / Minecraft 26.3 counterpart of the Fabric build's {@code HudBridge}: the same plain-Minecraft helpers.
 * Fabric's HUD-registry calls (register, hideVanillaHotbar, liftStatusRows, effectsWrapper) are done by the
 * LabyMod mixins in {@code dev.caspel.nocten.labymod.v26_3.mixins.MixinHud} instead.
 */
public final class HudBridge {
	private HudBridge() {}

	/** Walks styled text runs. */
	static void visitStyled(net.minecraft.network.chat.Component c, net.minecraft.network.chat.FormattedText.StyledContentConsumer<net.minecraft.util.Unit> sink) {
		c.visit(sink, net.minecraft.network.chat.Style.EMPTY);
	}

	static void show(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.Screen screen) {
		mc.setScreenAndShow(screen);
	}

	static void blit(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
		g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
	}

	static void blit(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h, int argb) {
		g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h, argb);
	}

	static void press(net.minecraft.client.gui.components.AbstractButton b) {
		b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
	}

	/** Tinted blit of a GPU texture view (the sharp world copy), x0/y0/x1/y1 in the current pose. */
	static void blitView(net.minecraft.client.gui.GuiGraphicsExtractor g, com.mojang.renderpearl.api.textures.GpuTextureView view,
			com.mojang.renderpearl.api.textures.GpuSampler sampler, int x0, int y0, int x1, int y1, float u0, float u1, float v0, float v1, int argb) {
		((dev.caspel.nocten.labymod.v26_3.mixins.GuiBlitInvoker) g).nocten$innerBlit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, view, sampler, x0, y0, x1, y1, u0, u1, v0, v1, argb);
	}

	static net.minecraft.client.gui.components.AbstractWidget entry(int x, int y, int w, int h, Runnable action) {
		return new net.minecraft.client.gui.components.AbstractButton(x, y, w, h, net.minecraft.network.chat.Component.literal("Nocten")) {
			@Override public void onPress(net.minecraft.client.input.InputWithModifiers input) { action.run(); }
			@Override protected void extractContents(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
				Entry.draw(g, getX(), getY(), getWidth(), getHeight(), isHovered() || isFocused());
			}
			@Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput out) { defaultButtonNarrationText(out); }
		};
	}

	/** An interface sound (Fx). SimpleSoundInstance.forUI takes a Holder in 26.4 and a SoundEvent in 26.3. */
	static void uiSound(net.minecraft.client.Minecraft mc, net.minecraft.sounds.SoundEvent e, float pitch, float volume) {
		mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(e, pitch, volume));
	}

	/** Uploads the minimap picture (MapTerrain), as the Fabric 26.3 build does. */
	static void upload(com.mojang.blaze3d.platform.NativeImage image, com.mojang.renderpearl.api.textures.GpuTexture texture) {
		com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image);
	}

	// ---- the Nocten inventory (InventorySkin) ----
	/** The player in the inventory portal. 26.3: InventoryScreen's helper, which takes the pointer explicitly. */
	static void playerModel(net.minecraft.client.gui.GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float size,
			net.minecraft.world.entity.LivingEntity e, int mouseX, int mouseY) {
		net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, Math.round(size), 0.0625f, mouseX, mouseY, e);
	}

	/** A quick-craft entry as a Slot (26.3 keeps Slots there). */
	static net.minecraft.world.inventory.Slot slotOf(Object o) {
		return o instanceof net.minecraft.world.inventory.Slot s ? s : null;
	}

	/** Draws a vanilla widget (the creative search box). */
	static void widget(net.minecraft.client.gui.components.AbstractWidget w, net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY) {
		w.extractRenderState(g, mouseX, mouseY, 0);
	}
}
