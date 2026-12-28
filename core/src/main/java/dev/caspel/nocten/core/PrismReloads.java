package dev.caspel.nocten.core;

/**
 * Prism's reload bookkeeping, kept apart from Minecraft so it can be tested. Three mixes are tracked:
 * <ul>
 *   <li><b>applied</b>: the mix the loaded resources were built with, recorded only once a reload succeeded;</li>
 *   <li><b>pending</b>: the mix a reload in progress is building;</li>
 *   <li>the <b>wanted</b> mix, asked for while a reload was running (overlapping requests are coalesced into one more
 *   reload once the running one ends).</li>
 * </ul>
 * A failed reload leaves {@code applied} untouched, so the screen never shows a mix as applied that is not.
 */
public final class PrismReloads {
    private PrismMix applied, pending, wanted;
    private boolean running, hasWanted;
    private String lastError;

    /** The mix the resources on screen were built with (null: the game's own list). */
    public PrismMix applied() { return applied; }
    public PrismMix pending() { return pending; }
    public boolean running() { return running; }
    public String lastError() { return lastError; }

    /** True when the resources on screen were not built with {@code effective}. */
    public boolean needsReload(PrismMix effective) { return !PrismMix.sameEffect(applied, effective); }

    /**
     * Asks for the resources to be built with {@code mix}. Returns true when the caller must start a reload now; while
     * one is running the request is remembered and {@link #finished} asks for one more.
     */
    public boolean request(PrismMix mix) {
        if (running) { wanted = mix; hasWanted = true; return false; }
        running = true;
        pending = mix;
        lastError = null;
        return true;
    }

    /** A reload started by someone else (F3+T, the resource pack screen) is building {@code mix}. */
    public void external(PrismMix mix) {
        if (!running) { running = true; pending = mix; }
        else pending = mix;
    }

    /**
     * The running reload ended. On success the pending mix becomes the applied one. Returns the mix to reload with next
     * (a request that came in meanwhile and differs from what is now applied), or null.
     */
    public PrismMix finished(boolean ok, String error) {
        if (ok) { applied = pending; lastError = null; }
        else lastError = error == null ? "Reload failed" : error;
        running = false;
        pending = null;
        if (!hasWanted) return null;
        PrismMix next = wanted;
        wanted = null;
        hasWanted = false;
        if (ok && PrismMix.sameEffect(applied, next)) return null;
        running = true;
        pending = next;
        return next;
    }

    /** The mix was applied by the game itself without Prism's request (the first resource load at start-up). */
    public void appliedDirectly(PrismMix mix) { applied = mix; }

    public void clearError() { lastError = null; }

    /**
     * A server transition (joining, leaving, single player: {@code server} null). Returns the mix to reload with when the
     * mix in effect there builds different resources from the applied one (or from the one being built), else null.
     * While a reload is running the request is coalesced and null is returned.
     */
    public PrismMix onServer(PrismStore store, String server) {
        PrismMix effective = store.effective(server);
        PrismMix current = running ? (hasWanted ? wanted : pending) : applied;
        if (PrismMix.sameEffect(current, effective)) return null;
        return request(effective) ? effective : null;
    }
}
