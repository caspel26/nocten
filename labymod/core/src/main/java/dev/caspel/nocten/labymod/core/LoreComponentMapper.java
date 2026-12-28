package dev.caspel.nocten.labymod.core;

import dev.caspel.nocten.core.LoreModel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.labymod.api.client.component.Component;
import net.labymod.api.client.component.TextComponent;
import net.labymod.api.client.component.flattener.ComponentFlattener;
import net.labymod.api.client.component.flattener.FlattenerListener;
import net.labymod.api.client.component.format.Style;
import net.labymod.api.client.component.format.TextColor;
import net.labymod.api.client.component.format.TextDecoration;
import net.labymod.api.client.world.item.ItemStack;

/**
 * Converts between LabyMod 4 {@link ItemStack}/{@link Component} instances and pure-Java
 * {@link LoreModel} snapshots.
 */
public final class LoreComponentMapper {

  private static final int DEFAULT_TEXT_RGB = 0xFFFFFF;

  private LoreComponentMapper() {
  }

  public static LoreModel fromItemStack(ItemStack stack) {
    if (stack == null || stack.isAir() || stack.getSize() <= 0) {
      return null;
    }

    List<Component> tooltipLines = safeTooltipLines(stack);
    Component nameComponent = !tooltipLines.isEmpty()
        ? tooltipLines.get(0)
        : stack.getDisplayName();

    LoreModel.Segment name = flattenToPrimarySegment(nameComponent);
    if (name.text().isBlank()) {
      String idFallback = stack.getIdentifier() != null
          ? stack.getIdentifier().getPath().replace('_', ' ')
          : "Item";
      name = new LoreModel.Segment(idFallback, DEFAULT_TEXT_RGB, false, false);
    }

    List<LoreModel.Line> lines = new ArrayList<>();
    for (int i = 1; i < tooltipLines.size(); i++) {
      lines.add(flattenToLine(tooltipLines.get(i)));
    }
    return new LoreModel(name, lines);
  }

  public static Component toComponent(LoreModel.Segment segment, int backgroundRgb) {
    int lifted = LoreModel.lift(segment.color(), backgroundRgb);
    TextComponent component = Component.text(segment.text(), TextColor.color(lifted));
    if (segment.bold()) {
      component.decorate(TextDecoration.BOLD);
    }
    if (segment.italic()) {
      component.decorate(TextDecoration.ITALIC);
    }
    return component;
  }

  public static Component toComponent(LoreModel.Line line, int backgroundRgb) {
    Component result = Component.empty();
    for (LoreModel.Segment segment : line.segments()) {
      result.append(toComponent(segment, backgroundRgb));
    }
    return result;
  }

  private static List<Component> safeTooltipLines(ItemStack stack) {
    try {
      List<Component> lines = stack.getTooltipLines(false);
      return lines != null ? lines : List.of();
    } catch (RuntimeException ignored) {
      return List.of();
    }
  }

  private static LoreModel.Segment flattenToPrimarySegment(Component component) {
    if (component == null) {
      return new LoreModel.Segment("", DEFAULT_TEXT_RGB, false, false);
    }
    LoreModel.Line line = flattenToLine(component);
    if (line.segments().isEmpty()) {
      return new LoreModel.Segment("", DEFAULT_TEXT_RGB, false, false);
    }
    StringBuilder text = new StringBuilder();
    LoreModel.Segment firstNonBlank = line.segments().get(0);
    boolean pickedStyle = false;
    for (LoreModel.Segment segment : line.segments()) {
      text.append(segment.text());
      if (!pickedStyle && !segment.text().isBlank()) {
        firstNonBlank = segment;
        pickedStyle = true;
      }
    }
    return new LoreModel.Segment(
        text.toString(),
        firstNonBlank.color(),
        firstNonBlank.bold(),
        firstNonBlank.italic()
    );
  }

  private static LoreModel.Line flattenToLine(Component component) {
    if (component == null) {
      return new LoreModel.Line(List.of());
    }
    List<LoreModel.Segment> segments = new ArrayList<>();
    Deque<ResolvedStyle> stack = new ArrayDeque<>();
    stack.push(new ResolvedStyle(DEFAULT_TEXT_RGB, false, false));

    ComponentFlattener.BASIC.flatten(component, new FlattenerListener() {
      @Override
      public void push(Component part) {
        ResolvedStyle parent = stack.peek();
        Style style = part.style();
        int color = parent.color();
        boolean bold = parent.bold();
        boolean italic = parent.italic();
        if (style != null) {
          TextColor textColor = style.getColor();
          if (textColor != null) {
            color = textColor.getValue() & 0xFFFFFF;
          }
          if (style.isDecorationSet(TextDecoration.BOLD)) {
            bold = style.hasDecoration(TextDecoration.BOLD);
          }
          if (style.isDecorationSet(TextDecoration.ITALIC)) {
            italic = style.hasDecoration(TextDecoration.ITALIC);
          }
        }
        stack.push(new ResolvedStyle(color, bold, italic));
      }

      @Override
      public void component(String text) {
        if (text == null || text.isEmpty()) {
          return;
        }
        ResolvedStyle current = stack.peek();
        if (!segments.isEmpty()) {
          LoreModel.Segment prev = segments.get(segments.size() - 1);
          if (prev.color() == current.color()
              && prev.bold() == current.bold()
              && prev.italic() == current.italic()) {
            segments.set(
                segments.size() - 1,
                new LoreModel.Segment(
                    prev.text() + text,
                    prev.color(),
                    prev.bold(),
                    prev.italic()
                )
            );
            return;
          }
        }
        segments.add(new LoreModel.Segment(text, current.color(), current.bold(), current.italic()));
      }

      @Override
      public void pop(Component part) {
        if (stack.size() > 1) {
          stack.pop();
        }
      }
    });

    return new LoreModel.Line(segments);
  }

  private record ResolvedStyle(int color, boolean bold, boolean italic) {
  }
}
