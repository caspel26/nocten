package dev.caspel.nocten.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

/**
 * Every waypoint on this computer, for every world, in config/nocten-waypoints.properties. At most {@link #CAPACITY}
 * waypoints in total; one automatic Death waypoint per world (a new death moves it). Writes are atomic (temp file,
 * then move). Reading is forgiving: a bad line is skipped and counted; a file that cannot be read at all is moved
 * aside to {@code <file>.bak-<timestamp>} and the store starts empty, so a damaged file never blocks the game or gets overwritten
 * without a copy.
 *
 * <p>One waypoint per property: {@code wp.<n>=world|dimension|x|y|z|colour|flags|name}, where {@code \} and {@code |}
 * inside a field are escaped as {@code \\} and {@code \|} ({@link #escape}).
 */
public final class WaypointStore {
	public static final int VERSION = 1, CAPACITY = 200;
	private final List<Waypoint> list = new ArrayList<>();
	private final List<Waypoint> view = Collections.unmodifiableList(list);

	/** What {@link #load} found: the store, how many lines it skipped, and the backup made of an unreadable file. */
	public record Loaded(WaypointStore store, int skipped, Path backup) {}

	public List<Waypoint> all() { return view; }
	public int size() { return list.size(); }
	public boolean full() { return list.size() >= CAPACITY; }
	public Waypoint get(int i) { return list.get(i); }

	/** Indices of the waypoints of {@code world}, in the order they were made. */
	public List<Integer> inWorld(String world) {
		List<Integer> out = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) if (list.get(i).world().equals(world)) out.add(i);
		return out;
	}

	/** Adds a waypoint at the end. Returns false (and adds nothing) when the store is full. */
	public boolean add(Waypoint w) {
		if (full()) return false;
		list.add(w);
		return true;
	}

	/** Puts a removed waypoint back where it was (Undo). Returns false when full. */
	public boolean insert(int index, Waypoint w) {
		if (full()) return false;
		list.add(Math.clamp(index, 0, list.size()), w);
		return true;
	}

	public Waypoint remove(int index) { return list.remove(index); }

	public void set(int index, Waypoint w) { list.set(index, w); }

	/**
	 * Records a death: the world's Death waypoint moves to the new spot (and becomes visible), or a new one is made.
	 * Returns its index, or -1 when the store is full and the world had none.
	 */
	public int death(String world, String dimension, int x, int y, int z) {
		for (int i = 0; i < list.size(); i++) {
			Waypoint w = list.get(i);
			if (w.death() && w.world().equals(world)) {
				list.set(i, new Waypoint(world, dimension, x, y, z, w.colour(), true, true, w.name()));
				return i;
			}
		}
		if (full()) return -1;
		list.add(new Waypoint(world, dimension, x, y, z, 0, true, true, "Death"));
		return list.size() - 1;
	}

	/** "Waypoint N" with N one more than the highest such number already used in {@code world}. */
	public String nextName(String world) {
		int max = 0;
		for (Waypoint w : list) {
			if (!w.world().equals(world) || !w.name().startsWith("Waypoint ")) continue;
			try { max = Math.max(max, Integer.parseInt(w.name().substring(9).strip())); } catch (NumberFormatException ignored) { /* a custom name */ }
		}
		return "Waypoint " + (max + 1);
	}

	/** The palette colour for the next waypoint of {@code world}: the one after the newest waypoint's colour. */
	public int nextColour(String world) {
		for (int i = list.size() - 1; i >= 0; i--) {
			Waypoint w = list.get(i);
			if (w.world().equals(world) && !w.death()) return (w.colour() + 1) % Waypoint.COLOURS;
		}
		return 0;
	}

	// ---- fields ----
	public static String escape(String s) {
		StringBuilder b = new StringBuilder(s.length() + 4);
		for (int i = 0; i < s.length(); i++) {
			char ch = s.charAt(i);
			if (ch == '\\' || ch == '|') b.append('\\');
			b.append(ch);
		}
		return b.toString();
	}

	/** Splits on unescaped {@code |} and unescapes each field. A trailing lone backslash is kept as is. */
	public static List<String> split(String line) {
		List<String> out = new ArrayList<>();
		StringBuilder cur = new StringBuilder();
		for (int i = 0; i < line.length(); i++) {
			char ch = line.charAt(i);
			if (ch == '\\' && i + 1 < line.length()) { cur.append(line.charAt(++i)); continue; }
			if (ch == '|') { out.add(cur.toString()); cur.setLength(0); continue; }
			cur.append(ch);
		}
		out.add(cur.toString());
		return out;
	}

	static String encode(Waypoint w) {
		int flags = (w.visible() ? 1 : 0) | (w.death() ? 2 : 0);
		return escape(w.world()) + "|" + escape(w.dimension()) + "|" + w.x() + "|" + w.y() + "|" + w.z() + "|" + w.colour() + "|" + flags + "|" + escape(w.name());
	}

	/** One waypoint from its stored form, or null when the line is not a valid waypoint. */
	static Waypoint decode(String line) {
		if (line == null || line.length() > 1024) return null;
		List<String> f = split(line);
		if (f.size() != 8 || f.get(0).isBlank() || f.get(1).isBlank()) return null;
		try {
			long x = Long.parseLong(f.get(2).strip()), y = Long.parseLong(f.get(3).strip()), z = Long.parseLong(f.get(4).strip());
			if (Math.abs(x) > Waypoint.COORD_MAX || Math.abs(z) > Waypoint.COORD_MAX || Math.abs(y) > 4096) return null;
			int colour = Integer.parseInt(f.get(5).strip()), flags = Integer.parseInt(f.get(6).strip());
			if (colour < 0 || colour >= Waypoint.COLOURS || flags < 0 || flags > 3) return null;
			return new Waypoint(f.get(0), f.get(1), (int) x, (int) y, (int) z, colour, (flags & 1) != 0, (flags & 2) != 0, f.get(7));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	// ---- file ----
	/** Set when the file on disk could not be read and nothing was moved aside, or it is from a newer Nocten: {@link #save} then refuses. */
	private boolean readOnly;
	public boolean readOnly() { return readOnly; }

	public static Loaded load(Path file) {
		WaypointStore s = new WaypointStore();
		Properties data = new Properties();
		try (InputStream in = Files.newInputStream(file)) {
			data.load(in);
		} catch (NoSuchFileException missing) {
			return new Loaded(s, 0, null);
		} catch (IOException | IllegalArgumentException unreadable) {
			return unusable(s, file);
		}
		String v = data.getProperty("version", "").strip();
		try {
			if (Integer.parseInt(v) > VERSION) { s.readOnly = true; return new Loaded(s, 0, null); }
		} catch (NumberFormatException notANumber) { /* handled below */ }
		if (!v.equals(Integer.toString(VERSION))) return unusable(s, file);
		int skipped = 0;
		// stored in order wp.0, wp.1, ...; gaps and bad lines are skipped, never more than CAPACITY are kept
		List<Integer> idx = new ArrayList<>();
		for (String k : data.stringPropertyNames()) {
			if (!k.startsWith("wp.")) continue;
			try { idx.add(Integer.parseInt(k.substring(3))); } catch (NumberFormatException e) { skipped++; }
		}
		Collections.sort(idx);
		java.util.Set<String> deathWorlds = new java.util.HashSet<>();
		for (int i : idx) {
			Waypoint w = decode(data.getProperty("wp." + i));
			if (w == null || s.full() || (w.death() && !deathWorlds.add(w.world()))) { skipped++; continue; }
			s.list.add(w);
		}
		return new Loaded(s, skipped, null);
	}

	/** An unreadable file is moved aside to a timestamped backup; when that fails the store is read-only so the file survives. */
	private static Loaded unusable(WaypointStore s, Path file) {
		Path bak = AtomicFiles.moveAside(file);
		if (bak == null) s.readOnly = true;
		return new Loaded(s, 0, bak);
	}

	public void save(Path file) throws IOException {
		if (readOnly) throw new IOException("the waypoints file could not be read safely, so it is left untouched");
		Properties data = new Properties();
		data.setProperty("version", Integer.toString(VERSION));
		for (int i = 0; i < Math.min(CAPACITY, list.size()); i++) data.setProperty("wp." + i, encode(list.get(i)));
		AtomicFiles.write(file, ".nocten-waypoints-", out -> data.store(out, "Nocten waypoints (local only, never sent anywhere)"));
	}
}
