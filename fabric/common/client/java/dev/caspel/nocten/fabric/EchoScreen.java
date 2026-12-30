package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.EchoSessions;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Echo in the layout of ui/06-pulse.png: your recent play sessions on a thread, the
 * focused one described underneath, and the list below. Stored in config/nocten-echo.properties, never sent anywhere.
 * Left/Right move along the thread; C (or Clear) clears the history, with Undo.
 */
public final class EchoScreen extends Canvas {
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final int SHOWN = 12;
	private int focus;
	private Ui.Rect clearBox, backBox;
	private final Ui.Rect[] rows = new Ui.Rect[SHOWN];
	private final float[] nodes = new float[SHOWN];

	public EchoScreen() { this(null); }

	public EchoScreen(Screen parent) { super("Nocten Echo", parent); }

	private static boolean local(EchoSessions.Session e) { return e.address() == null && "Singleplayer".equals(e.label()); }
	private static long start(EchoSessions.Session e) { return e.startedAt(); }
	private static final float AXIS = 79;

	private static String duration(EchoSessions.Session e) {
		long min = Math.max(0, e.durationMs() / 60000);
		return min < 1 ? "under a minute" : min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
	}

	/** Clears the history with an Undo toast (Ctrl+Z or a click), so one key press is never final. */
	private void clear() {
		var before = List.copyOf(NoctenState.echo());
		if (before.isEmpty()) return;
		NoctenState.echoClear();
		toast("History cleared", () -> NoctenState.echoRestore(before));
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, (int) (Ui.veilAlpha() * reveal(0, 0, 0, Ui.PANEL_MS)));
		List<EchoSessions.Session> list = NoctenState.echo();
		int n = Math.min(SHOWN, list.size());
		focus = Math.clamp(focus, 0, Math.max(0, n - 1));
		float left = Math.max(40, (W - 560) / 2), right = W - left;
		float hp = enterFrame(g);
		Ui.page(g, "Echo", left, right, 344);
		float tw = Ui.section(g, n == 0 ? "No sessions yet" : "Last sessions", left, 43);
		float x = left + tw + 10;
		if (!list.isEmpty()) {
			x += Ui.text(g, list.size() + (list.size() == 1 ? " session" : " sessions"), x, 45, 1f, Ui.dim(), Ui.STRONG) + 10;
			float cw = Ui.width("Clear", Ui.STRONG, Ui.BODY);
			clearBox = new Ui.Rect(x - 3, 41, cw + 11 + Ui.width("C", Ui.STRONG, Ui.BODY), 14);
			Ui.actionLink(g, "Clear", x, 45.6f, Ui.BODY, clearBox.hit(mx, my));
			Ui.keycap(g, x + cw + 5, 45.6f, "C", null);
		} else clearBox = null;
		if (W > 470) Ui.textRight(g, "Kept on this computer only", right, 45.6f, Ui.BODY, Ui.dim(), Ui.STRONG);

		long now = System.currentTimeMillis();
		long age = n == 0 ? 0 : Math.max(0, now - start(list.get(n - 1)));
		long span = Math.max(3600_000L, age + age / 10);
		long from = now - span, longest = 1;
		float width = right - left;
		Ui.rect(g, left, AXIS - Ui.hair(g, 0.5f) / 2, width, Ui.hair(g, 0.5f), HudExtras.threadInk(Ui.link()));
		// Reserve a node diameter for near-simultaneous joins, keeping the newest at its true time.
		float step = Math.min(13, width / SHOWN);
		for (int i = 0; i < n; i++) {
			var e = list.get(i);
			longest = Math.max(longest, e.durationMs());
			float x0 = left + width * ((start(e) - from) / (float) span);
			nodes[i] = Math.clamp(x0, left + step * (n - i - 1), i == 0 ? right : nodes[i - 1] - step);
			Ui.timelineNode(g, nodes[i], AXIS, i == focus);
		}
		Ui.text(g, (span < 86400000L ? WHEN : DAY).format(Instant.ofEpochMilli(from)), left, 89, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.textRight(g, "Now", right, 89, Ui.BODY, Ui.dim(), Ui.STRONG);
		if (n == 0) Ui.paragraph(g, "Sessions appear here after you leave a world or server.", left, 118, 1, width, 12, Ui.WHITE, Ui.STRONG);
		boolean wide = width >= 360;
		if (n > 0) {
			var entry = list.get(focus);
			Ui.card(g, left - 4, 102, width + 8, 30, false);
			if (local(entry)) {
				Ui.section(g, "Local world", left + 6, 112);
				Ui.chip(g, "Singleplayer", right - 86, 117, 82, false, "world");
			} else {
				ServerCards cards = serverCards();
				String address = cards.address(entry);
				cards.identity(g, address, left + 4, 107, width - (wide ? 212 : 96));
				if (wide) Ui.chip(g, cards.last(address), right - 210, 117, 124, false, "clock");
				String profile = entry.profile() == null ? cards.profile(address) : SettingsScreen.cap(entry.profile());
				Ui.chip(g, profile, right - 88, 117, 84, true, "shift");
			}
		}
		float bar = wide ? Math.min(86, width * 0.16f) : 0;
		float durationEnd = right - (wide ? bar + 12 : 0);
		float dateEnd = durationEnd - 72;
		for (int i = 0; i < n; i++) {
			var e = list.get(i);
			float cy = 144 + i * 15;
			boolean on = i == focus;
			rows[i] = new Ui.Rect(left - 5, cy - 7.5f, width + 10, 15);
			// focus: the backlight; hover: a faint lift
			Ui.backlight(g, left - 4, cy, width + 8, 14, anim("rowLight" + i, on ? 1 : 0, 180, false));
			if (!on && rows[i].hit(mx, my)) Ui.glassShape(g, left - 4, cy - 7, width + 8, 14, Ui.alpha(0x14, c.selection()), 0);
			boolean local = local(e);
			float nameEnd = dateEnd - (wide ? 137 : 73);
			String name = local ? "Local world" : serverCards().names.getOrDefault(serverCards().address(e), e.label());
			if (local) Ui.glyph(g, "world", left + 1, cy, 10, on ? 1 : 0, true);
			else serverCards().icon(g, serverCards().address(e), left + 1, cy - 5, 10);
			Ui.text(g, Ui.fitLabel(name, Ui.STRONG, Ui.BODY, nameEnd - left - 16),
					left + 16, cy - 4, Ui.BODY, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			if (wide) {
				String badge = local ? "Singleplayer" : e.profile() == null ? "Server" : SettingsScreen.cap(e.profile());
				Ui.chip(g, badge, nameEnd + 5, cy, 60, false);
				Ui.rect(g, right - bar, cy - 1, bar, 2, Ui.alpha(42, c.structure()));
				Ui.rect(g, right - bar, cy - 1, Math.max(1, bar * e.durationMs() / longest), 2, on ? Ui.WHITE : Ui.link());
			}
			Ui.textRight(g, WHEN.format(Instant.ofEpochMilli(start(e))), dateEnd, cy - 4, Ui.BODY, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, duration(e), durationEnd, cy - 4, Ui.BODY, on ? Ui.link() : Ui.WHITE, Ui.STRONG);
		}
		backBox = Ui.backLink(g, left, 324, mx, my);
		leave(g, hp);
	}

	@Override
	protected boolean key(int key, int mods) {
		int n = Math.min(SHOWN, NoctenState.echo().size());
		switch (key) {
			case 67 -> clear();
			case 90 -> { if (ctrl(mods)) undoToast(); else return false; }
			case 263, 264 -> focus = Math.min(Math.max(0, n - 1), focus + 1);
			case 262, 265 -> focus = Math.max(0, focus - 1);
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		int n = Math.min(SHOWN, NoctenState.echo().size());
		if (clearBox != null && clearBox.hit(x, y)) { clear(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		for (int i = 0; i < n; i++) {
			if (rows[i] != null && (rows[i].hit(x, y) || Math.abs(y - AXIS) <= 7 && Math.abs(x - nodes[i]) <= 6)) {
				focus = i;
				return true;
			}
		}
		return false;
	}
}
