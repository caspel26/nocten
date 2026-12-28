package dev.caspel.nocten.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Enabled resource packs in highest-first priority order. Compatibility uses inclusive format bounds. */
public record PrismOrder(List<PrismOrder.Pack> packs) {
    public enum Compatibility { COMPATIBLE, REQUIRES_NEWER_CLIENT, REQUIRES_OLDER_CLIENT }

    public record Pack(String id, int minFormat, int maxFormat) {
        public Pack {
            if (Objects.requireNonNull(id).isBlank() || minFormat < 0 || maxFormat < minFormat)
                throw new IllegalArgumentException("Invalid pack metadata");
        }

        public Compatibility compatibility(int clientFormat) {
            if (clientFormat < minFormat) return Compatibility.REQUIRES_NEWER_CLIENT;
            if (clientFormat > maxFormat) return Compatibility.REQUIRES_OLDER_CLIENT;
            return Compatibility.COMPATIBLE;
        }
    }

    public PrismOrder {
        packs = List.copyOf(packs);
        HashSet<String> ids = new HashSet<>();
        for (Pack pack : packs)
            if (!ids.add(pack.id())) throw new IllegalArgumentException("Duplicate pack: " + pack.id());
    }

    public PrismOrder move(int from, int to) {
        Objects.checkIndex(from, packs.size());
        Objects.checkIndex(to, packs.size());
        if (from == to) return this;
        List<Pack> changed = new ArrayList<>(packs);
        Pack pack = changed.remove(from);
        changed.add(to, pack);
        return new PrismOrder(changed);
    }

    public boolean compatible(int clientFormat) {
        for (int i = 0; i < packs.size(); i++)
            if (packs.get(i).compatibility(clientFormat) != Compatibility.COMPATIBLE) return false;
        return true;
    }
}
