package dev.caspel.nocten.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;


/** Minecraft 26.4.x: HUD callbacks receive only the GuiGraphicsExtractor. */
public final class HudBridge {
	static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("nocten", "hud"), NoctenHud::extract);
	}

	static void hideVanillaHotbar() {
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, prev -> (g) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, prev -> (g) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, prev -> (g) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, prev -> (g) -> {});
	}

	/** Walks styled text runs. Renamed to visitUnbounded in 26.4. */
	static void visitStyled(net.minecraft.network.chat.Component c, net.minecraft.network.chat.FormattedText.StyledContentConsumer<net.minecraft.util.Unit> sink) {
		c.visitUnbounded(sink, net.minecraft.network.chat.Style.EMPTY);
	}

	/** Moves vanilla health, armor, food and air rows up to the design's row height, keeping vanilla behaviour. */
	static void liftStatusRows() {
		for (Identifier id : new Identifier[] {VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
				VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH}) {
			HudElementRegistry.replaceElement(id, prev -> (g) -> {
				g.pose().pushMatrix();
				g.pose().translate(0f, NoctenHud.statusLift(g.guiHeight()));
				prev.extractRenderState(g);
				g.pose().popMatrix();
			});
		}
	}

	static void show(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.Screen screen) {
		mc.setScreenAndShow(screen);
	}

	/** Sprite blit: the pipeline type differs between 26.3 (RenderPipeline) and 26.4 (GuiPipeline). */
	static void blit(net.minecraft.client.gui.GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
		g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, sprite, x, y, w, h);
	}

	/** Keeps vanilla mob effect icons when the Nocten effects module is off. */
	static void effectsWrapper() {
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, prev -> (g) -> {
			if (!dev.caspel.nocten.fabric.NoctenState.settings().active().features().effects()) prev.extractRenderState(g);
		});
	}
}
