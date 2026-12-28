# Nocten core API

`dev.caspel.nocten.core` targets Java 21. Minecraft, loader integration, and rendering belong to callers.

- **HotbarLayout** provides the Thread curve, slot centres, heart and food rows, the level position, and the Pennant baseline. Slots are numbered 1–9 and row indices are 0–9. Layout uses centre-relative x and top-relative y in gu. Snap the final sprite origin after applying the screen centre and sprite offset. Integer sprite scale is separate from the continuous layout unit. The default scale budgets 320 × 344 gu with an 8 gu margin on each side and selects 2, 2, 3, 3, and 4 at the requested heights on a 16:9 screen. For viewports below the minimum, scale falls back to 1.
- **LoreModel** parses immutable styled runs and builds presentation snapshots. Structured rows preserve the pair's run text, colour and styles. Original mode sets the active-game-font flag. Compact previews show up to two nonblank lines, with name-only in combat and Alt available for manual expansion. The 76/236 gu body budgets include the scroll footer. Callers supply scroll offsets while Alt is held. Contrast uses sRGB WCAG luminance on an effective background supplied by the caller. When lifting toward white cannot reach 5.2:1, the lift saturates at white.
- **SlotSwitchController** owns nine slot contents and one timed preview. Advance its critical spring in seconds and supply monotonic milliseconds for events and queries. The name appears immediately and ordinary lore rows wait 110 ms. Reduced motion removes that dwell and settles the node immediately. If `changedLine(now)` returns a line, render that sole row for the update preview. An update containing several changed rows displays the first changed or appended row. The default duration policy counts Unicode code points in the name and lore and clamps at 4000 ms. `SeenItems` uses a bounded in-memory LRU of styled-content hashes. Capacity 0 disables tracking. Layout queries, spring steps, preview reads, and seen lookups allocate no new objects during normal use. Build lore snapshots on content or presentation changes.
- **Settings** loads and saves local Java properties. Version 1 accepts flat preference keys such as `theme`, `curvature`, and `reducedMotion`. Version 2 uses `profiles`, `activeProfile`, and `profile.<id>.<key>`. Missing files use defaults. Saves replace the target atomically using a sibling temporary file and report I/O errors to the caller. Exploration and combat profiles are built in. The caller supplies combat state to the lore view.
- **Nexus** resolves one of nine command descriptors while open. Use `isOpen()` to route hotbar keys, including unbound keys. **Shift** resolves the first matching rule by descending priority, with ties in declaration order. A manual override persists until cleared.
- **StudioLayout** edits anchored widget bounds, snaps edges and centres to safe-area guides, clamps to the safe area, and rejects placements that intersect reserved rectangles. Widget replacement supports drag and resize. Presets apply as single edits, and undo/redo history is bounded. **PrismOrder** stores enabled packs in highest-first order and checks inclusive format ranges. **EchoSessions** keeps bounded, newest-first session history in local memory.

## UI and brand tokens

| Core HUD role | Product UI token | Related brand token |
| --- | --- | --- |
| World-facing structure and XP | `color.structure` | `structure` |
| Selection node | `color.selection` | `selection` |
| Health and damage alert | `color.danger`, `color.dangerText` | `danger` |
| HUD tint and glass | `color.background`, `color.deep` | `surface` corresponds to background |
| Text | Product name, data, and server font roles | Brand `type.names`, `type.text`, and mode `text` |

`Themes` exposes the UI palettes. Lilac Nights is the product default, and Ember and Tide apply the product preset overrides. Orchard and Paper have no product preset entries. Their structure, selection, and background use the corresponding brand mode values, with remaining HUD colours inherited from the product defaults. The brand Light mode is a separate identity palette. Brand titles use Space Grotesk, HUD names use Grenze, and Original lore requests the active resource-pack font.
