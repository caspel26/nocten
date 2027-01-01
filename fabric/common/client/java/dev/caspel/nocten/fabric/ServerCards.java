package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import dev.caspel.nocten.core.EchoSessions;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;

/** One local snapshot per screen. Vanilla owns the list, this screen owns only its preview textures. */
final class ServerCards {
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)
			.withZone(ZoneId.systemDefault());
	final Map<String, String> names = new LinkedHashMap<>();
	private final Map<String, byte[]> icons = new HashMap<>();
	private final Map<String, FaviconTexture> textures = new HashMap<>();
	private final Map<String, String> byName = new HashMap<>();
	private final String current;

	ServerCards() {
		Minecraft mc = Minecraft.getInstance();
		ServerData connected = mc.getCurrentServer();
		current = connected == null ? null : connected.ip;
		if (connected != null) add(connected);
		try {
			ServerList saved = new ServerList(mc);
			saved.load();
			for (int i = 0; i < saved.size(); i++) add(saved.get(i));
		} catch (RuntimeException ignored) { /* servers.dat unavailable */ }
		for (var session : NoctenState.echo())
			if (session.address() != null) names.putIfAbsent(session.address(), session.label());
		for (String address : ClientPrefs.servers().keySet()) names.putIfAbsent(address, address);
		names.forEach((address, name) -> byName.merge(name, address, (a, b) -> ""));
	}

	private void add(ServerData data) {
		names.putIfAbsent(data.ip, data.name);
		if (data.getIconBytes() != null) icons.putIfAbsent(data.ip, data.getIconBytes());
	}

	// Older Echo entries only contain the display name. Never guess between two servers.
	String address(EchoSessions.Session session) {
		if (session.address() != null) return session.address();
		String label = session.label();
		if (names.containsKey(label)) return label;
		String match = byName.get(label);
		return match == null || match.isEmpty() ? label : match;
	}

	String last(String address) {
		if (address.equals(current)) return "Connected now";
		for (var session : NoctenState.echo()) {
			if ((session.address() != null || !session.label().equals("Singleplayer")) && address(session).equals(address))
				return "Last played " + WHEN.format(Instant.ofEpochMilli(session.endedAt()));
		}
		return "No play history";
	}

	String profile(String address) {
		String id = address.equals(current) ? NoctenState.saved().activeProfile() : ClientPrefs.serverProfile(address);
		return id == null ? "Automatic" : SettingsScreen.cap(id);
	}

	void identity(GuiGraphicsExtractor g, String address, float x, float y, float width) {
		icon(g, address, x, y, 20);
		String name = names.getOrDefault(address, address);
		String detail = names.containsKey(address) ? address : "Address unavailable";
		Ui.text(g, Ui.fitLabel(name, Ui.TITLE, 1, width - 26), x + 26, y, 1, Ui.WHITE, Ui.TITLE);
		Ui.text(g, Ui.fitLabel(detail, Ui.STRONG, Ui.SMALL, width - 26), x + 26, y + 11, Ui.SMALL, Ui.dim(), Ui.STRONG);
	}

	private FaviconTexture load(String address) {
		byte[] png = icons.get(address);
		// Check the PNG signature and IHDR dimensions before native allocation.
		if (png == null || png.length < 24) return null;
		var header = java.nio.ByteBuffer.wrap(png);
		if (header.getLong(0) != 0x89504E470D0A1A0AL || header.getInt(12) != 0x49484452
				|| header.getInt(16) != 64 || header.getInt(20) != 64) return null;
		FaviconTexture texture = FaviconTexture.forServer(Minecraft.getInstance().getTextureManager(), "nocten/" + address);
		try {
			NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
			if (image.getWidth() == 64 && image.getHeight() == 64) {
				texture.upload(image); // ownership passes to vanilla
				return texture;
			}
			image.close();
		} catch (IOException | RuntimeException ignored) { /* malformed icon */ }
		texture.close();
		return null;
	}

	void icon(GuiGraphicsExtractor g, String address, float x, float y, int size) {
		if (!textures.containsKey(address)) textures.put(address, load(address));
		FaviconTexture texture = textures.get(address);
		Ui.glassShape(g, x - 1, y - 1, size + 2, size + 2, Ui.solid(Ui.glassFill()), Ui.separator());
		if (texture != null) {
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			HudBridge.favicon(g, texture.textureLocation(), size, Fx.apply(Ui.WHITE));
			g.pose().popMatrix();
		} else { // no favicon: the server line icon, in the same stroke as every other menu icon (audit #37)
			float inner = size * 0.8f;
			Ui.icon2(g, "server", x + (size - inner) / 2, y + (size - inner) / 2, inner, Ui.alpha(0.8f, Ui.fg()));
		}
	}

	void close() {
		for (var texture : textures.values()) if (texture != null) texture.close();
		textures.clear();
	}
}
