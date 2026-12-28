package dev.caspel.nocten.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A Prism mix (ui/07): which pack supplies each kind of asset, on top of the player's own pack list. A mix never edits
 * that list: it only says, for this session, which packs to take out or put in, in which order, and which pack wins
 * each kind. The game then loads every pack as usual, with assets of a kind hidden in packs above the chosen one.
 * Pack ids are the game's pack ids; "locked" packs (the game itself, server packs) are never hidden or moved.
 */
public record PrismMix(String name, List<String> out, List<String> in, List<String> order, Map<PrismMix.Kind, String> choices) {

    /** Asset kinds, by path inside {@code assets/<namespace>/}. */
    public enum Kind {
        BLOCKS("Blocks", "textures/block/", "models/block/", "blockstates/"),
        ITEMS("Items", "textures/item/", "models/item/", "items/"),
        INTERFACE("Interface", "textures/gui/"),
        MOBS("Mobs", "textures/entity/"),
        SOUNDS("Sounds", "sounds/", "sounds.json"),
        TEXT("Text", "font/", "lang/", "texts/", "textures/font/");

        private final String label;
        private final List<String> prefixes;

        Kind(String label, String... prefixes) { this.label = label; this.prefixes = List.of(prefixes); }

        public String label() { return label; }
        /** Directories to list (without the trailing slash) to find out whether a pack brings this kind. */
        public List<String> roots() {
            List<String> out = new ArrayList<>();
            for (String p : prefixes) if (p.endsWith("/")) out.add(p.substring(0, p.length() - 1));
            return out;
        }

        public boolean matches(String path) {
            for (String p : prefixes) if (p.endsWith("/") ? path.startsWith(p) : path.equals(p)) return true;
            return false;
        }

        /** The kind of an asset path, or null for anything Prism does not sort (shaders, models of other kinds, ...). */
        public static Kind of(String path) {
            for (Kind k : values()) if (k.matches(path)) return k;
            return null;
        }
    }

    public PrismMix {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("A mix needs a name");
        name = name.strip();
        out = List.copyOf(new LinkedHashSet<>(out == null ? List.of() : out));
        in = List.copyOf(new LinkedHashSet<>(in == null ? List.of() : in));
        order = List.copyOf(new LinkedHashSet<>(order == null ? List.of() : order));
        EnumMap<Kind, String> c = new EnumMap<>(Kind.class);
        if (choices != null) choices.forEach((k, v) -> { if (k != null && v != null && !v.isBlank()) c.put(k, v); });
        choices = Map.copyOf(c);
    }

    public static PrismMix empty(String name) { return new PrismMix(name, List.of(), List.of(), List.of(), Map.of()); }

    public PrismMix named(String v) { return new PrismMix(v, out, in, order, choices); }

    public boolean isEmpty() { return out.isEmpty() && in.isEmpty() && order.isEmpty() && choices.isEmpty(); }

    /**
     * True when two mixes build the same resources (names aside). {@code null} stands for "no mix", the game's own
     * list, which is the same as any empty mix.
     */
    public static boolean sameEffect(PrismMix a, PrismMix b) {
        boolean ea = a == null || a.isEmpty(), eb = b == null || b.isEmpty();
        if (ea || eb) return ea == eb;
        return a.out.equals(b.out) && a.in.equals(b.in) && a.order.equals(b.order) && a.choices.equals(b.choices);
    }

    /** How many single changes (a pack out or in, a new order, a kind's choice) separate this mix from {@code before}. */
    public int changesFrom(PrismMix before) {
        PrismMix b = before == null ? empty(name) : before;
        int n = 0;
        for (String id : out) if (!b.out.contains(id)) n++;
        for (String id : b.out) if (!out.contains(id)) n++;
        for (String id : in) if (!b.in.contains(id)) n++;
        for (String id : b.in) if (!in.contains(id)) n++;
        if (!order.equals(b.order)) n++;
        for (Kind k : Kind.values()) if (!Objects.equals(choices.get(k), b.choices.get(k))) n++;
        return n;
    }

    /** The pack that should supply {@code kind}, or null for "whatever is on top" (the game's normal rule). */
    public PrismMix choose(Kind kind, String packId) {
        Map<Kind, String> c = new HashMap<>(choices);
        if (packId == null) c.remove(kind); else c.put(kind, packId);
        return new PrismMix(name, out, in, order, c);
    }

    /** "Take out": the pack stays in the player's list but Nocten leaves it out of this mix. */
    public PrismMix takeOut(String packId) {
        List<String> o = new ArrayList<>(out), i = new ArrayList<>(in);
        if (!i.remove(packId)) o.add(packId);
        Map<Kind, String> c = new HashMap<>(choices);
        c.values().removeIf(packId::equals);
        return new PrismMix(name, o, i, order, c);
    }

    /** Puts a pack into the mix (one the player has but does not use, or one taken out before). */
    public PrismMix putIn(String packId) {
        List<String> o = new ArrayList<>(out), i = new ArrayList<>(in);
        if (!o.remove(packId)) i.add(packId);
        return new PrismMix(name, o, i, order, choices);
    }

    /** The packs in use, lowest priority first: the player's list with this mix's changes. */
    public List<String> inUse(List<String> selected, Set<String> locked, Set<String> available) {
        List<String> list = new ArrayList<>();
        for (String id : selected) if (locked.contains(id) || !out.contains(id)) list.add(id);
        int top = list.size();
        while (top > 0 && locked.contains(list.get(top - 1)) && top - 1 > 0) top--; // below server packs on top
        for (String id : in) {
            if (list.contains(id) || !available.contains(id)) continue;
            list.add(top++, id);
        }
        // Reorder the movable packs named in `order`, keeping the slots the other packs occupy.
        List<Integer> slots = new ArrayList<>();
        List<String> wanted = new ArrayList<>();
        for (String id : order) {
            int at = list.indexOf(id);
            if (at >= 0 && !locked.contains(id)) { slots.add(at); wanted.add(id); }
        }
        slots.sort(Integer::compare);
        for (int i = 0; i < slots.size(); i++) list.set(slots.get(i), wanted.get(i));
        return list;
    }

    /** Moves a pack one place up (+1) or down (-1) among the movable packs in use. */
    public PrismMix move(List<String> inUse, Set<String> locked, String packId, int dir) {
        List<String> movable = new ArrayList<>();
        for (String id : inUse) if (!locked.contains(id)) movable.add(id);
        int at = movable.indexOf(packId), to = at + Integer.signum(dir);
        if (at < 0 || to < 0 || to >= movable.size()) return this;
        movable.remove(at);
        movable.add(to, packId);
        return new PrismMix(name, out, in, movable, choices);
    }

    /**
     * For each pack in use, the kinds it must hide so that each chosen pack wins its kind: every movable pack above the
     * chosen one hides that kind. Locked packs (server packs) hide nothing, so a server pack always wins what it brings.
     */
    public Map<String, Set<Kind>> hidden(List<String> inUse, Set<String> locked) {
        Map<String, Set<Kind>> out = new HashMap<>();
        choices.forEach((kind, chosen) -> {
            int at = inUse.indexOf(chosen);
            if (at < 0) return;
            for (int i = at + 1; i < inUse.size(); i++) {
                String id = inUse.get(i);
                if (!locked.contains(id)) out.computeIfAbsent(id, k -> EnumSet.noneOf(Kind.class)).add(kind);
            }
        });
        return out;
    }

    /** The pack you actually see for {@code kind}: the highest pack in use that brings it and does not hide it. */
    public String winner(Kind kind, List<String> inUse, Set<String> locked, Map<String, Set<Kind>> brings) {
        Map<String, Set<Kind>> hidden = hidden(inUse, locked);
        for (int i = inUse.size() - 1; i >= 0; i--) {
            String id = inUse.get(i);
            if (brings.getOrDefault(id, Set.of()).contains(kind) && !hidden.getOrDefault(id, Set.of()).contains(kind)) return id;
        }
        return null;
    }

    /** Compatibility of a pack's format range with the running game, in the words of ui/07 ("For 26.3", "needs 26.5"). */
    public static String compatibility(int minFormat, int maxFormat, int current, String currentName, Map<Integer, String> known) {
        Objects.requireNonNull(known);
        if (current >= minFormat && current <= maxFormat) return null;
        if (maxFormat < current) {
            String v = known.get(maxFormat);
            if (v != null) return "For " + v;
            String below = null;
            for (var e : known.entrySet()) if (e.getKey() > maxFormat && (below == null || e.getKey() < key(known, below))) below = e.getValue();
            return below != null ? "For before " + below : "For an older game";
        }
        String v = known.get(minFormat);
        if (v != null) return "needs " + v;
        return "needs newer than " + currentName;
    }

    private static int key(Map<Integer, String> known, String value) {
        for (var e : known.entrySet()) if (e.getValue().equals(value)) return e.getKey();
        return Integer.MAX_VALUE;
    }

    /** Resource pack format majors, read from the version.json of the game jars Nocten is built against. */
    public static final Map<Integer, String> KNOWN_FORMATS = Map.of(97, "26.3", 104, "26.4");
}
