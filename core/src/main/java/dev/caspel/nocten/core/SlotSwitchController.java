package dev.caspel.nocten.core;

import java.util.Objects;

/** Single-threaded hotbar state. Supply monotonically increasing milliseconds to event and query methods. */
public final class SlotSwitchController {
    public static final int DWELL_MS = 110;
    public static final int UPDATE_MS = 1500;
    private final LoreModel[] slots = new LoreModel[HotbarLayout.SLOT_COUNT];
    private final Spring node;
    private final LoreModel.DurationPolicy duration;
    private final SeenItems seen;
    private int selected;
    private boolean reducedMotion;
    private boolean nameOnly;
    private long started;
    private int lifetime;
    private LoreModel.Line changedLine;

    public SlotSwitchController() {
        this(5, LoreModel.DurationPolicy.DEFAULT, new SeenItems(0), false);
    }

    public SlotSwitchController(int initialSlot, LoreModel.DurationPolicy duration, SeenItems seen,
                                boolean reducedMotion) {
        node = new Spring(HotbarLayout.nominalX(initialSlot), 30);
        selected = initialSlot;
        this.duration = Objects.requireNonNull(duration);
        this.seen = Objects.requireNonNull(seen);
        this.reducedMotion = reducedMotion;
    }

    public LoreModel item(int slot) { return slots[HotbarLayout.index(slot)]; }
    public int selectedSlot() { return selected; }
    public double nodeX() { return node.x; }
    public double nodeTargetX() { return node.to; }
    public double arrivalSeatOpacity() { return Math.abs(node.x - node.to) > 2 ? .60 : 0; }

    /** Replaces a slot's contents, starting a fresh preview if it is selected. Null denotes an empty slot. */
    public void setItem(int slot, LoreModel item, long nowMs) {
        int index = HotbarLayout.index(slot);
        if (slots[index] == item) return;
        slots[index] = item;
        if (slot == selected) begin(item, nowMs);
    }

    public void select(int slot, long nowMs) {
        LoreModel item = item(slot);
        selected = slot;
        node.to = HotbarLayout.nominalX(slot);
        if (reducedMotion) settle();
        begin(item, nowMs);
    }

    private void begin(LoreModel item, long nowMs) {
        changedLine = null;
        started = nowMs;
        nameOnly = item != null && seen.visit(item.contentHash());
        lifetime = item == null ? 0 : duration.milliseconds(nameOnly ? item.nameCharacters() : item.characters());
    }

    /** Updates the same item. The first changed or newly appended line wins when several change. */
    public void updateItem(int slot, LoreModel replacement, long nowMs) {
        int index = HotbarLayout.index(slot);
        LoreModel previous = slots[index];
        if (previous == null || replacement == null) {
            setItem(slot, replacement, nowMs);
            return;
        }
        slots[index] = replacement;
        if (slot != selected) return;
        for (int i = 0; i < replacement.lines().size(); i++) {
            LoreModel.Line line = replacement.lines().get(i);
            if (i >= previous.lines().size() || !line.equals(previous.lines().get(i))) {
                changedLine = line;
                nameOnly = false;
                started = nowMs;
                lifetime = UPDATE_MS;
                seen.visit(replacement.contentHash());
                return;
            }
        }
        // A removed line cannot be displayed. Clear a stale update if its content disappeared.
        if (changedLine != null && !replacement.lines().contains(changedLine)) {
            changedLine = null;
            lifetime = 0;
        }
    }

    public LoreModel visibleItem(long nowMs) {
        long age = nowMs - started;
        return age >= 0 && age < lifetime ? item(selected) : null;
    }

    public boolean nameOnly() { return nameOnly; }

    public boolean linesReady(long nowMs) {
        return visibleItem(nowMs) != null && !nameOnly
                && (changedLine != null || reducedMotion || nowMs - started >= DWELL_MS);
    }

    public LoreModel.Line changedLine(long nowMs) {
        return visibleItem(nowMs) == null ? null : changedLine;
    }

    public void setReducedMotion(boolean enabled) {
        reducedMotion = enabled;
        if (enabled) settle();
    }

    public void step(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0) throw new IllegalArgumentException("Invalid time step");
        if (!reducedMotion && (node.x != node.to || node.v != 0)) {
            node.step(Math.min(seconds, 10));
            if (Math.abs(node.x - node.to) < .002 && Math.abs(node.v) < .04) settle();
        }
    }

    private void settle() {
        node.x = node.to;
        node.v = 0;
    }
}
