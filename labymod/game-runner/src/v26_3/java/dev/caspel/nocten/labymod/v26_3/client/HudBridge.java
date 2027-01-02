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

	static void favicon(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier texture, int size, int tint) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0f, 0f, size, size, 64, 64, 64, 64, tint);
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
