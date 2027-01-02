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

	/**
	 * The vanilla parts Nocten draws itself. Each replacement hands back to the game's own drawing when the Nocten part
	 * failed repeatedly this session (Guard, VanillaHud), and the contextual bar stays vanilla, lifted, while it shows a
	 * jump charge or the locator bar (Nocten draws neither).
	 */
	static void hideVanillaHotbar() {
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, prev -> (g, d) -> { if (VanillaHud.hotbar()) prev.extractRenderState(g, d); });
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, prev -> (g, d) -> { if (contextBar(g)) { prev.extractRenderState(g, d); g.pose().popMatrix(); } });
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR_FOREGROUND, prev -> (g, d) -> { if (contextBar(g)) { prev.extractRenderState(g, d); g.pose().popMatrix(); } });
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, prev -> (g, d) -> { if (VanillaHud.hotbar()) prev.extractRenderState(g, d); });
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, prev -> (g, d) -> { if (VanillaHud.heldItemName()) prev.extractRenderState(g, d); });
		// The design shows no crosshair under menus (ui/02, ui/07, ui/08).
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, prev -> (g, d) -> {
			if (net.minecraft.client.Minecraft.getInstance().gui.screen() == null) prev.extractRenderState(g, d);
		});
	}

	/**
	 * The contextual bar's two layers: drawn (true, with a pose pushed that the caller pops) as the game draws them with
	 * its own hotbar, or lifted while they carry a jump charge or the locator bar; otherwise not at all.
	 */
	private static boolean contextBar(net.minecraft.client.gui.GuiGraphicsExtractor g) {
		boolean vanilla = VanillaHud.hotbar();
		if (!vanilla && !VanillaHud.contextBar()) return false;
		g.pose().pushMatrix();
		g.pose().translate(0f, VanillaHud.contextLift(g.guiHeight()));
		return true;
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
			HudElementRegistry.replaceElement(id, prev -> (g, d) -> { if (VanillaHud.statusRows()) prev.extractRenderState(g, d); });
		for (Identifier id : new Identifier[] {VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH}) {
			HudElementRegistry.replaceElement(id, prev -> (g, d) -> {
				g.pose().pushMatrix();
				g.pose().translate(0f, VanillaHud.lift(g.guiHeight()));
				prev.extractRenderState(g, d);
				g.pose().popMatrix();
			});
		}
	}

	static void show(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.Screen screen) {
		mc.setScreenAndShow(screen);
	}

	static void favicon(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier texture, int size, int tint) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0f, 0f, size, size, 64, 64, 64, 64, tint);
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
			if (VanillaHud.effects()) prev.extractRenderState(g, d);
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

	/** Uploads one mip level of a texture (BrandArt). 26.3: CommandEncoder.writeToTexture(texture, image, mip, layer, x, y). */
	static void uploadMip(com.mojang.blaze3d.platform.NativeImage image, com.mojang.renderpearl.api.textures.GpuTexture texture, int mip) {
		com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image, mip, 0, 0, 0);
	}

	// ---- the Nocten inventory (InventorySkin) ----
	private static java.lang.reflect.Method stateMaker;

	/** Vanilla's own render state for the portal model (its fix-ups for scale and shadows are private, so call it). */
	private static net.minecraft.client.renderer.entity.state.EntityRenderState portalState(net.minecraft.world.entity.LivingEntity e) {
		try {
			if (stateMaker == null) {
				stateMaker = net.minecraft.client.gui.screens.inventory.InventoryScreen.class.getDeclaredMethod("extractRenderState", net.minecraft.world.entity.LivingEntity.class);
				stateMaker.setAccessible(true);
			}
			return (net.minecraft.client.renderer.entity.state.EntityRenderState) stateMaker.invoke(null, e);
		} catch (ReflectiveOperationException ex) {
			throw new IllegalStateException("the inventory portal state", ex);
		}
	}

	/**
	 * The player in the inventory portal, posed by Nocten (ModelPose): body yaw (the drag), head yaw and pitch, all in
	 * degrees. This is vanilla's follow-the-pointer renderer with the angles supplied instead of read from the pointer.
	 */
	static void playerModel(net.minecraft.client.gui.GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float size,
			net.minecraft.world.entity.LivingEntity e, float body, float head, float pitch) {
		var st = portalState(e);
		var camera = new org.joml.Quaternionf().rotateX(pitch * 0.017453292f);
		var rotation = new org.joml.Quaternionf().rotateZ((float) Math.PI).mul(camera);
		if (st instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState l) {
			l.bodyRot = 180.0f + body + head * 0.35f;
			l.yRot = head * 0.65f;
			l.xRot = l.pose == net.minecraft.world.entity.Pose.FALL_FLYING ? 0.0f : -pitch;
		}
		g.entity(st, size, new org.joml.Vector3f(0.0f, st.boundingBoxHeight / 2.0f + 0.0625f, 0.0f), rotation, camera, x0, y0, x1, y1);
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
