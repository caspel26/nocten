package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Settings as in ui/08-settings.png: search across the top, categories on the left, rows with diamond markers and
 * real controls (diamond toggles, sliders, underlined choices), and the focused setting explained on the right.
 * Keyboard: type to search, Up/Down rows, Left/Right change, Enter toggle, Tab next category, Esc back.
 */
public final class SettingsScreen extends Canvas {
	private enum Type { TOGGLE, SLIDER, CHOICE, CYCLE, LINK }

	private record Row(String cat, String label, String help, String def, Type type, BooleanSupplier on, DoubleSupplier t,
			DoubleConsumer setT, Supplier<String> value, String[] opts, IntSupplier chosen, IntConsumer step) {}

	private static final String[] CATS = {"HUD", "Item lore", "Accessibility", "Theme"};
	private final List<Row> all = new ArrayList<>();
	private List<Row> shown = List.of();
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), controlBoxes = new ArrayList<>();
	private final List<Ui.Rect[]> choiceBoxes = new ArrayList<>();
	private Ui.Rect[] catBoxes = new Ui.Rect[CATS.length];
	private Ui.Rect profileBox, backBox;
	private int cat, selected;
	private String query = "";
	private int dragging = -1;
	private double lastMx = -1, lastMy = -1;

	public SettingsScreen() { this(null); }

	public SettingsScreen(Screen parent) {
		super("Nocten settings", parent);
		toggle("HUD", "Compass", "Heading and coordinates at the top centre. Hidden while you fight.", "On",
			() -> f().compass(), v -> feat(f().withCompass(v)));
		toggle("HUD", "Status effects", "Icon and time in the top right, no frame. Under 10 seconds they move beside the food row.", "On",
			() -> f().effects(), v -> feat(f().withEffects(v)));
		toggle("HUD", "Equipment", "Armour appears on the left only when it is nearly broken or when it changes.", "On",
			() -> f().equipment(), v -> feat(f().withEquipment(v)));
		toggle("HUD", "Full armour set", "Always show all four armour pieces with their durability.", "Off",
			() -> f().fullEquipmentSet(), v -> feat(f().withFullEquipmentSet(v)));
		toggle("HUD", "Offhand", "The offhand item sits to the left of the thread.", "On",
			() -> f().offhand(), v -> feat(f().withOffhand(v)));
		toggle("HUD", "Biome title", "A short title when you enter a new biome.", "On",
			() -> f().biomeTitle(), v -> feat(f().withBiomeTitle(v)));
		slider("HUD", "Hotbar curve", "At 0% the hotbar is straight. A curve set in HUD Studio wins over this one.", "100%",
			() -> p().curvature() / 1.6, t -> set(p().withCurvature(Math.round(t * 16) / 10.0)), () -> Math.round(p().curvature() * 100) + "%");
		choice("Item lore", "Lore style", "Compact: name and the first line. Expanded: every line. Original: the game font. "
				+ "Structured: aligns key: value lines. Off: no lore.", "Compact",
			new String[] {"Compact", "Expanded", "Original", "Structured", "Off"}, () -> p().loreMode().ordinal(),
			i -> set(p().withLoreMode(LoreModel.Mode.values()[i])));
		slider("Item lore", "Lore time", "How long lore stays after you pick a slot. Longer lore stays a little longer, up to the maximum.", "1.2 s",
			() -> (p().loreDuration().baseMs() - 400) / 3600.0, t -> {
				var ld = p().loreDuration();
				int base = (int) Math.round((400 + t * 3600) / 100) * 100;
				set(p().withLoreDuration(new LoreModel.DurationPolicy(base, ld.perCharacterMs(), Math.max(base, ld.maxMs()))));
			}, () -> String.format(Locale.ROOT, "%.1f s", p().loreDuration().baseMs() / 1000.0));
		toggle("Item lore", "Show seen items once", "Full lore the first time you see an item, only its name afterwards. Kept in memory for this session.", "Off",
			() -> p().trackSeen(), v -> set(p().withTrackSeen(v)));
		toggle("Accessibility", "Reduced motion", "The selection jumps to the slot and lore appears at once. The same information is shown.", "Off",
			() -> p().reducedMotion(), v -> set(p().withReducedMotion(v)));
		toggle("Accessibility", "Red edges at low health", "Thin red borders at 3 hearts or fewer, plus a red left thread and a large number. Off keeps the number.", "On",
			() -> f().criticalBorders(), v -> feat(f().withCriticalBorders(v)));
		all.add(new Row("Theme", "Theme", "Colours for the thread, selection and pennant. Structure, selection and danger stay distinct in every theme.",
			"Lilac Nights", Type.CYCLE, null, null, null, () -> p().theme().displayName(), null, null,
			d -> set(p().withTheme(Themes.values()[Math.floorMod(p().theme().ordinal() + d, Themes.values().length)]))));
		all.add(new Row("Theme", "Theme editor", "Browse the five themes on your live HUD, with contrast checked on day, snow, night and combat scenes.",
			null, Type.LINK, null, null, null, () -> "Open", null, null, d -> open(new ThemeScreen(this))));
		refresh();
	}

	@Override
	boolean hudChrome() { return false; }

	// ---- row builders ----
	private void toggle(String cat, String label, String help, String def, BooleanSupplier on, java.util.function.Consumer<Boolean> set) {
		all.add(new Row(cat, label, help, def, Type.TOGGLE, on, null, null, () -> on.getAsBoolean() ? "On" : "Off", null, null,
			d -> set.accept(d == 0 ? !on.getAsBoolean() : d > 0)));
	}

	private void slider(String cat, String label, String help, String def, DoubleSupplier t, DoubleConsumer setT, Supplier<String> value) {
		all.add(new Row(cat, label, help, def, Type.SLIDER, null, t, setT, value, null, null,
			d -> setT.accept(Math.clamp(t.getAsDouble() + (d == 0 ? 0 : d * 0.0625), 0, 1))));
	}

	private void choice(String cat, String label, String help, String def, String[] opts, IntSupplier chosen, IntConsumer choose) {
		all.add(new Row(cat, label, help, def, Type.CHOICE, null, null, null, () -> opts[chosen.getAsInt()], opts, chosen,
			d -> choose.accept(Math.floorMod(chosen.getAsInt() + (d == 0 ? 1 : d), opts.length))));
	}

	private static Settings.Features f() { return p().features(); }
	private static void feat(Settings.Features f) { set(p().withFeatures(f)); }
	private static Settings.Profile p() { return NoctenState.settings().active(); }
	private static void set(Settings.Profile profile) { NoctenState.update(profile); }
	static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT); }

	static void cycleProfile(int d) {
		var ids = NoctenState.settings().profiles().keySet().stream().sorted().toList();
		int i = ids.indexOf(NoctenState.settings().activeProfile());
		NoctenState.select(ids.get(Math.floorMod(i + (d == 0 ? 1 : d), ids.size())));
	}

	private void refresh() {
		String q = query.toLowerCase(Locale.ROOT);
		shown = all.stream().filter(r -> q.isEmpty() ? r.cat().equals(CATS[cat])
			: (r.label() + " " + r.help()).toLowerCase(Locale.ROOT).contains(q)).toList();
		selected = Math.clamp(selected, 0, Math.max(0, shown.size() - 1));
	}

	// ---- drawing ----
	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, 0x78);
		float left = 16, rowsX = 118, right = W - 154, detailX = W - 134;
		// Search across the top.
		boolean blink = (System.currentTimeMillis() / 530) % 2 == 0;
		if (query.isEmpty()) Ui.text(g, "Search " + all.size() + " settings", left, 13, Ui.H2, Ui.faint(), Ui.STRONG);
		else {
			float w = Ui.text(g, query, left, 13, Ui.H2, Ui.WHITE, Ui.STRONG);
			if (blink) Ui.rect(g, left + w + 1.5f, 12, 0.8f, 11, Ui.solid(c.structure()));
		}
		Ui.hairline(g, left, 28.5f, right - left + 6);
		float pw = Ui.width(cap(NoctenState.settings().activeProfile()), Ui.STRONG, Ui.BODY) + 9;
		Ui.text(g, "Change for", W - 18 - pw - 6 - Ui.width("Change for", Ui.STRONG, Ui.BODY), 15, Ui.BODY, Ui.dim(), Ui.STRONG);
		profileBox = Ui.dropdown(g, W - 18 - pw, 15, cap(NoctenState.settings().activeProfile()), Ui.BODY);
		// Categories.
		for (int i = 0; i < CATS.length; i++) {
			float y = 37 + i * 15.6f;
			boolean on = query.isEmpty() && i == cat;
			Ui.text(g, CATS[i], left, y, Ui.H2, on ? Ui.WHITE : Ui.faint(), Ui.TITLE);
			catBoxes[i] = new Ui.Rect(left - 2, y - 3, 90, 15);
		}
		float by = 37 + CATS.length * 15.6f + 6;
		float bw = Ui.text(g, "Back", left, by, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.text(g, "Esc", left + bw + 5, by, Ui.BODY, Ui.link(), Ui.STRONG);
		backBox = new Ui.Rect(left - 2, by - 3, 40, 14);
		// Rows.
		hover();
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		if (shown.isEmpty()) Ui.text(g, "Nothing matches \"" + query + "\".", rowsX + 9, 39, Ui.BODY, Ui.dim(), Ui.STRONG);
		for (int i = 0; i < shown.size(); i++) {
			Row r = shown.get(i);
			float cy = 43 + i * 20.3f;
			boolean on = i == selected;
			if (on) Ui.band(g, rowsX - 8, cy - 9, right - rowsX + 14, 18);
			Ui.marker(g, rowsX, cy, on);
			Ui.text(g, r.label(), rowsX + 9, cy - 4.6f, 1f, on ? Ui.WHITE : Ui.alpha(0xF0, 0xFFFFFF), Ui.STRONG);
			rowBoxes.add(new Ui.Rect(rowsX - 8, cy - 9, right - rowsX + 14, 18));
			Ui.Rect box = null;
			Ui.Rect[] opts = null;
			switch (r.type()) {
				case TOGGLE -> box = Ui.toggle(g, right, cy, r.on().getAsBoolean());
				case SLIDER -> {
					String v = r.value().get();
					Ui.textRight(g, v, right, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
					box = Ui.slider(g, right - 36 - 60, cy, 60, r.t().getAsDouble(), on);
				}
				case CHOICE -> opts = Ui.choices(g, right, cy - 4.4f, r.opts(), r.chosen().getAsInt(), 1f);
				case CYCLE -> {
					String v = r.value().get();
					float vw = Ui.width(v, Ui.STRONG);
					Ui.text(g, "←", right - vw - 22, cy - 4.4f, 1f, Ui.dim(), Ui.STRONG);
					Ui.textRight(g, v, right - 12, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
					Ui.textRight(g, "→", right, cy - 4.4f, 1f, Ui.dim(), Ui.STRONG);
					box = new Ui.Rect(right - vw - 26, cy - 7, vw + 26, 14);
				}
				case LINK -> {
					Ui.textRight(g, r.value().get() + "  →", right, cy - 4.4f, 1f, Ui.link(), Ui.STRONG);
					box = new Ui.Rect(right - 40, cy - 7, 40, 14);
				}
			}
			controlBoxes.add(box);
			choiceBoxes.add(opts);
		}
		// Detail column.
		if (!shown.isEmpty()) {
			Row r = shown.get(selected);
			float dw = W - 16 - detailX;
			float y = Ui.paragraph(g, r.label(), detailX, 37, Ui.H2, dw, 13, Ui.WHITE, Ui.TITLE) + 3;
			y = Ui.paragraph(g, r.help(), detailX, y, Ui.BODY, dw, 10.5f, Ui.dim(), Ui.STRONG);
			if (r.def() != null) Ui.text(g, r.def().equals(r.value().get()) ? "Default." : "Default: " + r.def() + ".", detailX, y + 3.5f, Ui.BODY, Ui.dim(), Ui.STRONG);
		}
		if (NoctenState.lastError() != null) Ui.text(g, NoctenState.lastError(), left, H - 52, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		lastMx = mx; lastMy = my;
		for (int i = 0; i < rowBoxes.size(); i++) if (rowBoxes.get(i).hit(mx, my)) { selected = i; return; }
	}

	// ---- input ----
	@Override
	protected boolean key(int key, int mods) {
		if (key == 259) { // backspace
			if (!query.isEmpty()) { query = query.substring(0, query.length() - 1); refresh(); }
			return true;
		}
		if (shown.isEmpty() && key != 258) return false;
		switch (key) {
			case 265 -> selected = Math.floorMod(selected - 1, shown.size());
			case 264 -> selected = Math.floorMod(selected + 1, shown.size());
			case 263 -> shown.get(selected).step().accept(-1);
			case 262 -> shown.get(selected).step().accept(1);
			case 258 -> { query = ""; cat = Math.floorMod(cat + (shift(mods) ? -1 : 1), CATS.length); selected = 0; refresh(); }
			case 257, 335 -> shown.get(selected).step().accept(0);
			case 32 -> { if (!query.isEmpty()) return false; shown.get(selected).step().accept(0); }
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean typed(String s) {
		if (s.isBlank() && query.isEmpty()) return false;
		if (query.length() < 32) { query += s; selected = 0; refresh(); }
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (profileBox != null && profileBox.hit(x, y)) { cycleProfile(button == 1 ? -1 : 1); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		for (int i = 0; i < CATS.length; i++) if (catBoxes[i] != null && catBoxes[i].hit(x, y)) { query = ""; cat = i; selected = 0; refresh(); return true; }
		for (int i = 0; i < rowBoxes.size(); i++) {
			if (!rowBoxes.get(i).hit(x, y)) continue;
			selected = i;
			Row r = shown.get(i);
			Ui.Rect[] opts = choiceBoxes.get(i);
			if (opts != null) {
				for (int k = 0; k < opts.length; k++) if (opts[k].hit(x, y)) { r.step().accept(k - r.chosen().getAsInt()); return true; }
				return true;
			}
			Ui.Rect box = controlBoxes.get(i);
			if (r.type() == Type.SLIDER && box != null && box.hit(x, y)) { dragging = i; slide(x); return true; }
			if (r.type() == Type.TOGGLE || r.type() == Type.LINK || box != null && box.hit(x, y)) r.step().accept(button == 1 ? -1 : r.type() == Type.CYCLE ? 1 : 0);
			return true;
		}
		return false;
	}

	private void slide(double x) {
		Ui.Rect box = controlBoxes.get(dragging);
		shown.get(dragging).setT().accept(Math.clamp((x - box.x() - 5) / (box.w() - 10), 0, 1));
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (dragging < 0) return false;
		slide(x);
		return true;
	}

	@Override
	protected void release(double x, double y) { dragging = -1; }

	public static void open() { Minecraft mc = Minecraft.getInstance(); HudBridge.show(mc, new SettingsScreen(null)); }
}
