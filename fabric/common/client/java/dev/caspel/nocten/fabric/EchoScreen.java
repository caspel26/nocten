package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.EchoSessions;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Echo (spec 6.6): your recent play sessions, newest first, grouped by day. Each row is a session as it was recorded:
 * the world or server, where it was played, when it started and how long it lasted ({@code 42 s}, {@code 12 min},
 * {@code 1 h 05}). The selected session unfolds in place with the server's address, the profile and the exact duration;
 * a server session can be rejoined through Minecraft's own connection screen when you are not in a world. Clear history
 * asks nothing and offers Undo. Stored in config/nocten-echo.properties, never sent anywhere.
 */
public final class EchoScreen extends Canvas {
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final float ROW = 18, OPEN = 30, HEAD = 18;
	private final Sheet sheet = new Sheet();
	private int focus;
	private Ui.Rect clearBox, backBox, rejoinBox;
	private final List<Ui.Rect> rows = new ArrayList<>();
	/** The laid-out list: for each entry either a day heading (session -1) or a session index, and its y. */
	private final List<String> headings = new ArrayList<>();
	private final List<int[]> entries = new ArrayList<>();
	private int laidCount = -1;
	private long laidFirst, laidDay;
	private String countLabel = "";

	public EchoScreen() { this(null); }

	public EchoScreen(Screen parent) { super("Nocten Echo", parent); }

	/** Test hooks: the selected session, the day headings as laid out, and the centre of the Clear history button. */
	public int selected() { return focus; }
	public List<String> days() { return List.copyOf(headings); }
	public float[] clearPoint() { return clearBox == null ? null : new float[] {clearBox.x() + clearBox.w() / 2, clearBox.y() + clearBox.h() / 2}; }

	private static boolean local(EchoSessions.Session e) { return e.address() == null && "Singleplayer".equals(e.label()); }

	/** {@code 42 s}, {@code 12 min}, {@code 1 h 05} (spec 6.6). */
	static String duration(long ms) {
		long s = Math.max(0, ms / 1000);
		if (s < 60) return s + " s";
		long min = s / 60;
		if (min < 60) return min + " min";
		return (min / 60) + " h " + String.format(Locale.ROOT, "%02d", min % 60);
	}

	/** The exact length, for the unfolded row: {@code 12 min 4 s}. */
	private static String exact(long ms) {
		long s = Math.max(0, ms / 1000), h = s / 3600, m = s % 3600 / 60, sec = s % 60;
		if (h > 0) return h + " h " + m + " min";
		return m > 0 ? m + " min " + sec + " s" : sec + " s";
	}

	/** Clears the history with an Undo toast (Ctrl+Z or a click), so one key press is never final. */
	private void clear() {
		var before = List.copyOf(NoctenState.echo());
		if (before.isEmpty()) return;
		NoctenState.echoClear();
		Fx.sound(Fx.Sound.OFF);
		toast("History cleared", () -> NoctenState.echoRestore(before));
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void backdrop(GuiGraphicsExtractor g) { Ui.veil(g, W, H, Ui.veilAlpha()); }

	/** Groups the sessions by local day; only when the list or the day changes. */
	private float layoutList(List<EchoSessions.Session> list) {
		long today = LocalDate.now().toEpochDay();
		long first = list.isEmpty() ? 0 : list.get(0).startedAt();
		if (list.size() != laidCount || first != laidFirst || today != laidDay) {
			laidCount = list.size();
			laidFirst = first;
			laidDay = today;
			headings.clear();
			entries.clear();
			long day = Long.MIN_VALUE;
			for (int i = 0; i < list.size(); i++) {
				LocalDate d = Instant.ofEpochMilli(list.get(i).startedAt()).atZone(ZoneId.systemDefault()).toLocalDate();
				if (d.toEpochDay() != day) {
					day = d.toEpochDay();
					headings.add(day == today ? "Today" : day == today - 1 ? "Yesterday" : DAY.format(d));
					entries.add(new int[] {-1, headings.size() - 1});
				}
				entries.add(new int[] {i, 0});
			}
			countLabel = list.isEmpty() ? "" : list.size() + (list.size() == 1 ? " session" : " sessions");
		}
		float h = 0;
		for (int[] e : entries) h += e[0] < 0 ? HEAD : e[0] == focus ? OPEN : ROW;
		return h;
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		List<EchoSessions.Session> list = NoctenState.echo();
		focus = Math.clamp(focus, 0, Math.max(0, list.size() - 1));
		float contentH = layoutList(list);
		sheet.layout(W, H, margin(), 480, Math.max(84, contentH + 6), true);
		float hp = enterGroup(g, GROUP_HEADER);
		sheet.draw(g, "Echo");
		if (!countLabel.isEmpty()) sheet.headerRight(g, countLabel);
		sheet.headerRule(g);
		leave(g, hp);
		float cp = enterGroup(g, GROUP_CONTENT);
		float left = sheet.left, right = sheet.right, top = sheet.bodyTop, h = sheet.bodyHeight() - 2;
		rows.clear();
		rejoinBox = null;
		if (list.isEmpty()) {
			Ui.text(g, "Your next session will appear here.", left, Ui.capTop(top + 10, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			Ui.text(g, "Echo records each world or server you play, on this computer only.", left, Ui.capTop(top + 24, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		}
		Scroll sc = scrollArea("sessions");
		if (keyboard) {
			float fy = 0;
			for (int[] e : entries) { if (e[0] == focus) { sc.reveal(fy, fy + OPEN); break; } fy += e[0] < 0 ? HEAD : ROW; }
		}
		float off = sc.begin(this, g, left - 4, top, right - left + 8, h, contentH, ROW);
		boolean wide = right - left >= 360;
		float durEnd = right - 2, timeEnd = durEnd - 52, kindX = timeEnd - 118;
		float y = top - off;
		for (int[] e : entries) {
			if (e[0] < 0) {
				if (y > top - HEAD && y < top + h) Ui.text(g, headings.get(e[1]), left, Ui.capTop(y + HEAD / 2 + 1, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
				y += HEAD;
				continue;
			}
			int i = e[0];
			boolean on = i == focus;
			float rh = on ? OPEN : ROW;
			Ui.Rect rr = new Ui.Rect(left - 4, y + 1, right - left + 8, rh - 2);
			while (rows.size() <= i) rows.add(null);
			rows.set(i, rr);
			if (y + rh < top - 4 || y > top + h + 4) { y += rh; continue; }
			var s = list.get(i);
			boolean hot = rr.hit(mx, my) && sc.visible(mx, my);
			Ui.hoverFill(g, rr.x(), rr.y(), rr.w(), rr.h(), pressed(rr) ? 1.6f : hot || on && keyboard ? 1 : 0);
			if (on) Ui.selectBar(g, left - 3, y + ROW / 2, 1);
			ring(g, "row", rr, on);
			float cy = y + ROW / 2;
			boolean isLocal = local(s);
			String address = isLocal ? null : serverCards().address(s);
			String name = isLocal ? "Local world" : serverCards().names.getOrDefault(address, s.label());
			if (isLocal) Ui.glyph(g, "world", left + 1, cy, 9, on ? 1 : 0, true);
			else serverCards().icon(g, address, left + 1, cy - 4.5f, 9);
			float nameEnd = wide ? kindX - 8 : timeEnd - 8;
			Ui.text(g, Ui.fitLabel(name, Ui.TITLE, Ui.TEXT_BODY, nameEnd - left - 16), left + 16, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, on ? Ui.ink() : Ui.dim(), Ui.TITLE);
			if (wide) Ui.text(g, isLocal ? "Singleplayer" : "Server", kindX, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, TIME.format(Instant.ofEpochMilli(s.startedAt())), timeEnd, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, duration(s.durationMs()), durEnd, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			if (on) { // the unfolded line: where, with which profile, and for exactly how long
				float dy = y + ROW + 4;
				StringBuilder d = new StringBuilder();
				if (!isLocal) { if (serverCards().names.containsKey(address) && !address.equals(name)) d.append(address); else d.append("Server"); }
				else d.append("Singleplayer");
				if (s.profile() != null) d.append(" · ").append(SettingsScreen.cap(s.profile()));
				d.append(" · ").append(TIME.format(Instant.ofEpochMilli(s.startedAt()))).append(" to ").append(TIME.format(Instant.ofEpochMilli(s.endedAt())))
					.append(" · ").append(exact(s.durationMs()));
				float dw = right - left - 16;
				if (!isLocal && canRejoin(address)) {
					float rw = Ui.width("Rejoin", Ui.STRONG, Ui.CAPTION);
					rejoinBox = new Ui.Rect(durEnd - rw - 3, dy - 6, rw + 6, 12);
					boolean rh2 = rejoinBox.hit(mx, my) && sc.visible(mx, my);
					Ui.quietFill(g, rejoinBox, rh2, pressed(rejoinBox));
					Ui.textRight(g, "Rejoin", durEnd, Ui.capTop(dy, Ui.CAPTION), Ui.CAPTION, rh2 ? Ui.ink() : Ui.link(), Ui.STRONG);
					dw -= rw + 12;
				}
				Ui.text(g, Ui.fitLabel(d.toString(), Ui.STRONG, Ui.CAPTION, dw), left + 16, Ui.capTop(dy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
				narrateFocus(name + ", " + duration(s.durationMs()));
			}
			y += rh;
		}
		sc.end(g, Ui.surface());
		sheet.footerRule(g);
		backBox = sheet.back(g, mx, my);
		ring(g, "back", backBox, false);
		clearBox = list.isEmpty() ? null : sheet.button(g, "Clear history", right, false, true, mx, my, clearBox != null && pressed(clearBox));
		leave(g, cp);
	}

	/** A server session can be rejoined from outside a world, when its address is a valid one. */
	private static boolean canRejoin(String address) {
		return address != null && Minecraft.getInstance().level == null && net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(address);
	}

	/** Minecraft's normal connection flow (its connecting screen, its errors), returning here on failure. */
	private void rejoin(EchoSessions.Session s) {
		String address = serverCards().address(s);
		if (!canRejoin(address)) return;
		Minecraft mc = Minecraft.getInstance();
		var data = new net.minecraft.client.multiplayer.ServerData(serverCards().names.getOrDefault(address, s.label()), address,
			net.minecraft.client.multiplayer.ServerData.Type.OTHER);
		Fx.sound(Fx.Sound.CLICK);
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(this, mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address), data, false, null);
	}

	@Override
	protected boolean key(int key, int mods) {
		var list = NoctenState.echo();
		int n = list.size();
		if (ctrl(mods) && key == 'Z') { undoToast(); return true; }
		switch (key) {
			case 'C' -> clear();
			case 265 -> focus = Math.max(0, focus - 1);
			case 264 -> focus = Math.min(Math.max(0, n - 1), focus + 1);
			case 268 -> focus = 0;
			case 269 -> focus = Math.max(0, n - 1);
			case 257, 335 -> { if (focus < n && !local(list.get(focus))) rejoin(list.get(focus)); }
			default -> { return scrollArea("sessions").key(key, Fx.millis()); }
		}
		keyboard = true;
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		var list = NoctenState.echo();
		if (clearBox != null && clearBox.hit(x, y)) { clear(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		Scroll sc = scrollArea("sessions");
		if (rejoinBox != null && rejoinBox.hit(x, y) && sc.visible(x, y) && focus < list.size()) { rejoin(list.get(focus)); return true; }
		for (int i = 0; i < Math.min(rows.size(), list.size()); i++) {
			Ui.Rect r = rows.get(i);
			if (r != null && r.hit(x, y) && sc.visible(x, y)) { focus = i; Fx.sound(Fx.Sound.CLICK); return true; }
		}
		return false;
	}
}
