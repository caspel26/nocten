package dev.caspel.nocten.core;

/** Bounded, local LRU. The small primitive array avoids boxing on selection. */
public final class SeenItems {
    private final long[] hashes;
    private int size;

    public SeenItems(int capacity) {
        if (capacity < 0) throw new IllegalArgumentException("Negative capacity");
        hashes = new long[capacity];
    }

    /** Records a visit and returns whether the hash was already present. */
    public boolean visit(long hash) {
        int index = 0;
        while (index < size && hashes[index] != hash) index++;
        boolean seen = index < size;
        if (hashes.length == 0) return false;
        int shift = Math.min(index, hashes.length - 1);
        System.arraycopy(hashes, 0, hashes, 1, shift);
        hashes[0] = hash;
        if (!seen && size < hashes.length) size++;
        return seen;
    }

    public int size() { return size; }
    public void clear() { size = 0; }
}
