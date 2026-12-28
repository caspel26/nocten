package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.PrismMix;
import dev.caspel.nocten.core.PrismStore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;

/**
 * Prism at run time. Presets live in config/nocten-prism.properties (core {@link PrismStore}). When the client reloads
 * its resources, {@link #apply} turns the selected packs into the active mix: packs taken out are not loaded, packs put
 * in are opened from the repository, the order follows the mix, and assets of a kind are hidden in packs above the pack
 * chosen for that kind (see {@link FilteredPack}).
 *
 * <p>What is touched: only the in-memory list of opened packs handed to the resource manager. The repository's
 * selection, {@code options.txt} ({@code resourcePacks}, {@code incompatibleResourcePacks}) and every pack file stay
 * exactly as they were; removing Nocten, or choosing an empty mix, gives back the game's own result on the next reload.
 */
public final class PrismRuntime {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nocten-prism.properties");
	private static PrismStore store;
	/** The mix the loaded resources were built with (null: the game's own list). */
	private static PrismMix applied;
	private static String lastServer = "";
	static String lastError;

	private PrismRuntime() {}

	static PrismStore store() {
		if (store == null) {
			try { store = PrismStore.load(FILE); }
			catch (IOException e) { store = new PrismStore(); lastError = "Could not read Prism presets: " + e.getMessage(); }
		}
		return store;
	}

	static void save() {
		try { store().save(FILE); lastError = null; } catch (IOException e) { lastError = "Could not save Prism presets: " + e.getMessage(); }
	}

	/** Back to a single empty "Everyday" preset, saved (used by the game test to leave the player's packs as found). */
	public static void reset() { store = new PrismStore(); save(); }

	/** The server address this client is connected to, or null (single player, menus). */
	static String server() {
		var sd = Minecraft.getInstance().getCurrentServer();
		return sd == null ? null : sd.ip;
	}

	/** The mix in effect: this server's preset when "Only on this server" chose one, otherwise the active preset. */
	static PrismMix effective() {
		PrismStore s = store();
		String fixed = s.server(server());
		PrismMix m = fixed == null ? null : s.preset(fixed);
		return m != null ? m : s.active();
	}

	/** True when the resources on screen were not built with the mix in effect (Prism shows "Reload to apply"). */
	static boolean needsReload() {
		PrismMix e = effective();
		return applied == null ? !e.isEmpty() : !sameEffect(applied, e);
	}

	private static boolean sameEffect(PrismMix a, PrismMix b) {
		return a.out().equals(b.out()) && a.in().equals(b.in()) && a.order().equals(b.order()) && a.choices().equals(b.choices());
	}

	/** The client's real resource reload (the same as F3+T). */
	static void reload() { Minecraft.getInstance().reloadResourcePacks(); }

	/** Called every frame by the HUD: joining or leaving a server with its own mix reloads with that mix. */
	static void tick() {
		String now = String.valueOf(server());
		if (now.equals(lastServer)) return;
		lastServer = now;
		if (store != null && needsReload() && store().server(server()) != null) reload();
	}

	// ---- the pack list ----

	/** Packs that Prism never hides or moves: the game itself, server packs and mod resources. */
	static boolean locked(Pack p) {
		return p.isRequired() || p.isFixedPosition() || isServer(p) || isMod(p);
	}

	static boolean isServer(Pack p) { return p.getPackSource() == PackSource.SERVER || p.getId().startsWith("server/") || p.getId().startsWith("download/"); }

	static boolean isMod(Pack p) {
		String id = p.getId();
		return id.startsWith("fabric") || p.getTitle().getString().startsWith("Fabric Mod");
	}

	static List<String> selectedIds(PackRepository repo) {
		List<String> out = new ArrayList<>();
		for (Pack p : repo.getSelectedPacks()) out.add(p.getId());
		return out;
	}

	static Set<String> lockedIds(PackRepository repo) {
		Set<String> out = new HashSet<>();
		for (Pack p : repo.getAvailablePacks()) if (locked(p)) out.add(p.getId());
		for (Pack p : repo.getSelectedPacks()) if (locked(p)) out.add(p.getId());
		return out;
	}

	/** The mixin's entry point. Returns {@code opened} itself when there is nothing to change or anything goes wrong. */
	public static List<PackResources> apply(PackRepository repo, List<PackResources> opened) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getResourcePackRepository() != repo) return opened; // data packs, or too early
		List<PackResources> extra = new ArrayList<>(); // opened here for packs the mix puts in
		try {
			PrismMix mix = effective();
			if (mix.isEmpty()) { applied = null; return opened; }
			List<String> selected = selectedIds(repo);
			Set<String> locked = lockedIds(repo);
			List<String> inUse = mix.inUse(selected, locked, new HashSet<>(repo.getAvailableIds()));
			// Group the opened resources by the selected pack they came from (a pack may open several).
			Map<String, List<PackResources>> groups = new LinkedHashMap<>();
			String owner = null;
			for (PackResources r : opened) {
				if (selected.contains(r.packId())) owner = r.packId();
				groups.computeIfAbsent(owner == null ? r.packId() : owner, k -> new ArrayList<>()).add(r);
			}
			var hidden = mix.hidden(inUse, locked);
			List<PackResources> out = new ArrayList<>();
			// Resources opened before any selected pack keep their place at the bottom.
			for (var e : groups.entrySet()) if (!selected.contains(e.getKey()) && !inUse.contains(e.getKey())) out.addAll(e.getValue());
			for (String id : inUse) {
				List<PackResources> rs = groups.get(id);
				if (rs == null) { // put in by the mix: open it from the repository
					Pack p = repo.getPack(id);
					if (p == null) continue;
					rs = new ArrayList<>();
					try (var stream = p.open()) { stream.forEach(rs::add); }
					extra.addAll(rs);
				}
				Set<PrismMix.Kind> hide = hidden.get(id);
				for (PackResources r : rs) out.add(hide == null || hide.isEmpty() ? r : new FilteredPack(r, hide));
			}
			// Taken out: close what was opened for nothing.
			for (var e : groups.entrySet()) if (selected.contains(e.getKey()) && !inUse.contains(e.getKey())) e.getValue().forEach(PackResources::close);
			applied = mix;
			return out;
		} catch (RuntimeException e) {
			lastError = "Prism mix not applied: " + e.getMessage();
			applied = null;
			for (PackResources r : extra) closeQuietly(r); // the game gets its own list back; what Prism opened is closed
			return opened;
		}
	}

	/**
	 * Runs {@code body} on every resource a pack opens (its main resources and its overlays) and closes each one, even
	 * when {@code body} throws for one of them. {@link Pack#open()} opens all of them before the stream is returned, so
	 * stopping at the first failure would leave the rest open. The first failure is rethrown once all are closed.
	 */
	static void eachResource(Pack p, java.util.function.Consumer<PackResources> body) {
		RuntimeException[] failed = {null};
		try (var stream = p.open()) {
			stream.forEach(r -> {
				try {
					if (failed[0] == null) body.accept(r);
				} catch (RuntimeException e) {
					failed[0] = e;
				} finally {
					closeQuietly(r);
				}
			});
		}
		if (failed[0] != null) throw failed[0];
	}

	static void closeQuietly(PackResources r) {
		try { r.close(); } catch (RuntimeException ignored) { /* already unusable */ }
	}
}
