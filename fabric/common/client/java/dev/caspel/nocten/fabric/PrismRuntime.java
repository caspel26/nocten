package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.PrismMix;
import dev.caspel.nocten.core.PrismReloads;
import dev.caspel.nocten.core.PrismStore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
	private static Path FILE() { return NoctenClient.loader().getConfigDir().resolve("nocten-prism.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static PrismStore store;
	/** Applied / pending / wanted mixes and overlapping requests (core {@link PrismReloads}, audit #04 and #05). */
	private static final PrismReloads RELOADS = new PrismReloads();
	private static String lastServer = "";
	/** True while a reload Prism asked for is running (others, such as F3+T, finish when the loading overlay goes). */
	private static boolean own;
	/** The mix could not be built during the running reload (the game then loaded its own list). */
	private static String buildFailed;
	static String lastError;
	/** Test hook: the next reload Prism starts fails as if the resource manager threw (audit #05 in game). */
	public static boolean failNextReload;
	/** Called on the render thread whenever a reload ends (the Prism screen refreshes). */
	static Runnable onReloaded;

	private PrismRuntime() {}

	/** The presets file could not be read and no copy of it could be made: it is not saved over this session. */
	private static boolean readOnly;

	static PrismStore store() {
		if (store == null) {
			try { store = PrismStore.load(FILE()); }
			catch (IOException e) {
				store = new PrismStore();
				readOnly = !NoctenState.damaged(FILE(), "Prism presets"); // a copy first: presets are the player's own work
				lastError = "Could not read Prism presets: " + e.getMessage() + (readOnly ? "; they are not saved over" : "");
			}
		}
		return store;
	}

	static void save() {
		if (readOnly) return;
		try { store().save(FILE()); lastError = null; } catch (IOException e) { lastError = "Could not save Prism presets: " + e.getMessage(); }
	}

	/** Back to a single empty "Everyday" preset, saved (used by the game test to leave the player's packs as found). */
	public static void reset() { store = new PrismStore(); save(); }

	/** The server address this client is connected to, or null (single player, menus). */
	static String server() {
		var sd = Minecraft.getInstance().getCurrentServer();
		return sd == null ? null : sd.ip;
	}

	/** The mix in effect: this server's preset when "Only on this server" chose one, otherwise the active preset. */
	static PrismMix effective() { return store().effective(server()); }

	/** The mix the resources on screen were built with, recorded only after the reload succeeded (null: the game's own). */
	static PrismMix applied() { return RELOADS.applied(); }

	static boolean reloading() { return RELOADS.running(); }

	/** The last reload failure, or null. */
	static String reloadError() { return RELOADS.lastError(); }

	static void clearReloadError() { RELOADS.clearError(); }

	/** True when the resources on screen were not built with the mix in effect (Prism shows "Reload to apply"). */
	static boolean needsReload() { return RELOADS.needsReload(effective()); }

	/** True when {@code mix} would build different resources from the applied ones. */
	static boolean needsReload(PrismMix mix) { return RELOADS.needsReload(mix); }

	/** Reloads with the mix in effect; requests made while a reload runs are coalesced into one more. */
	static void reload() {
		PrismMix mix = effective();
		if (RELOADS.request(mix)) start();
	}

	/** The client's real resource reload (the same as F3+T), followed to its end: failures never count as applied. */
	private static void start() {
		Minecraft mc = Minecraft.getInstance();
		own = true;
		buildFailed = null;
		java.util.concurrent.CompletableFuture<Void> f;
		if (failNextReload) { failNextReload = false; f = java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("test failure: resource manager unavailable")); }
		else try { f = mc.reloadResourcePacks(); }
		catch (RuntimeException e) { f = java.util.concurrent.CompletableFuture.failedFuture(e); }
		f.whenComplete((v, error) -> mc.execute(() -> {
			own = false;
			String why = error != null ? "Reload failed: " + rootMessage(error) : buildFailed;
			PrismMix next = RELOADS.finished(why == null, why);
			if (buildFailed != null) RELOADS.appliedDirectly(null); // the game loaded its own list instead
			if (next != null) start();
			if (onReloaded != null) onReloaded.run();
		}));
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null && t.getCause() != t) t = t.getCause();
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}

	/**
	 * Called every frame by the HUD (and Prism): finishes reloads started elsewhere, then, on every server transition,
	 * reloads whenever the mix in effect there builds different resources from the applied one, including going back
	 * from a server's own mix to the global preset (audit #04). A short notice names the mix now in use.
	 */
	static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (RELOADS.running() && !own && mc.gui != null && mc.gui.overlay() == null) {
			RELOADS.finished(true, null);
			if (onReloaded != null) onReloaded.run();
		}
		if (RELOADS.running()) return; // decide once the reload in progress is over
		String now = String.valueOf(server());
		if (now.equals(lastServer)) return;
		boolean first = lastServer.isEmpty();
		lastServer = now;
		if (store == null && first) store();
		PrismMix next = RELOADS.onServer(store(), server());
		if (next == null) return;
		start();
		try {
			net.minecraft.client.gui.components.toasts.SystemToast.addOrUpdate(mc.gui.toastManager(),
				net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
				net.minecraft.network.chat.Component.literal("Prism"), net.minecraft.network.chat.Component.literal(next.name() + (next.isEmpty() ? " (your own pack list)" : "") + " restored"));
		} catch (RuntimeException ignored) { /* the notice is a courtesy */ }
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
			RELOADS.external(mix); // the reload in progress is building this mix (applied once it succeeds)
			if (mix.isEmpty()) return opened;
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
			return out;
		} catch (RuntimeException e) {
			lastError = "Prism mix not applied: " + e.getMessage();
			buildFailed = lastError;
			RELOADS.external(null);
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
