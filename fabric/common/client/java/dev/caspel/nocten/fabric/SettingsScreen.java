package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Keyboard-first settings list: Up/Down select, Left/Right change, Enter/Space toggle, Esc close.
 * The mouse works too: click a row to select it, click the value to step it. No cards, no borders.
 */
public final class SettingsScreen extends NoctenScreen {
	private record Row(String label, String help, Supplier<String> value, IntConsumer step) {}

	private final List<Row> rows;
	private int selected;
	private int rowTop, rowH, left, valueX;

	public SettingsScreen() {
		super(Component.literal("Nocten settings"));
		rows = List.of(
			new Row("Profile", "Exploration and Combat keep separate settings. Combat switches lore to name only while you are being hit.",
				() -> cap(NoctenState.settings().activeProfile()), d -> cycleProfile(d)),
			new Row("Theme", "Colours for the thread, selection and pennant. Structure, selection and danger stay distinct in every theme.",
				() -> p().theme().displayName(), d -> set(new Settings.Profile(cycle(Themes.values(), p().theme(), d), p().loreMode(), p().curvature(), p().reducedMotion(), p().trackSeen(), p().seenCapacity(), p().loreDuration()))),
			new Row("Item lore", "Compact: name and two lines. Expanded: everything. Original: the game font. Structured: aligns key: value lines. Disabled: no lore.",
				() -> cap(p().loreMode().name()), d -> set(new Settings.Profile(p().theme(), cycle(LoreModel.Mode.values(), p().loreMode(), d), p().curvature(), p().reducedMotion(), p().trackSeen(), p().seenCapacity(), p().loreDuration()))),
			new Row("Lore time", "Base display time. Longer lore stays a little longer, up to the maximum.",
				() -> p().loreDuration().baseMs() + " ms", d -> {
					var ld = p().loreDuration();
					int base = Math.clamp(ld.baseMs() + d * 100, 400, 4000);
					set(new Settings.Profile(p().theme(), p().loreMode(), p().curvature(), p().reducedMotion(), p().trackSeen(), p().seenCapacity(),
						new LoreModel.DurationPolicy(base, ld.perCharacterMs(), Math.max(base, ld.maxMs()))));
				}),
			new Row("Hotbar curve", "At 0% the thread is straight.",
				() -> Math.round(p().curvature() * 100) + "%", d -> set(new Settings.Profile(p().theme(), p().loreMode(), Math.clamp(Math.round((p().curvature() + d * 0.1) * 10) / 10.0, 0, 1.6), p().reducedMotion(), p().trackSeen(), p().seenCapacity(), p().loreDuration()))),
			new Row("Show seen items once", "Full lore the first time you see an item, only its name afterwards. Stored in memory for this session.",
				() -> p().trackSeen() ? "On" : "Off", d -> set(new Settings.Profile(p().theme(), p().loreMode(), p().curvature(), p().reducedMotion(), !p().trackSeen(), p().seenCapacity(), p().loreDuration()))),
			new Row("Reduced motion", "The node jumps to the slot and lore appears at once. The same information is shown.",
				() -> p().reducedMotion() ? "On" : "Off", d -> set(new Settings.Profile(p().theme(), p().loreMode(), p().curvature(), !p().reducedMotion(), p().trackSeen(), p().seenCapacity(), p().loreDuration()))));
	}

	private static Settings.Profile p() { return NoctenState.settings().active(); }
	private static void set(Settings.Profile profile) { NoctenState.update(profile); }
	private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(); }

	private static void cycleProfile(int d) {
		var ids = NoctenState.settings().profiles().keySet().stream().sorted().toList();
		int i = ids.indexOf(NoctenState.settings().activeProfile());
		NoctenState.select(ids.get(Math.floorMod(i + (d == 0 ? 1 : d), ids.size())));
	}

	private static <T> T cycle(T[] all, T cur, int d) {
		int i = java.util.Arrays.asList(all).indexOf(cur);
		return all[Math.floorMod(i + (d == 0 ? 1 : d), all.length)];
	}

	@Override
	protected void draw(GuiGraphicsExtractor g) {
		Themes.Colors c = p().theme().colors();
		int w = g.guiWidth(), h = g.guiHeight();
		g.fill(0, 0, w, h, 0xCC000000 | c.background());
		float s = Math.max(1, h / 360f);
		left = Math.round(48 * s);
		rowH = Math.round(18 * s);
		rowTop = Math.round(84 * s);
		valueX = Math.min(left + Math.round(210 * s), w / 2);
		g.pose().pushMatrix();
		g.pose().translate(left, Math.round(28 * s));
		g.pose().scale(2f, 2f);
		g.text(font, "Settings", 0, 0, 0xFF000000 | c.selection(), false);
		g.pose().popMatrix();
		g.text(font, "Nocten · Your world, in focus.", left, Math.round(52 * s), 0xFF000000 | c.structure(), false);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int y = rowTop + i * rowH;
			boolean on = i == selected;
			if (on) diamond(g, left - Math.round(12 * s), y + font.lineHeight / 2, Math.max(3, Math.round(4 * s)), c.selection());
			g.text(font, r.label(), left, y, on ? 0xFFFFFFFF : alpha(0xC8, c.structure()), false);
			String v = r.value().get();
			g.text(font, v, valueX, y, 0xFF000000 | (on ? c.selection() : c.structure()), false);
			if (on) g.fill(valueX, y + font.lineHeight + 1, valueX + font.width(v), y + font.lineHeight + 2, 0xFF000000 | c.structure());
		}
		int hy = rowTop + rows.size() * rowH + Math.round(14 * s);
		int hw = Math.min(w - left * 2, Math.round(380 * s));
		for (var line : font.split(Component.literal(rows.get(selected).help()), hw)) {
			g.text(font, line, left, hy, alpha(0xE0, 0xFFFFFF), false);
			hy += font.lineHeight + 2;
		}
		if (NoctenState.lastError() != null) g.text(font, NoctenState.lastError(), left, h - Math.round(40 * s), 0xFF000000 | c.dangerText(), false);
		g.text(font, "Up/Down select   Left/Right change   Esc back", left, h - Math.round(24 * s), alpha(0xB0, c.structure()), false);
	}

	private static int alpha(int a, int rgb) { return (a << 24) | (rgb & 0xFFFFFF); }

	private static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int rgb) {
		for (int dy = -r; dy <= r; dy++) {
			int dx = r - Math.abs(dy);
			g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, 0xFF000000 | rgb);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		switch (e.key()) {
			case 265 -> selected = Math.floorMod(selected - 1, rows.size());
			case 264 -> selected = Math.floorMod(selected + 1, rows.size());
			case 263 -> rows.get(selected).step().accept(-1);
			case 262, 257, 32, 335 -> rows.get(selected).step().accept(e.key() == 262 ? 1 : 0);
			default -> { return super.keyPressed(e); }
		}
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		int i = (int) ((e.y() - rowTop) / rowH);
		if (e.y() < rowTop || i < 0 || i >= rows.size()) return super.mouseClicked(e, doubleClick);
		selected = i;
		if (e.x() >= valueX) rows.get(i).step().accept(e.button() == 1 ? -1 : 1);
		return true;
	}

	@Override
	public boolean isPauseScreen() { return false; }

	public static void open() { Minecraft mc = Minecraft.getInstance(); HudBridge.show(mc, new SettingsScreen()); }
}
