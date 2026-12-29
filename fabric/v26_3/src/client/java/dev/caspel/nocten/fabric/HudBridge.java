package dev.caspel.nocten.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;


/** Minecraft 26.3: HUD callbacks also receive a DeltaTracker. */
public final class HudBridge {
	static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("nocten", "hud"), (g, delta) -> NoctenHud.extract(g));
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath("nocten", "backdrop"), (g, d) -> Backdrop.hud(g));
	}

	static void hideVanillaHotbar() {
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, prev -> (g, d) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, prev -> (g, d) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, prev -> (g, d) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, prev -> (g, d) -> {});
		// The design shows no crosshair under menus (ui/02, ui/07, ui/08).
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, prev -> (g, d) -> {
			if (net.minecraft.client.Minecraft.getInstance().gui.screen() == null) prev.extractRenderState(g, d);
		});
	}

	/** Walks styled text runs. Renamed to visitUnbounded in 26.4. */
	static void visitStyled(net.minecraft.network.chat.Component c, net.minecraft.network.chat.FormattedText.StyledContentConsumer<net.minecraft.util.Unit> sink) {
		c.visit(sink, net.minecraft.network.chat.Style.EMPTY);
	}

	/**
	 * Hearts, armour and food are drawn by Nocten (StatusRows), so the vanilla rows are removed. Air bubbles and a
	 * ridden animal's health stay vanilla, moved up to the design's row height.
	 */
	static void liftStatusRows() {
		for (Identifier id : new Identifier[] {VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR})
			HudElementRegistry.replaceElement(id, prev -> (g, d) -> {});
		for (Identifier id : new Identifier[] {VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH}) {
			HudElementRegistry.replaceElement(id, prev -> (g, d) -> {
				g.pose().pushMatrix();
				g.pose().translate(0f, NoctenHud.statusLift(g.guiHeight()));
				prev.extractRenderState(g, d);
				g.pose().popMatrix();
			});
		}
	}

	static void show(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.Screen screen) {
		mc.setScreenAndShow(screen);
	}

	/** Sprite blit: the pipeline type differs between 26.3 (RenderPipeline) and 26.4 (GuiPipeline). */
	static void blit(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
		g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
	}

	/** Tinted sprite blit (ARGB) used by the Nocten screens. */
	static void blit(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h, int argb) {
		g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h, argb);
	}

	/** Keeps vanilla mob effect icons when the Nocten effects module is off. */
	static void effectsWrapper() {
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, prev -> (g, d) -> {
			if (!dev.caspel.nocten.fabric.NoctenState.settings().active().features().effects()) prev.extractRenderState(g, d);
		});
	}

	/** Runs a vanilla button's action as if Enter was pressed on it. KeyEvent gained a field in 26.4. */
	static void press(net.minecraft.client.gui.components.AbstractButton b) {
		b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
	}

	/** The branded "Nocten" entry on the title screen. The widget render signature differs per version. */
	static net.minecraft.client.gui.components.AbstractWidget entry(int x, int y, int w, int h, Runnable action) {
		return new net.minecraft.client.gui.components.AbstractButton(x, y, w, h, net.minecraft.network.chat.Component.literal("Nocten")) {
			@Override public void onPress(net.minecraft.client.input.InputWithModifiers input) { action.run(); }
			@Override protected void extractContents(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
				Entry.draw(g, getX(), getY(), getWidth(), getHeight(), isHovered() || isFocused());
			}
			@Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput out) { defaultButtonNarrationText(out); }
		};
	}

	/** Tinted blit of a GPU texture view (the sharp world copy), x0/y0/x1/y1 in the current pose. */
	static void blitView(net.minecraft.client.gui.GuiGraphicsExtractor g, com.mojang.renderpearl.api.textures.GpuTextureView view,
			com.mojang.renderpearl.api.textures.GpuSampler sampler, int x0, int y0, int x1, int y1, float u0, float u1, float v0, float v1, int argb) {
		((dev.caspel.nocten.fabric.mixin.GuiBlitInvoker) g).nocten$innerBlit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, view, sampler, x0, y0, x1, y1, u0, u1, v0, v1, argb);
	}

	/** An interface sound (Fx). SimpleSoundInstance.forUI takes a Holder in 26.4 and a SoundEvent in 26.3. */
	static void uiSound(net.minecraft.client.Minecraft mc, net.minecraft.sounds.SoundEvent e, float pitch, float volume) {
		mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(e, pitch, volume));
	}

	/**
	 * Uploads the minimap picture (MapTerrain). 26.4 writes a NativeImage through NativeImage.writeToGpuTexture; 26.3
	 * through CommandEncoder.writeToTexture.
	 */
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
