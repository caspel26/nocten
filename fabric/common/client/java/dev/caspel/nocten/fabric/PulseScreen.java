package dev.caspel.nocten.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Pulse (spec 6.5): what changed in the installed Nocten, from the changelog bundled in the mod; nothing is fetched or
 * sent. The installed version once in the header, the changes grouped under New, Improved and Fixed (empty groups left
 * out), one sentence each with a link to where the feature lives. Earlier releases follow under their own heading.
 * Opening Pulse marks the running version as seen. The list scrolls; Esc goes back.
 */
public final class PulseScreen extends Canvas {
	private static final float LEAD = 10, GAP = 5, HEAD = 18;
	private final Sheet sheet = new Sheet();
	private Ui.Rect backBox;

	/** One laid-out line of the list: a heading, or a change (its wrapped lines and its link). */
	private record Item(String heading, boolean release, List<String> lines, String link, float y, float h) {}

	private final List<Item> items = new ArrayList<>();
	private final List<Ui.Rect> linkBoxes = new ArrayList<>();
	private final List<String> linkTargets = new ArrayList<>();
	private float laidWidth = -1, contentH;

	public PulseScreen(Screen parent) {
		super("Nocten Pulse", parent);
		Pulse.markSeen();
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void backdrop(GuiGraphicsExtractor g) { Ui.veil(g, W, H, Ui.veilAlpha()); }

	/** Test hook: the headings and change sentences in order, as laid out (after the first frame). */
	public List<String> lines() {
		List<String> out = new ArrayList<>();
		for (Item i : items) out.add(i.heading() != null ? i.heading() : String.join(" ", i.lines()));
		return out;
	}

	/** Wraps the changelog for a list {@code width} wide; only when the width changes (no per-frame allocation). */
	private void layoutItems(float width) {
		if (width == laidWidth) return;
		laidWidth = width;
		items.clear();
		float y = 0;
		Map<String, List<Pulse.Change>> log = Pulse.changes();
		boolean first = true;
		for (var e : log.entrySet()) {
			boolean running = e.getKey().equals(Pulse.release());
			if (!first || !running) { // the installed release needs no heading: the header names it
				if (!first) y += 6;
				items.add(new Item((running ? "Nocten " + Pulse.version() : "Nocten " + e.getKey()), true, List.of(), null, y, HEAD));
				y += HEAD;
			}
			first = false;
			String group = null;
			for (Pulse.Change c : e.getValue()) {
				if (!c.group().equals(group)) {
					group = c.group();
					items.add(new Item(group, false, List.of(), null, y, HEAD));
					y += HEAD;
				}
				float linkW = c.link() == null ? 0 : Ui.width(c.link() + " →", Ui.STRONG, Ui.CAPTION) + 12;
				List<String> lines = Ui.wrap(c.text(), Ui.STRONG, Ui.TEXT_BODY, width - linkW);
				float h = lines.size() * LEAD + GAP;
				items.add(new Item(null, false, lines, c.link(), y, h));
				y += h;
			}
		}
		contentH = y;
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		float maxW = 440, inner = Math.min(maxW, W - 2 * margin()) - 2 * Sheet.P - 8;
		layoutItems(inner);
		float body = Math.max(90, (items.isEmpty() ? 30 : contentH) + 8);
		sheet.layout(W, H, margin(), maxW, body, true);
		float hp = enterGroup(g, GROUP_HEADER);
		sheet.draw(g, "What's new");
		sheet.headerRight(g, "Nocten " + Pulse.version());
		sheet.headerRule(g);
		leave(g, hp);
		float cp = enterGroup(g, GROUP_CONTENT);
		float left = sheet.left, right = sheet.right, top = sheet.bodyTop, h = sheet.bodyHeight() - 4;
		linkBoxes.clear();
		linkTargets.clear();
		if (items.isEmpty()) Ui.text(g, "This build has no changelog.", left, Ui.capTop(top + 8, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.STRONG);
		Scroll sc = scrollArea("changes");
		float off = sc.begin(this, g, left, top, right - left, h, contentH, 16);
		for (Item it : items) {
			float y = top + it.y() - off;
			if (y + it.h() < top - 20 || y > top + h + 20) continue;
			if (it.heading() != null) {
				if (it.release()) Sheet.heading(g, it.heading(), left, y + 8);
				else Ui.text(g, it.heading(), left, Ui.capTop(y + 8, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
				continue;
			}
			float ly = y;
			for (String l : it.lines()) { Ui.text(g, l, left, Ui.capTop(ly + 5, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG); ly += LEAD; }
			if (it.link() != null && reachable(it.link())) {
				String s = it.link() + " →";
				float lw = Ui.width(s, Ui.STRONG, Ui.CAPTION);
				Ui.Rect b = new Ui.Rect(right - lw - 3, y - 1, lw + 6, 12);
				boolean hot = b.hit(mx, my) && sc.visible(mx, my);
				Ui.quietFill(g, b, hot, pressed(b));
				Ui.textRight(g, s, right, Ui.capTop(y + 5, Ui.CAPTION), Ui.CAPTION, hot ? Ui.ink() : Ui.link(), Ui.STRONG);
				linkBoxes.add(b);
				linkTargets.add(it.link());
			}
		}
		sc.end(g, Ui.surface());
		sheet.footerRule(g);
		backBox = sheet.back(g, mx, my);
		sheet.footerNote(g, "Included with Nocten", right);
		leave(g, cp);
	}

	/** Whether a change's link can open from here (HUD Studio and Waypoints need a world). */
	private static boolean reachable(String link) {
		boolean world = net.minecraft.client.Minecraft.getInstance().player != null;
		return switch (link) {
			case "Theme", "Prism", "Echo" -> true;
			case "HUD Studio", "Waypoints" -> world;
			default -> SettingsScreen.hasPage(link);
		};
	}

	/** The screen a change links to (only asked for after {@link #reachable}). */
	private Screen target(String link) {
		return switch (link) {
			case "Theme" -> new ThemeScreen(this);
			case "Prism" -> new PrismScreen(this);
			case "HUD Studio" -> new StudioScreen(this);
			case "Waypoints" -> new WaypointsScreen(this);
			case "Echo" -> new EchoScreen(this);
			default -> new SettingsScreen(this).category(link);
		};
	}

	@Override
	protected boolean key(int key, int mods) {
		Scroll sc = scrollArea("changes");
		if (sc.key(key, Fx.millis())) return true;
		switch (key) {
			case 265 -> sc.list.wheel(1, 16, false, Fx.millis());
			case 264 -> sc.list.wheel(-1, 16, false, Fx.millis());
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		Scroll sc = scrollArea("changes");
		for (int i = 0; i < linkBoxes.size(); i++) if (linkBoxes.get(i).hit(x, y) && sc.visible(x, y)) {
			if (reachable(linkTargets.get(i))) { Fx.sound(Fx.Sound.CLICK); open(target(linkTargets.get(i))); }
			return true;
		}
		return false;
	}
}
