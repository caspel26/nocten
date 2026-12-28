package dev.caspel.nocten.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * The Nocten menu as a left rail (ui/02-pause.png): a vertical thread at x = 23 gu that bends into the hotbar
 * thread, entries in Space Grotesk, and a diamond that slides along the thread to the focused entry.
 * In game it replaces the vanilla pause menu; every vanilla action stays reachable (Options, Advancements,
 * Statistics, Open to LAN, Disconnect...) because the vanilla buttons are kept and pressed on our behalf.
 * Opened from the title screen or with N, it shows the Nocten modules only.
 */
public final class HubScreen extends Canvas {
	private enum Kind { MAIN, SMALL, END }
	private record Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled) {}

	private static final float RAIL_X = 23, TEXT_X = 39, BAND_W = 160;
	private final PauseScreen vanilla;
	private final List<Item> items = new ArrayList<>();
	private final List<Ui.Rect> boxes = new ArrayList<>();
	private final List<Float> rows = new ArrayList<>();
	private int selected;
	private double diamondY = -1, diamondV;
	private double lastMx = -1, lastMy = -1;

	public HubScreen(Screen parent) {
		super("Nocten", parent instanceof PauseScreen p && p.showsPauseMenu() ? null : parent);
		this.vanilla = parent instanceof PauseScreen p && p.showsPauseMenu() ? p : null;
	}

	private static boolean inWorld() { return Minecraft.getInstance().player != null; }

	@Override
	protected void init() {
		super.init();
		items.clear();
		Minecraft mc = Minecraft.getInstance();
		List<AbstractButton> vb = new ArrayList<>();
		if (vanilla != null) {
			vanilla.init(width, height);
			for (var child : vanilla.children()) if (child instanceof AbstractButton b) vb.add(b);
		}
		AbstractButton back = find(vb, "menu.returnToGame");
		items.add(new Item(inWorld() ? "Back to game" : "Back", () -> "Esc", Kind.MAIN,
			() -> { if (back != null) HudBridge.press(back); else onClose(); }, true));
		if (inWorld()) {
			items.add(new Item("Nexus", () -> "V", Kind.MAIN, () -> { HudBridge.show(mc, null); NexusController.toggle(mc); }, true));
			items.add(new Item("HUD Studio", () -> null, Kind.MAIN, () -> open(new StudioScreen(this)), true));
		}
		items.add(new Item("Theme", () -> NoctenState.theme().displayName(), Kind.MAIN, () -> open(new ThemeScreen(this)), true));
		items.add(new Item("Settings", () -> null, Kind.MAIN, () -> open(new SettingsScreen(this)), true));
		items.add(new Item("Profile", () -> SettingsScreen.cap(NoctenState.settings().activeProfile()), Kind.MAIN, () -> SettingsScreen.cycleProfile(1), true));
		items.add(new Item("Prism", HubScreen::prismHint, Kind.MAIN, () -> open(new PrismScreen(this)), true));
		items.add(new Item("Echo", HubScreen::echoHint, Kind.MAIN, () -> open(new EchoScreen(this)), true));
		AbstractButton end = null;
		vb.sort(java.util.Comparator.comparingInt(b -> ORDER.indexOf(key(b)) < 0 ? 99 : ORDER.indexOf(key(b))));
		for (AbstractButton b : vb) {
			String key = key(b);
			if ("menu.returnToGame".equals(key)) continue;
			if ("menu.disconnect".equals(key) || "menu.returnToMenu".equals(key)) { end = b; continue; }
			String label = b.getMessage().getString().replace("...", "").replace("…", "").trim();
			if (label.isEmpty()) continue;
			items.add(new Item(label, () -> null, Kind.SMALL, () -> HudBridge.press(b), b.active));
		}
		if (end != null) {
			AbstractButton e = end;
			String label = "menu.returnToMenu".equals(key(e)) ? "Save and quit" : "Disconnect";
			items.add(new Item(label, () -> null, Kind.END, () -> HudBridge.press(e), e.active));
		}
		selected = Math.min(selected, items.size() - 1);
	}

	/** Secondary vanilla actions in the order of ui/02; anything else (server links, custom dialogs) follows. */
	private static final List<String> ORDER = List.of("menu.options", "gui.advancements", "gui.stats", "menu.shareToLan",
		"menu.playerReporting", "menu.server_links", "menu.sendFeedback", "menu.reportBugs");

	private static String key(AbstractButton b) {
		return b.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static AbstractButton find(List<AbstractButton> list, String key) {
		for (AbstractButton b : list) if (key.equals(key(b))) return b;
		return null;
	}

	private static String prismHint() {
		long n = Minecraft.getInstance().getResourcePackRepository().getSelectedPacks().stream()
			.filter(p -> !"vanilla".equals(p.getId()) && !PrismScreen.modPack(p)).count();
		return n == 0 ? "Default" : n + (n == 1 ? " pack" : " packs");
	}

	private static String echoHint() {
		int n = NoctenState.echo().size();
		return n == 0 ? "Nothing yet" : n + (n == 1 ? " session" : " sessions");
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		// Left veil: the world stays visible on the right, the menu side is calm and dark.
		Ui.fadeRight(g, 0, 0, 250, H, Ui.alpha(0xC8, Ui.mix(c.background(), c.deep(), 0.35f)));
		Ui.fadeRight(g, 0, 0, 120, H, Ui.alpha(0x50, c.background()));
		layout();
		rail(g);
		if (!inWorld()) Ui.lockup(g, TEXT_X, 10, 14);
		hover();
		float target = rows.get(selected);
		if (diamondY < 0) diamondY = target;
		double[] s = spring(diamondY, diamondV, target, 30, dt);
		diamondY = s[0]; diamondV = s[1];
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			Ui.Rect b = boxes.get(i);
			boolean on = i == selected;
			float cy = rows.get(i);
			if (it.kind() != Kind.SMALL) {
				if (on) Ui.band(g, RAIL_X + 0.5f, cy - 9.5f, BAND_W, 19);
				float x = TEXT_X + (on ? 2 : 0);
				int col = !it.enabled() ? Ui.faint() : on ? Ui.WHITE : Ui.alpha(0xEE, 0xFFFFFF);
				float w = Ui.text(g, it.label(), x, cy - 5.6f, Ui.H1, col, Ui.TITLE);
				String hint = it.hint().get();
				if (hint != null) Ui.text(g, hint, x + w + 6, cy - 3.2f, Ui.BODY, on ? Ui.solid(c.selection()) : Ui.dim(), Ui.STRONG);
			} else {
				int col = !it.enabled() ? Ui.faint() : on ? Ui.WHITE : Ui.alpha(0xE0, 0xFFFFFF);
				Ui.text(g, it.label(), b.x() + 2, cy - 4f, Ui.BODY, col, Ui.STRONG);
				if (on) Ui.rect(g, b.x() + 2, cy + 5.2f, b.w() - 4, 1, Ui.solid(c.structure()));
			}
		}
		// The selector: a ringed diamond riding the thread.
		float dy = (float) diamondY;
		Ui.diamond(g, RAIL_X + 0.5f, dy, 12.5f, Ui.alpha(0xB0, c.shadow()));
		Ui.diamond(g, RAIL_X + 0.5f, dy, 11, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
		Ui.diamondRing(g, RAIL_X + 0.5f, dy, 11, Ui.solid(c.selection()));
		Ui.diamond(g, RAIL_X + 0.5f, dy, 4.5f, Ui.solid(c.highlight()));
		if (NoctenState.lastError() != null) Ui.text(g, NoctenState.lastError(), TEXT_X, H - 30, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
	}

	/** Row centres and hit boxes, top to bottom, as in ui/02. */
	private void layout() {
		boxes.clear();
		rows.clear();
		float y = 38, x = TEXT_X;
		Kind prev = null;
		boolean first = true;
		for (Item it : items) {
			if (it.kind() == Kind.SMALL) {
				float w = Ui.width(it.label(), Ui.STRONG, Ui.BODY) + 4;
				if (prev != Kind.SMALL) { y += 23.5f; x = TEXT_X; }
				else if (x + w > TEXT_X + 175) { y += 15; x = TEXT_X; }
				boxes.add(new Ui.Rect(x - 2, y - 7, w, 14));
				x += w + 7;
			} else {
				if (!first) y += prev == null ? 0 : prev == Kind.SMALL ? 23.5f : (items.indexOf(it) == 1 ? 25.5f : 18.5f);
				boxes.add(new Ui.Rect(RAIL_X, y - 9.5f, BAND_W, 19));
			}
			rows.add(y);
			prev = it.kind();
			first = false;
		}
	}

	/** The thread: down the left edge, a quarter bend, then along the bottom into the hotbar thread. */
	private void rail(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		int line = Ui.alpha(0xD8, c.structure()), under = Ui.alpha(0x50, c.shadow());
		float bottom = 348, r = 15, x0 = RAIL_X;
		Ui.rect(g, x0 - 0.7f, 0, 2.4f, bottom - r, under);
		Ui.rect(g, x0, 0, 1, bottom - r, line);
		for (int i = 0; i <= 40; i++) {
			double a = Math.PI / 2 * i / 40;
			float px = (float) (x0 + r - r * Math.cos(a)), py = (float) (bottom - r + r * Math.sin(a));
			Ui.rect(g, px, py, 1, 1, line);
		}
		// Along the bottom, then ease up into the hotbar thread where it is already clearly drawn (x = -110 gu).
		float cx = W / 2f, join = cx - 110, ease = 50;
		dev.caspel.nocten.core.HotbarLayout lay = new dev.caspel.nocten.core.HotbarLayout(360, NoctenState.settings().active().curvature());
		float target = (float) lay.base(-110);
		boolean world = inWorld();
		float stop = world ? join : join + 30;
		for (float x = x0 + r; x <= stop; x += 0.5f) {
			float t = Math.clamp((x - (join - ease)) / ease, 0f, 1f);
			t = t * t * (3 - 2 * t);
			float y = bottom + (target - bottom) * t;
			float fade = !world && x > join ? 1 - (x - join) / 30f : 1;
			Ui.rect(g, x, y - 0.7f, 0.5f, 2.4f, Ui.alpha(0x50 * fade / 255f, c.shadow()));
			Ui.rect(g, x, y, 0.5f, 1, Ui.alpha((0xD8 / 255f) * fade, c.structure()));
		}
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		lastMx = mx; lastMy = my;
		for (int i = 0; i < boxes.size(); i++) if (items.get(i).enabled() && boxes.get(i).hit(mx, my)) { selected = i; return; }
	}

	private void move(int d) {
		for (int n = 0; n < items.size(); n++) {
			selected = Math.floorMod(selected + d, items.size());
			if (items.get(selected).enabled()) return;
		}
	}

	@Override
	protected boolean key(int key, int mods) {
		switch (key) {
			case 265 -> move(-1);
			case 264, 258 -> move(shift(mods) && key == 258 ? -1 : 1);
			case 263 -> { if (items.get(selected).kind() == Kind.SMALL) move(-1); }
			case 262 -> { if (items.get(selected).kind() == Kind.SMALL) move(1); }
			default -> {
				if (!activate(key)) return false;
				items.get(selected).run().run();
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != 0) return false;
		for (int i = 0; i < boxes.size(); i++) {
			if (items.get(i).enabled() && boxes.get(i).hit(x, y)) {
				selected = i;
				items.get(i).run().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public void onClose() {
		if (vanilla != null) {
			HudBridge.show(Minecraft.getInstance(), null);
		} else super.onClose();
	}

	@Override
	public boolean isPauseScreen() { return vanilla != null || super.isPauseScreen(); }
}
