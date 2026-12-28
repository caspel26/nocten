package dev.caspel.nocten.labymod.core.hud;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.SlotSwitchController;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.labymod.core.LoreComponentMapper;
import dev.caspel.nocten.labymod.core.NoctenAddon;
import dev.caspel.nocten.labymod.core.NoctenHotbarState;
import java.util.ArrayList;
import java.util.List;
import net.labymod.api.client.component.Component;
import net.labymod.api.client.component.format.TextColor;
import net.labymod.api.client.component.format.TextDecoration;
import net.labymod.api.client.gfx.pipeline.renderer.text.TextRenderingOptions;
import net.labymod.api.client.gui.hud.hudwidget.HudWidgetConfig;
import net.labymod.api.client.gui.hud.hudwidget.SimpleHudWidget;
import net.labymod.api.client.gui.hud.position.HudSize;
import net.labymod.api.client.gui.icon.Icon;
import net.labymod.api.client.gui.screen.ScreenContext;
import net.labymod.api.client.gui.screen.state.RoundedData;
import net.labymod.api.client.gui.screen.state.ScreenCanvas;
import net.labymod.api.client.render.font.RenderableComponent;
import net.labymod.api.client.resources.ResourceLocation;
import net.labymod.api.util.time.TimeUtil;

/**
 * Renders Nocten's timed item-lore pennant card driven by {@link LoreModel} and
 * {@link SlotSwitchController}.
 */
public final class NoctenLoreHudWidget extends SimpleHudWidget<HudWidgetConfig> {

  private static final float PAD_X = 7.0F;
  private static final float PAD_Y = 5.0F;
  private static final float ACCENT_BAR_WIDTH = 2.0F;
  private static final float ROW_GAP = 1.5F;
  private static final float BLANK_ROW_HEIGHT = 4.0F;
  private static final float COLUMN_GAP = 10.0F;
  private static final float MIN_CARD_WIDTH = 96.0F;

  private final NoctenAddon addon;

  public NoctenLoreHudWidget(NoctenAddon addon) {
    super("nocten_lore", HudWidgetConfig.class);
    this.addon = addon;
    this.bindCategory(addon.widgetCategory());
    this.setIcon(Icon.svg(ResourceLocation.create("nocten", "textures/hud/lore.svg")));
  }

  @Override
  public void render(
      RenderPhase renderPhase,
      ScreenContext screenContext,
      boolean isEditorContext,
      HudSize size
  ) {
    LoreModel.Mode mode = this.addon.configuration().loreMode().get();
    Themes.Colors colors = Themes.DEFAULT.colors();
    ScreenCanvas canvas = screenContext.canvas();

    if (mode == LoreModel.Mode.DISABLED) {
      if (isEditorContext) {
        this.renderDisabledPlaceholder(renderPhase, canvas, size, colors);
      } else {
        size.setWidth(0.0F);
        size.setHeight(0.0F);
      }
      return;
    }

    long nowMs = TimeUtil.getMillis();
    NoctenHotbarState state = this.addon.hotbarState();
    boolean reducedMotion = Boolean.TRUE.equals(this.addon.configuration().reducedMotion().get());

    LoreModel item;
    LoreModel.Line changedLine = null;
    boolean linesReady;
    boolean nameOnly;
    int slot;
    float alpha;

    if (isEditorContext) {
      item = state.editorPreviewModel();
      linesReady = true;
      nameOnly = false;
      slot = 5;
      alpha = 1.0F;
    } else {
      state.syncFromPlayer(nowMs);
      SlotSwitchController controller = state.controller();
      item = controller.visibleItem(nowMs);
      if (item == null) {
        size.setWidth(0.0F);
        size.setHeight(0.0F);
        return;
      }
      changedLine = controller.changedLine(nowMs);
      linesReady = controller.linesReady(nowMs);
      nameOnly = controller.nameOnly();
      slot = controller.selectedSlot();
      alpha = state.loreFadeAlpha(nowMs, reducedMotion);
      if (alpha <= 0.02F) {
        size.setWidth(0.0F);
        size.setHeight(0.0F);
        return;
      }
    }

    LoreModel.View view = item.view(
        slot,
        mode,
        false,
        !isEditorContext && state.isAltHeld(),
        nameOnly,
        0
    );
    if (!view.visible()) {
      size.setWidth(0.0F);
      size.setHeight(0.0F);
      return;
    }

    int cardBgRgb = colors.deep();
    RenderableComponent nameRenderable = RenderableComponent.of(
        LoreComponentMapper.toComponent(view.name(), cardBgRgb)
    );

    List<PreparedRow> preparedRows = new ArrayList<>();
    float maxContentWidth = nameRenderable.getWidth();
    float bodyHeight = nameRenderable.getHeight();

    if (linesReady) {
      if (changedLine != null) {
        RenderableComponent changedRenderable = RenderableComponent.of(
            LoreComponentMapper.toComponent(changedLine, cardBgRgb)
        );
        preparedRows.add(new PreparedRow(changedRenderable, null, false));
        maxContentWidth = Math.max(maxContentWidth, changedRenderable.getWidth());
        bodyHeight += ROW_GAP + changedRenderable.getHeight();
      } else {
        for (LoreModel.Row row : view.rows()) {
          if (row.line().blank()) {
            preparedRows.add(new PreparedRow(null, null, true));
            bodyHeight += BLANK_ROW_HEIGHT;
          } else if (row.columns() && row.line().segments().size() == 2) {
            RenderableComponent left = RenderableComponent.of(
                LoreComponentMapper.toComponent(row.line().segments().get(0), cardBgRgb)
            );
            RenderableComponent right = RenderableComponent.of(
                LoreComponentMapper.toComponent(row.line().segments().get(1), cardBgRgb)
            );
            preparedRows.add(new PreparedRow(left, right, false));
            maxContentWidth = Math.max(
                maxContentWidth,
                left.getWidth() + COLUMN_GAP + right.getWidth()
            );
            bodyHeight += ROW_GAP + Math.max(left.getHeight(), right.getHeight());
          } else {
            RenderableComponent lineRenderable = RenderableComponent.of(
                LoreComponentMapper.toComponent(row.line(), cardBgRgb)
            );
            preparedRows.add(new PreparedRow(lineRenderable, null, false));
            maxContentWidth = Math.max(maxContentWidth, lineRenderable.getWidth());
            bodyHeight += ROW_GAP + lineRenderable.getHeight();
          }
        }
      }
    }

    RenderableComponent footerRenderable = null;
    if (linesReady && changedLine == null && !view.footer().isEmpty()) {
      Component footerComponent = Component.text(
          view.footer(),
          TextColor.color(LoreModel.lift(colors.structure(), cardBgRgb))
      ).decorate(TextDecoration.ITALIC);
      footerRenderable = RenderableComponent.of(footerComponent);
      maxContentWidth = Math.max(maxContentWidth, footerRenderable.getWidth());
      bodyHeight += ROW_GAP + 1.0F + footerRenderable.getHeight();
    }

    float contentWidth = Math.max(MIN_CARD_WIDTH - PAD_X * 2.0F, maxContentWidth);
    float cardWidth = contentWidth + PAD_X * 2.0F + ACCENT_BAR_WIDTH;
    float cardHeight = bodyHeight + PAD_Y * 2.0F;

    size.setWidth(cardWidth);
    size.setHeight(cardHeight);

    if (!renderPhase.canRender()) {
      return;
    }

    int cardFillArgb = argb(colors.deep(), 0.78F * alpha);
    int cardBorderArgb = argb(colors.structure(), 0.35F * alpha);
    RoundedData cardRounded = RoundedData.builder()
        .setRadius(4.0F)
        .setBorderThickness(0.8F)
        .setBorderColor(cardBorderArgb)
        .build();
    canvas.submitRelativeRoundedRect(0.0F, 0.0F, cardWidth, cardHeight, cardFillArgb, cardRounded);

    boolean barOnLeft = view.direction() == LoreModel.Direction.LEFT;
    float barX = barOnLeft ? 0.0F : (cardWidth - ACCENT_BAR_WIDTH);
    canvas.submitRelativeRect(
        barX,
        2.0F,
        ACCENT_BAR_WIDTH,
        Math.max(2.0F, cardHeight - 4.0F),
        argb(colors.structure(), 0.92F * alpha)
    );

    float textX = PAD_X + (barOnLeft ? ACCENT_BAR_WIDTH : 0.0F);
    float textRightX = textX + contentWidth;
    float y = PAD_Y;
    int textTint = argb(0xFFFFFF, alpha);

    canvas.submitRenderableComponent(
        nameRenderable,
        textX,
        y,
        textTint,
        TextRenderingOptions.SHADOW
    );
    y += nameRenderable.getHeight();

    for (PreparedRow row : preparedRows) {
      if (row.blank()) {
        y += BLANK_ROW_HEIGHT;
        continue;
      }
      y += ROW_GAP;
      if (row.right() != null) {
        canvas.submitRenderableComponent(
            row.left(),
            textX,
            y,
            textTint,
            TextRenderingOptions.SHADOW
        );
        canvas.submitRenderableComponent(
            row.right(),
            textRightX - row.right().getWidth(),
            y,
            textTint,
            TextRenderingOptions.SHADOW
        );
        y += Math.max(row.left().getHeight(), row.right().getHeight());
      } else {
        canvas.submitRenderableComponent(
            row.left(),
            textX,
            y,
            textTint,
            TextRenderingOptions.SHADOW
        );
        y += row.left().getHeight();
      }
    }

    if (footerRenderable != null) {
      y += ROW_GAP + 1.0F;
      canvas.submitRenderableComponent(
          footerRenderable,
          textX,
          y,
          textTint,
          TextRenderingOptions.SHADOW
      );
    }
  }

  private void renderDisabledPlaceholder(
      RenderPhase renderPhase,
      ScreenCanvas canvas,
      HudSize size,
      Themes.Colors colors
  ) {
    RenderableComponent label = RenderableComponent.of(
        Component.text(
            "Nocten Lore (Disabled)",
            TextColor.color(LoreModel.lift(colors.structure(), colors.deep()))
        )
    );
    float w = label.getWidth() + PAD_X * 2.0F;
    float h = label.getHeight() + PAD_Y * 2.0F;
    size.setWidth(w);
    size.setHeight(h);
    if (!renderPhase.canRender()) {
      return;
    }
    RoundedData rounded = RoundedData.builder()
        .setRadius(4.0F)
        .setBorderThickness(0.8F)
        .setBorderColor(argb(colors.structure(), 0.35F))
        .build();
    canvas.submitRelativeRoundedRect(0.0F, 0.0F, w, h, argb(colors.deep(), 0.65F), rounded);
    canvas.submitRenderableComponent(label, PAD_X, PAD_Y, -1, TextRenderingOptions.SHADOW);
  }

  @Override
  public boolean isVisibleInGame() {
    if (this.addon.runtime() != null
        || !Boolean.TRUE.equals(this.addon.configuration().enabled().get())) {
      return false;
    }
    if (this.addon.configuration().loreMode().get() == LoreModel.Mode.DISABLED) {
      return false;
    }
    return this.addon.hotbarState().hasVisibleLore(TimeUtil.getMillis());
  }

  private static int argb(int rgb, float alpha) {
    int a = Math.clamp(Math.round(alpha * 255.0F), 0, 255);
    return (a << 24) | (rgb & 0xFFFFFF);
  }

  private record PreparedRow(RenderableComponent left, RenderableComponent right, boolean blank) {
  }
}
