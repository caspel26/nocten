package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Settings as in ui/08-settings.png: search across the top, "Change for" (all profiles or one) on the right, the
 * categories HUD, Item lore, Keys, Accessibility and Server on the left, rows with diamond markers and real controls
 * (diamond toggles, sliders, underlined choices), and the focused setting explained on the right.
 * Keys lists Nocten's key bindings with their current key; Enter on a row waits for the new key (Esc cancels,
 * Backspace unbinds). Server fixes a profile per server, stored locally (config/nocten-client.properties).
 * Keyboard: type to search, Up/Down rows, Left/Right change, Enter toggle, Tab next category, Esc back.
 */
public final class SettingsScreen extends Canvas {
	private enum Type { TOGGLE, SLIDER, CHOICE, CYCLE, LINK, KEY, NOTE }

	private record Row(String cat, String label, Supplier<String> help, String def, Type type, BooleanSupplier on, DoubleSupplier t,
			DoubleConsumer setT, Supplier<String> value, String[] opts, IntSupplier chosen, IntConsumer step, KeyMapping key) {}

	private static final String[] CATS = {"HUD", "Item lore", "Keys", "Accessibility", "Server"};
	/** Profile the changes apply to; null means every profile (the default, as in ui/08). */
	private static String target;
	private final List<Row> all = new ArrayList<>();
	private List<Row> shown = List.of();
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), controlBoxes = new ArrayList<>();
	private final List<Ui.Rect[]> choiceBoxes = new ArrayList<>();
	private final Ui.Rect[] catBoxes = new Ui.Rect[CATS.length];
	private Ui.Rect profileBox, backBox;
	private int cat, selected;
	private String query = "";
	private int dragging = -1;
	private Row listening;
	private double lastMx = -1, lastMy = -1;

	public SettingsScreen() { this(null); }

	public SettingsScreen(Screen parent) {
		super("Nocten settings", parent);
		// HUD: exactly the rows of ui/08.
		toggle("HUD", "Compass", "Heading and coordinates at the top centre. Hidden while you fight.", "On",
			() -> f().compass(), v -> feat(x -> x.withCompass(v)));
		toggle("HUD", "Status effects", "Icon and time in the top right, no frame. Under 10 seconds they move beside the food row.", "On",
			() -> f().effects(), v -> feat(x -> x.withEffects(v)));
		toggle("HUD", "Performance", "Frames per second and, on a server, your ping, in the top left.", "Off",
			() -> f().performance(), v -> feat(x -> x.withPerformance(v)));
		toggle("HUD", "Equipment", "Armour appears on the left only when it is nearly broken or when it changes. "
				+ "HUD Studio can show the full set and hide the offhand or the biome title.", "On",
			() -> f().equipment(), v -> feat(x -> x.withEquipment(v)));
		choice("HUD", "Size", "Auto fits the HUD to the window height. 2×, 3× and 4× keep it at that many pixels per unit.", "Auto",
			new String[] {"Auto", "2×", "3×", "4×"}, () -> Math.max(0, f().size() - 1),
			i -> feat(x -> x.withSize(i == 0 ? 0 : i + 1)));
		slider("HUD", "Hotbar curve", "At 0% the hotbar is straight. A curve set in HUD Studio wins over this one.", "100%",
			() -> p().curvature() / 1.6, t -> set(x -> x.withCurvature(Math.round(t * 16) / 10.0)), () -> Math.round(p().curvature() * 100) + "%");
		toggle("HUD", "Strong selection", "A bolder ring and a lit inside on the selected slot. Combat turns it on.", "Off",
			() -> f().strongSelection(), v -> feat(x -> x.withStrongSelection(v)));
		// Item lore.
		choice("Item lore", "Lore style", "Compact: name and the first line. Expanded: every line. Original: the game font. "
				+ "Structured: aligns key: value lines. Off: no lore.", "Compact",
			new String[] {"Compact", "Expanded", "Original", "Structured", "Off"}, () -> p().loreMode().ordinal(),
			i -> set(x -> x.withLoreMode(LoreModel.Mode.values()[i])));
		slider("Item lore", "Lore time", "How long lore stays after you pick a slot. Longer lore stays a little longer, up to the maximum.", "1.2 s",
			() -> (p().loreDuration().baseMs() - 400) / 3600.0, t -> set(x -> {
				var ld = x.loreDuration();
				int base = (int) Math.round((400 + t * 3600) / 100) * 100;
				return x.withLoreDuration(new LoreModel.DurationPolicy(base, ld.perCharacterMs(), Math.max(base, ld.maxMs())));
			}), () -> String.format(Locale.ROOT, "%.1f s", p().loreDuration().baseMs() / 1000.0));
		toggle("Item lore", "Show seen items once", "Full lore the first time you see an item, only its name afterwards. "
				+ "Remembered between sessions on this computer (config/nocten-seen.properties, content hashes only).", "Off",
			() -> p().trackSeen(), v -> set(x -> x.withTrackSeen(v)));
		all.add(new Row("Item lore", "Forget seen items", () -> "Every item shows its full lore again the next time you hold it.",
			null, Type.LINK, null, null, null, () -> NoctenState.seenCount() == 0 ? "Forget" : "Forget " + NoctenState.seenCount(),
			null, null, d -> NoctenState.clearSeen(), null));
		// Keys.
		keyRow("Nocten menu", "Opens the Nocten hub from the game: Settings, Theme, HUD Studio, Shift, Pulse, Prism, Echo.", () -> NoctenClient.openSettings);
		keyRow("Nexus", "Turns the hotbar into nine commands. Scroll or press 1 to 9, Enter runs one.", () -> NoctenClient.openNexus);
		keyRow("Read the full lore", "Hold it to show every lore line of the item in your hand.", () -> NoctenClient.expandLore);
		keyRow("Switch profile", "Steps Shift through Automatic, Exploration and Combat, like the Shift entry of the pause menu.", () -> NoctenClient.shiftProfile);
		// Accessibility.
		toggle("Accessibility", "Reduced motion", "The selection jumps to the slot and lore appears at once. The same information is shown.", "Off",
			() -> p().reducedMotion(), v -> set(x -> x.withReducedMotion(v)));
		toggle("Accessibility", "Red edges at low health", "Thin red borders at 3 hearts or fewer, plus a red left thread and a large number. Off keeps the number.", "On",
			() -> f().criticalBorders(), v -> feat(x -> x.withCriticalBorders(v)));
		all.add(new Row("Accessibility", "Theme", () -> "Colours for the thread, selection and pennant. Measured contrast for every theme is in docs/accessibility.md.",
			"Lilac Nights", Type.CYCLE, null, null, null, () -> p().style().displayName(), null, null,
			d -> set(x -> x.withTheme(Themes.values()[Math.floorMod(p().theme().ordinal() + (d == 0 ? 1 : d), Themes.values().length)])), null));
		all.add(new Row("Accessibility", "Theme editor", () -> "Browse the five themes on your live HUD, with contrast checked on day, snow, night and combat scenes.",
			null, Type.LINK, null, null, null, () -> "Open", null, null, d -> open(new ThemeScreen(this)), null));
		// Server.
		servers();
		refresh();
	}

	@Override
	boolean hudChrome() { return false; }

	// ---- row builders ----
	private void toggle(String cat, String label, String help, String def, BooleanSupplier on, java.util.function.Consumer<Boolean> set) {
		all.add(new Row(cat, label, () -> help, def, Type.TOGGLE, on, null, null, () -> on.getAsBoolean() ? "On" : "Off", null, null,
			d -> set.accept(d == 0 ? !on.getAsBoolean() : d > 0), null));
	}

	private void slider(String cat, String label, String help, String def, DoubleSupplier t, DoubleConsumer setT, Supplier<String> value) {
		all.add(new Row(cat, label, () -> help, def, Type.SLIDER, null, t, setT, value, null, null,
			d -> setT.accept(Math.clamp(t.getAsDouble() + (d == 0 ? 0 : d * 0.0625), 0, 1)), null));
	}

	private void choice(String cat, String label, String help, String def, String[] opts, IntSupplier chosen, IntConsumer choose) {
		all.add(new Row(cat, label, () -> help, def, Type.CHOICE, null, null, null, () -> opts[chosen.getAsInt()], opts, chosen,
			d -> choose.accept(Math.floorMod(chosen.getAsInt() + (d == 0 ? 1 : d), opts.length)), null));
	}

	private void keyRow(String label, String help, Supplier<KeyMapping> key) {
		KeyMapping k = key.get();
		if (k == null) return;
		all.add(new Row("Keys", label, () -> help + conflicts(k), k.getDefaultKey().getDisplayName().getString(), Type.KEY, null, null, null,
			() -> k.isUnbound() ? "Not bound" : k.getTranslatedKeyMessage().getString(), null, null, d -> {}, k));
	}

	private static String conflicts(KeyMapping k) {
		if (k.isUnbound()) return "";
		List<String> clash = new ArrayList<>();
		for (KeyMapping o : Minecraft.getInstance().options.keyMappings)
			if (o != k && o.same(k)) clash.add(net.minecraft.network.chat.Component.translatable(o.getName()).getString());
		return clash.isEmpty() ? "" : " Also used by " + String.join(", ", clash) + ".";
	}

	/** Server: one row per saved server (and the current one), each with Automatic or a fixed profile. */
	private void servers() {
		Minecraft mc = Minecraft.getInstance();
		Map<String, String> list = new LinkedHashMap<>();
		if (mc.getCurrentServer() != null) list.put(mc.getCurrentServer().ip, mc.getCurrentServer().name);
		try {
			var saved = new net.minecraft.client.multiplayer.ServerList(mc);
			saved.load();
			for (int i = 0; i < saved.size(); i++) list.putIfAbsent(saved.get(i).ip, saved.get(i).name);
		} catch (RuntimeException ignored) { /* no servers.dat */ }
		for (String addr : ClientPrefs.servers().keySet()) list.putIfAbsent(addr, addr);
		List<String> ids = new ArrayList<>(NoctenState.settings().profiles().keySet().stream().sorted(
			java.util.Comparator.comparing((String id) -> !Settings.EXPLORATION.equals(id)).thenComparing(id -> id)).toList());
		String[] opts = new String[ids.size() + 1];
		opts[0] = "Automatic";
		for (int i = 0; i < ids.size(); i++) opts[i + 1] = cap(ids.get(i));
		if (list.isEmpty()) {
			all.add(new Row("Server", "No servers yet", () -> "Servers you add in Multiplayer appear here. Each one can keep a profile, "
				+ "for example Combat on a PvP server. Stored on this computer only.", null, Type.NOTE, null, null, null, () -> "", null, null, d -> {}, null));
			return;
		}
		for (var e : list.entrySet()) {
			String addr = e.getKey();
			boolean current = mc.getCurrentServer() != null && addr.equals(mc.getCurrentServer().ip);
			IntSupplier chosen = () -> {
				String pr = ClientPrefs.serverProfile(addr);
				return pr == null ? 0 : Math.max(0, ids.indexOf(pr) + 1);
			};
			all.add(new Row("Server", e.getValue(), () -> addr + (current ? ", connected now" : "") + ". Automatic lets Shift choose; "
				+ "a profile here is kept while you play on this server.", "Automatic", Type.CHOICE, null, null, null,
				() -> opts[chosen.getAsInt()], opts, chosen,
				d -> ClientPrefs.serverProfile(addr, (Math.floorMod(chosen.getAsInt() + (d == 0 ? 1 : d), opts.length) == 0) ? null
					: ids.get(Math.floorMod(chosen.getAsInt() + (d == 0 ? 1 : d), opts.length) - 1)), null));
		}
	}

	/** Values shown are those of the chosen profile, or of the active one when changes go to all profiles. */
	private static Settings.Profile p() {
		var s = NoctenState.settings();
		return target != null && s.profiles().containsKey(target) ? s.profiles().get(target) : s.active();
	}

	private static Settings.Features f() { return p().features(); }
	private static void feat(UnaryOperator<Settings.Features> change) { set(x -> x.withFeatures(change.apply(x.features()))); }
	private static void set(UnaryOperator<Settings.Profile> change) { NoctenState.update(target, change); }
	static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT); }

	private static String targetLabel() { return target == null ? "All profiles" : cap(target); }

	private static void cycleTarget(int d) {
		List<String> ids = new ArrayList<>();
		ids.add(null);
		ids.addAll(NoctenState.settings().profiles().keySet().stream().sorted(
			java.util.Comparator.comparing((String id) -> !Settings.EXPLORATION.equals(id)).thenComparing(id -> id)).toList());
		target = ids.get(Math.floorMod(ids.indexOf(target) + d, ids.size()));
	}

	/** Kept for callers that step the active profile directly. */
	static void cycleProfile(int d) {
		var ids = NoctenState.settings().profiles().keySet().stream().sorted().toList();
		int i = ids.indexOf(NoctenState.settings().activeProfile());
		NoctenState.select(ids.get(Math.floorMod(i + (d == 0 ? 1 : d), ids.size())));
	}

	private void refresh() {
		String q = query.toLowerCase(Locale.ROOT);
		shown = all.stream().filter(r -> q.isEmpty() ? r.cat().equals(CATS[cat])
			: (r.label() + " " + r.help().get()).toLowerCase(Locale.ROOT).contains(q)).toList();
		selected = Math.clamp(selected, 0, Math.max(0, shown.size() - 1));
		// The hit boxes belong to the rows drawn last frame; a new list must not be hovered or clicked through them.
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		dragging = -1;
	}

	// ---- drawing ----
	/** Horizontal offset of the centred layout on very wide windows (ultrawide keeps the 16:9 proportions of ui/08). */
	private float ox;

	/** Gu centre of a row's control (toggle, slider...), after the first frame; for the game test's real clicks. */
	public float[] controlPoint(int row) {
		if (row >= controlBoxes.size() || controlBoxes.get(row) == null) return null;
		Ui.Rect b = controlBoxes.get(row);
		return new float[] {ox + b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	/** Test hooks: the gu centre of a row's label and of one option of a choice row (after the first frame), the focus. */
	public float[] rowPoint(int row) {
		if (row >= rowBoxes.size()) return null;
		Ui.Rect b = rowBoxes.get(row);
		return new float[] {ox + b.x() + 24, b.y() + b.h() / 2};
	}

	public float[] choicePoint(int row, int option) {
		if (row >= choiceBoxes.size() || choiceBoxes.get(row) == null || option >= choiceBoxes.get(row).length) return null;
		Ui.Rect b = choiceBoxes.get(row)[option];
		return new float[] {ox + b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	public int selectedRow() { return selected; }
	public int rowCount() { return shown.size(); }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, 0xA0);
		float full = W;
		ox = Math.max(0, (full - 720) / 2);
		g.pose().pushMatrix();
		g.pose().translate(ox, 0);
		W = full - 2 * ox;
		try { layoutAndDraw(g, c); } finally { W = full; g.pose().popMatrix(); }
	}

	private void layoutAndDraw(GuiGraphicsExtractor g, dev.caspel.nocten.core.Themes.Colors c) {
		float left = 16, rowsX = 118, right = W - 154, detailX = W - 134;
		// Search across the top.
		boolean blink = (System.currentTimeMillis() / 530) % 2 == 0;
		if (query.isEmpty()) Ui.text(g, "Search " + all.size() + " settings", left, 13, Ui.H2, Ui.faint(), Ui.STRONG);
		else {
			float w = Ui.text(g, query, left, 13, Ui.H2, Ui.WHITE, Ui.STRONG);
			if (blink) Ui.rect(g, left + w + 1.5f, 12, 0.8f, 11, Ui.solid(c.structure()));
		}
		Ui.hairline(g, left, 28.5f, right - left + 6);
		String tl = targetLabel();
		float pw = Ui.width(tl, Ui.STRONG, Ui.BODY) + 9;
		Ui.text(g, "Change for", W - 18 - pw - 6 - Ui.width("Change for", Ui.STRONG, Ui.BODY), 15, Ui.BODY, Ui.dim(), Ui.STRONG);
		profileBox = Ui.dropdown(g, W - 18 - pw, 15, tl, Ui.BODY);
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
		// Rows: no band, as in ui/08; the focused row has a lit marker and its detail on the right.
		hover();
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		if (shown.isEmpty()) Ui.text(g, "Nothing matches \"" + query + "\".", rowsX + 9, 39, Ui.BODY, Ui.dim(), Ui.STRONG);
		float rowH = Math.min(20.3f, (H - 60) / Math.max(1, shown.size()));
		for (int i = 0; i < shown.size(); i++) {
			Row r = shown.get(i);
			float cy = 43 + i * rowH;
			boolean on = i == selected;
			Ui.diamondRing(g, rowsX, cy, 7, on ? Ui.WHITE : Ui.alpha(0x78, 0xFFFFFF));
			Ui.text(g, r.label(), rowsX + 9, cy - 4.6f, 1f, Ui.WHITE, Ui.STRONG);
			rowBoxes.add(new Ui.Rect(rowsX - 8, cy - 9, right - rowsX + 14, Math.min(18, rowH)));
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
					String v = r.value().get() + "  →";
					Ui.textRight(g, v, right, cy - 4.4f, 1f, Ui.link(), Ui.STRONG);
					box = new Ui.Rect(right - Ui.width(v, Ui.STRONG) - 4, cy - 7, Ui.width(v, Ui.STRONG) + 8, 14);
				}
				case KEY -> {
					boolean wait = listening == r;
					String v = wait ? "Press a key" : r.value().get();
					float vw = Ui.width(v, Ui.STRONG);
					if (wait) Ui.textRight(g, v, right, cy - 4.4f, 1f, Ui.link(), Ui.STRONG);
					else Ui.keycap(g, right - vw - 6, cy - 3.6f, v, null);
					if (!wait) Ui.textRight(g, "Change", right - vw - 14, cy - 4.4f, Ui.BODY, Ui.dim(), Ui.STRONG);
					box = new Ui.Rect(right - vw - 50, cy - 7, vw + 50, 14);
				}
				case NOTE -> { }
			}
			controlBoxes.add(box);
			choiceBoxes.add(opts);
		}
		// Detail column.
		if (!shown.isEmpty()) {
			Row r = shown.get(Math.clamp(selected, 0, shown.size() - 1));
			float dw = W - 16 - detailX;
			float y = Ui.paragraph(g, r.label(), detailX, 37, Ui.H2, dw, 13, Ui.WHITE, Ui.TITLE) + 3;
			y = Ui.paragraph(g, r.help().get(), detailX, y, Ui.BODY, dw, 10.5f, Ui.dim(), Ui.STRONG);
			if (r.def() != null) Ui.text(g, r.def().equals(r.value().get()) ? "Default." : "Default: " + r.def() + ".", detailX, y + 3.5f, Ui.BODY, Ui.dim(), Ui.STRONG);
		}
		if (NoctenState.lastError() != null) Ui.text(g, NoctenState.lastError(), left, H - 52, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		boolean first = lastMx < 0 && lastMy < 0;
		lastMx = mx; lastMy = my;
		if (first) return; // a pointer resting where the screen opens must not steal the keyboard focus
		lastMx = mx; lastMy = my;
		for (int i = 0; i < Math.min(rowBoxes.size(), shown.size()); i++) if (rowBoxes.get(i).hit(mx - ox, my)) { selected = i; return; }
	}

	// ---- input ----
	private void bind(InputConstants.Key key) {
		listening.key().setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
		listening = null;
	}

	@Override
	protected boolean key(int key, int mods) {
		if (listening != null) {
			if (key == 256) listening = null;
			else if (key == 259 || key == 261) bind(InputConstants.UNKNOWN);
			else bind(InputConstants.Type.KEYBOARD.getOrCreate(rawKey));
			return true;
		}
		if (key == 259) { // backspace
			if (!query.isEmpty()) { query = query.substring(0, query.length() - 1); refresh(); }
			return true;
		}
		if (shown.isEmpty() && key != 258) return false;
		switch (key) {
			case 265 -> selected = Math.floorMod(selected - 1, shown.size());
			case 264 -> selected = Math.floorMod(selected + 1, shown.size());
			case 263, 262 -> { if (steps(shown.get(selected))) shown.get(selected).step().accept(key == 262 ? 1 : -1); }
			case 258 -> { query = ""; cat = Math.floorMod(cat + (shift(mods) ? -1 : 1), CATS.length); selected = 0; refresh(); }
			case 257, 335 -> activateRow(shown.get(selected));
			case 32 -> { if (!query.isEmpty()) return false; activateRow(shown.get(selected)); }
			default -> { return false; }
		}
		return true;
	}

	/** Rows Left/Right change. Links (Forget, Theme editor), keys and notes only react to Enter or a click. */
	private static boolean steps(Row r) {
		return switch (r.type()) { case TOGGLE, SLIDER, CHOICE, CYCLE -> true; case LINK, KEY, NOTE -> false; };
	}

	private void activateRow(Row r) {
		if (r.type() == Type.KEY) listening = r;
		else r.step().accept(0);
	}

	@Override
	protected boolean typed(String s) {
		if (listening != null) return true;
		if (s.isBlank() && query.isEmpty()) return false;
		if (query.length() < 32) { query += s; selected = 0; refresh(); }
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		x -= ox;
		if (listening != null) { listening = null; return true; }
		if (profileBox != null && profileBox.hit(x, y)) { cycleTarget(button == RIGHT ? -1 : 1); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		for (int i = 0; i < CATS.length; i++) if (catBoxes[i] != null && catBoxes[i].hit(x, y)) { query = ""; cat = i; selected = 0; refresh(); return true; }
		for (int i = 0; i < Math.min(rowBoxes.size(), shown.size()); i++) {
			if (!rowBoxes.get(i).hit(x, y)) continue;
			selected = i;
			Row r = shown.get(i);
			Ui.Rect[] opts = choiceBoxes.get(i);
			if (opts != null) {
				for (int k = 0; k < opts.length; k++) if (opts[k].hit(x, y)) {
					int d = k - r.chosen().getAsInt();
					if (d != 0) r.step().accept(d); // the option already chosen stays chosen (step(0) means "next" for Enter)
					return true;
				}
				return true;
			}
			Ui.Rect box = controlBoxes.get(i);
			if (r.type() == Type.KEY) { listening = r; return true; }
			if (r.type() == Type.SLIDER && box != null && box.hit(x, y)) { dragging = i; slide(x); return true; }
			if (r.type() == Type.TOGGLE || r.type() == Type.LINK || box != null && box.hit(x, y)) r.step().accept(button == RIGHT ? -1 : r.type() == Type.CYCLE ? 1 : 0);
			return true;
		}
		return false;
	}

	private void slide(double x) {
		if (dragging < 0 || dragging >= Math.min(controlBoxes.size(), shown.size()) || controlBoxes.get(dragging) == null) { dragging = -1; return; }
		Ui.Rect box = controlBoxes.get(dragging);
		shown.get(dragging).setT().accept(Math.clamp((x - box.x() - 5) / (box.w() - 10), 0, 1));
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (dragging < 0) return false;
		slide(x - ox);
		return true;
	}

	@Override
	protected void release(double x, double y) { dragging = -1; }

	/** Opens Settings on a category (tests and the hub use it). */
	public SettingsScreen category(int i) { cat = Math.floorMod(i, CATS.length); selected = 0; refresh(); return this; }

	public SettingsScreen focus(int row) { selected = Math.clamp(row, 0, Math.max(0, shown.size() - 1)); return this; }

	public static void open() { Minecraft mc = Minecraft.getInstance(); HudBridge.show(mc, new SettingsScreen(null)); }
}
