package dev.caspel.nocten.labymod.core.hud;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.SlotSwitchController;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.labymod.core.NoctenAddon;
import dev.caspel.nocten.labymod.core.NoctenHotbarState;
import net.labymod.api.client.gui.hud.hudwidget.HudWidgetConfig;
import net.labymod.api.client.gui.hud.hudwidget.SimpleHudWidget;
import net.labymod.api.client.gui.hud.position.HudSize;
import net.labymod.api.client.gui.icon.Icon;
import net.labymod.api.client.gui.screen.ScreenContext;
import net.labymod.api.client.gui.screen.state.RoundedData;
import net.labymod.api.client.gui.screen.state.ScreenCanvas;
import net.labymod.api.client.resources.ResourceLocation;
import net.labymod.api.client.world.item.ItemStack;
import net.labymod.api.util.time.TimeUtil;

/**
 * Renders Nocten's curved hotbar thread, nine hotbar slots, and spring-animated selection diamond.
 */
public final class NoctenHotbarHudWidget extends SimpleHudWidget<HudWidgetConfig> {

  private static final int REFERENCE_HEIGHT = 360;
  private static final float SLOT_PITCH_PX = 20.0F;
  private static final float GU_TO_PX = SLOT_PITCH_PX / HotbarLayout.PITCH;
  private static final float THREAD_HALF_WIDTH = 108.0F;
  private static final float WIDGET_WIDTH = 224.0F;
  private static final float CENTER_X = WIDGET_WIDTH * 0.5F;
  private static final float BASE_PADDING_TOP = 24.0F;
  private static final float BASE_PADDING_BOTTOM = 12.0F;
  private static final float DIAMOND_RADIUS = 11.0F;
  private static final float BUMP_HALF_WIDTH = 12.0F;
  private static final float BUMP_HEIGHT = 6.0F;

  private final NoctenAddon addon;

  public NoctenHotbarHudWidget(NoctenAddon addon) {
    super("nocten_hotbar", HudWidgetConfig.class);
    this.addon = addon;
    this.bindCategory(addon.widgetCategory());
    this.setIcon(Icon.svg(ResourceLocation.create("nocten", "textures/hud/hotbar.svg")));
  }

  @Override
  public void render(
      RenderPhase renderPhase,
      ScreenContext screenContext,
      boolean isEditorContext,
      HudSize size
  ) {
    double curvature = this.addon.configuration().curvature().get();
    HotbarLayout layout = new HotbarLayout(REFERENCE_HEIGHT, curvature);
    float maxCurveRise = (float) ((layout.base(0) - layout.base(THREAD_HALF_WIDTH / GU_TO_PX))
        * GU_TO_PX);
    float baselineY = BASE_PADDING_TOP + maxCurveRise;
    float widgetHeight = baselineY + BASE_PADDING_BOTTOM;

    size.setWidth(WIDGET_WIDTH);
    size.setHeight(widgetHeight);

    if (!renderPhase.canRender()) {
      return;
    }

    NoctenHotbarState state = this.addon.hotbarState();
    if (!isEditorContext) {
      state.syncFromPlayer(TimeUtil.getMillis());
      state.stepFrame();
    }

    SlotSwitchController controller = state.controller();
    float nodeX = isEditorContext ? 0.0F : (float) (controller.nodeX() * GU_TO_PX);
    float targetX = isEditorContext ? 0.0F : (float) (controller.nodeTargetX() * GU_TO_PX);
    double arrivalOpacity = isEditorContext ? 0.0 : controller.arrivalSeatOpacity();
    int selectedSlot = isEditorContext ? 5 : controller.selectedSlot();

    Themes.Colors colors = Themes.DEFAULT.colors();
    ScreenCanvas canvas = screenContext.canvas();

    this.renderThread(canvas, layout, baselineY, nodeX, colors);
    this.renderSlots(canvas, layout, baselineY, state, selectedSlot, isEditorContext, colors);

    if (arrivalOpacity > 0.0) {
      float seatY = this.slotCenterY(layout, baselineY, targetX);
      this.renderDiamond(
          canvas,
          CENTER_X + targetX,
          seatY,
          DIAMOND_RADIUS - 1.5F,
          argb(colors.structure(), (float) (arrivalOpacity * 0.75)),
          argb(colors.shadow(), (float) (arrivalOpacity * 0.45)),
          1.0F
      );
    }

    float nodeY = this.slotCenterY(layout, baselineY, nodeX);
    this.renderDiamond(
        canvas,
        CENTER_X + nodeX,
        nodeY,
        DIAMOND_RADIUS,
        argb(colors.selection(), 0.96F),
        argb(colors.accent(), 0.55F),
        1.4F
    );
  }

  @Override
  public boolean isVisibleInGame() {
    // Where the full Nocten client runs (26.3), it already draws the hotbar in place of vanilla's.
    return this.addon.runtime() == null
        && Boolean.TRUE.equals(this.addon.configuration().enabled().get())
        && this.labyAPI.minecraft().getClientPlayer() != null;
  }

  private void renderThread(
      ScreenCanvas canvas,
      HotbarLayout layout,
      float baselineY,
      float nodeX,
      Themes.Colors colors
  ) {
    float step = 2.0F;
    float prevX = -THREAD_HALF_WIDTH;
    float prevY = this.threadY(layout, baselineY, prevX, nodeX);

    for (float x = -THREAD_HALF_WIDTH + step; x <= THREAD_HALF_WIDTH; x += step) {
      float y = this.threadY(layout, baselineY, x, nodeX);
      float midX = (prevX + x) * 0.5F;
      float edgeFade = Math.clamp((THREAD_HALF_WIDTH - Math.abs(midX)) / 24.0F, 0.0F, 1.0F);
      float distToNode = Math.abs(midX - nodeX);
      boolean underNode = distToNode < BUMP_HALF_WIDTH;

      int shadowArgb = argb(colors.shadow(), 0.65F * edgeFade);
      int lineRgb = underNode ? colors.selection() : colors.structure();
      float lineAlpha = (underNode ? 0.95F : 0.72F) * edgeFade;
      float thickness = underNode ? 1.6F : 1.15F;

      canvas.submitLine(
          CENTER_X + prevX,
          prevY + 1.0F,
          CENTER_X + x,
          y + 1.0F,
          thickness + 0.8F,
          shadowArgb
      );
      canvas.submitLine(
          CENTER_X + prevX,
          prevY,
          CENTER_X + x,
          y,
          thickness,
          argb(lineRgb, lineAlpha)
      );

      prevX = x;
      prevY = y;
    }
  }

  private void renderSlots(
      ScreenCanvas canvas,
      HotbarLayout layout,
      float baselineY,
      NoctenHotbarState state,
      int selectedSlot,
      boolean isEditorContext,
      Themes.Colors colors
  ) {
    for (int slot = 1; slot <= HotbarLayout.SLOT_COUNT; slot++) {
      float sx = (float) (HotbarLayout.nominalX(slot) * GU_TO_PX);
      float cx = CENTER_X + sx;
      float cy = this.slotCenterY(layout, baselineY, sx);
      boolean selected = slot == selectedSlot;

      float boxSize = 18.0F;
      float boxX = cx - boxSize * 0.5F;
      float boxY = cy - boxSize * 0.5F;
      int fillArgb = argb(selected ? colors.deep() : colors.background(), selected ? 0.72F : 0.52F);
      int borderArgb = argb(selected ? colors.accent() : colors.structure(), selected ? 0.55F : 0.22F);

      RoundedData rounded = RoundedData.builder()
          .setRadius(3.0F)
          .setBorderThickness(0.75F)
          .setBorderColor(borderArgb)
          .build();
      canvas.submitRelativeRoundedRect(boxX, boxY, boxSize, boxSize, fillArgb, rounded);

      if (isEditorContext) {
        float pipSize = selected ? 6.0F : 4.0F;
        int pipColor = argb(selected ? colors.selection() : colors.structure(), selected ? 0.9F : 0.5F);
        canvas.submitRelativeRect(
            cx - pipSize * 0.5F,
            cy - pipSize * 0.5F,
            pipSize,
            pipSize,
            pipColor
        );
      } else {
        ItemStack stack = state.slotStack(slot);
        if (stack != null && !stack.isAir() && stack.getSize() > 0) {
          canvas.submitItem(stack, Math.round(cx - 8.0F), Math.round(cy - 8.0F), true);
        }
      }
    }
  }

  private void renderDiamond(
      ScreenCanvas canvas,
      float cx,
      float cy,
      float radius,
      int strokeArgb,
      int glowArgb,
      float thickness
  ) {
    float topX = cx;
    float topY = cy - radius;
    float rightX = cx + radius;
    float rightY = cy;
    float bottomX = cx;
    float bottomY = cy + radius;
    float leftX = cx - radius;
    float leftY = cy;

    float glowThickness = thickness + 1.4F;
    canvas.submitLine(topX, topY, rightX, rightY, glowThickness, glowArgb);
    canvas.submitLine(rightX, rightY, bottomX, bottomY, glowThickness, glowArgb);
    canvas.submitLine(bottomX, bottomY, leftX, leftY, glowThickness, glowArgb);
    canvas.submitLine(leftX, leftY, topX, topY, glowThickness, glowArgb);

    canvas.submitLine(topX, topY, rightX, rightY, thickness, strokeArgb);
    canvas.submitLine(rightX, rightY, bottomX, bottomY, thickness, strokeArgb);
    canvas.submitLine(bottomX, bottomY, leftX, leftY, thickness, strokeArgb);
    canvas.submitLine(leftX, leftY, topX, topY, thickness, strokeArgb);
  }

  private float curveY(HotbarLayout layout, float baselineY, float localX) {
    double guX = localX / GU_TO_PX;
    double deltaGu = layout.base(0) - layout.base(guX);
    return baselineY - (float) (deltaGu * GU_TO_PX);
  }

  private float threadY(HotbarLayout layout, float baselineY, float localX, float nodeX) {
    float base = this.curveY(layout, baselineY, localX);
    float dist = Math.abs(localX - nodeX);
    float bump = dist < BUMP_HALF_WIDTH ? BUMP_HEIGHT * (1.0F - dist / BUMP_HALF_WIDTH) : 0.0F;
    return base - bump;
  }

  private float slotCenterY(HotbarLayout layout, float baselineY, float localX) {
    // HotbarLayout.slotY sits 14.5 gu above the thread baseline.
    return this.curveY(layout, baselineY, localX) - (float) (14.5 * GU_TO_PX);
  }

  private static int argb(int rgb, float alpha) {
    int a = Math.clamp(Math.round(alpha * 255.0F), 0, 255);
    return (a << 24) | (rgb & 0xFFFFFF);
  }
}
