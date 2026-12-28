package dev.caspel.nocten.core;

import java.util.Objects;

/** Nine command bindings. A null result while open denotes an unbound but consumed hotbar key. */
public final class Nexus {
    public record Command(String id, String label) {
        public Command {
            if (Objects.requireNonNull(id).isBlank() || Objects.requireNonNull(label).isBlank())
                throw new IllegalArgumentException("Command ID and label must be nonblank");
        }
    }

    private final Command[] bindings = new Command[HotbarLayout.SLOT_COUNT];
    private boolean open;

    public boolean isOpen() { return open; }
    public void setOpen(boolean open) { this.open = open; }
    public void bind(int slot, Command command) { bindings[HotbarLayout.index(slot)] = command; }
    public Command binding(int slot) { return bindings[HotbarLayout.index(slot)]; }
    public Command commandForHotbarKey(int slot) {
        Command command = binding(slot);
        return open ? command : null;
    }
}
