# Inventory · Nocten by Caspel

The three mock studies were removed (their sample items carried non-vanilla names); real captures are in `docs/assets/ingame/inventory/`.

The player stands in a little window onto the night sky. Below it, one fine thread leads from the item being examined to the familiar knot around the held item. In the player studies the pickaxe is in focus and the sword is equipped. Moving focus never equips the pickaxe.

These are 1920 × 1080 PIL studies over a blurred crop of `ui/01-hud-exploration.png`. The illustrated items, catalogue order and character are stand-ins. In game, render the actual stacks, player, skin, equipment, resource packs and glint. Use the same layout contract on Fabric and LabyMod.

## Player layout

Work in 640 × 360 gu at 16∶9, 3 px/gu at 1080p. Origin at upper left. Rectangles are x, y, width, height. Points are centres unless marked left. At other aspects add (screen width in gu − 640)/2 to x. Keep the world visible beyond the card. Suppress duplicate HUD items, hand, pennant, crosshair and stats while this screen owns them. Preserve status effects and their hover details in the vanilla side area.

| Element | Geometry in gu |
| --- | --- |
| Glass | 198, 32, 244, 232. Radius 9, inner edge 0.5. Content from x 214 to 426 |
| Inventory | Left middle 214, 52. Space Grotesk Semibold 12 |
| Inline stats | Four 33 × 14 pills starting at (282 + 37i, 45). Icon at left + 9, number at left + 22, both y 52 |
| Armour | x 224, y 80.5, 104.5, 128.5, 152.5 in head to feet order |
| Portal | 240, 70, 68, 93. Radius 5, structure rim 0.6. Feet at 274, 152. Fit model in 60 × 76 including headwear |
| Offhand | 324, 152.5, level with boots. Accept any legal stack |
| Crafting | Title left middle 348, 84 at 9. Inputs x 356, 380 crossed with y 108, 132 in row order |
| Output | 416, 120. Thin chevron from x 396 to 402 at y 120. Only the result slot takes clicks |
| Recipes | Button 344, 144, 82, 22. Book at 354, 155 and label left middle 364, 155 |
| Divider | x 214…426, y 171, thickness 0.5 |
| Storage | 27 centres (224 + 24c, 190 + 24r), c = 0…8, r = 0…2. Preserve menu order |
| Hotbar | Same nine x positions. Held slot 5 at 320, 294.5. Thread spans x 170…470 |

Use health in points, food points, armour points and XP level, in that order. Show absorption as a separate gold addend. Narrate the stat, value, maximum where applicable and XP progress. Expand pills towards the title for long values, then move them to a dedicated row above the card if the translated title would collide. Keep the stats read-only.

The portal is a single dusk gradient with a stepped ridge, a few fixed stars and a contact shadow. Use the inventory entity renderer with its usual pointer tracking. Clip the scenery and model to the inset, fit large skins and held items, restore pose and lighting afterwards. Leave the space above the offhand clear.

### Subtle Arc and spacing

Translate the HUD vertically by −42 gu. For the reference pitch of 24 and curvature 1, use **B(x) = 309 − 10(√(1 + ((x − 320)/70)²) − 1)**. Item y is B(x) − 14.5. Use the existing HotbarLayout and Knot geometry. Break at ±9, half diagonal 15, corner 1.6, selection stroke 1.8 on a shadow keyline. The two hairpins turn into the lower edges. Leave the bottom open. Retain the HUD's XP fill and durability treatment when applicable.

The drawings use Compact. With adjustable spacing use the resolved HUD pitch p (24, 28 or 30). Put storage, catalogue, tabs and hotbar at x = 320 + (c − 4)p. Evaluate B at 320 + (x − 320)24/p and scale the thread extent by p/24. Expand each card edge by 4(p − 24), extend the divider, anchor the scroll rail and tooltip to the new edge and keep the upper equipment group centred. Vertical spacing and icon sizes stay fixed. On narrow windows fit pitch towards 24 first, then scale the complete composition uniformly with 8-gu safe margins. Use the identical inverse transform for input. Round shared edges once at draw time.

## Material and type

Use resolved Themes.Colors after the user's overrides. The table gives opaque RGB anchors for the five core presets. Lilac Nights is the default.

| Theme | structure | accent | secondary | deep | background | highlight | selection |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Lilac Nights | B9A0E7 | 7952BB | 5F3DA5 | 2A1F45 | 0D0D10 | A687EA | F1E9FF |
| Ember | F0B27A | C4622D | 8F3F1E | 3A1D14 | 100C0A | FF9A5A | FFF0DF |
| Tide | 8FD6CF | 2F8F8A | 1F6A70 | 12343B | 0A0F11 | 5FC9C0 | E6FFFB |
| Orchard | B7D488 | 7952BB | 5F3DA5 | 2A1F45 | 0C100A | A687EA | F7FFE4 |
| Paper | D9D3C7 | 7952BB | 5F3DA5 | 2A1F45 | 121110 | A687EA | FFFFFF |

- Blur the world once before GUI extraction (visual target σ 4 gu). Apply a background/deep veil at 57% or 37% for Paper. Reuse the screen backdrop. Skip the sharp-world copy. With no blur, increase the veil to 75% and use opaque cards.
- Start from Ui.glassFill, lift towards structure for the upper sheen and use background for wells. Target Lilac surface #201C30 at 93%, well #141321, rim #40384F, outer edge #665A7C. Fade a 10% structure wash over the first 62 gu. Shadow #08040F at 43%, y +4, softness 8. Use structure for links, highlight for glow, selection for the knot and focus. Reserve danger and dangerText for failures.
- **Paper is a proposed light surface mapping.** Core Paper has a dark background. Mix selection towards structure by 18% for the card, 53% for wells. Mix background towards deep for ink. Use secondary for links and a structure keyline behind the link over the world. Targets #F7F4ED, #E7E2DA, #25211B and #524E46 for card, well, ink and secondary text (warm since Paper got its own warm Glass tone, 2026-12-30). The portal is light too: a pale sky (well toward structure) over a ridge mixed from structure and secondary.
- Title and section labels use Ui.TITLE. Body and actions use IBM Plex Sans Condensed Medium and Semibold at 7.5–8 gu, counts 7 with 0.8 shadow keyline. Lilac ink #F7F5FC, secondary #D1CCDF. Use Ui.NAMES for Grenze Bold item headings at 10.5 by default, respecting explicit name-face overrides. Follow Ui.sync density tiers and retain original styled components, fallback glyphs and server fonts.

## Slots and input

Keep the item upright in a 16 × 16 square. A 21 × 21 well has a 3-gu radius and 0.35 inner rim. Only the selected hotbar item gets a diamond surround. Keep straight right edges on rail highlights and square ends on underlines. No repeated diamonds around the grid. Hit boxes are 22 × 22 centred on the wells, including the curved row. The count sits right aligned at (+9,+6). Preserve native cooldowns, damage bars and stack overlays.

| State | Cue |
| --- | --- |
| Empty | Recessed well. Only empty equipment gets a 13-gu neutral silhouette at 58% ink. Use native helmet, chest, leggings, boots and shield hints. Recipe ghosts remain vanilla |
| Hover | Wash with 16% structure, add a soft 4-gu halo, show full tooltip. No zoom or displacement |
| Focus / inspected | Last active input owns one 1-gu selection ring, 32% structure wash and a small solid diamond at the lower edge. Keyboard adds a second inset line. Held knot persists |
| Carry / drag | Native cursor stack and remainder. Mark eligible visited slots with a structure inset and show native split counts. Invalid targets show a short diagonal slash and danger rim. Hide inspection tooltip and connector until release |
| Press / transfer | Flash the accepted destination for 90 ms after the menu update. Clear pending decoration on cancellation or server correction |

The connector is decorative. In the study draw a 0.85-gu cubic from (392,249) through (392,271) and (320,258) to (320,280). For other columns end at the held knot's top vertex. From higher rows route to the nearest vertical gutter, then down to y 253 and turn into the same curve. Use the divider or outer margin to get around the portal. Draw behind wells and counts, on top of glass. For hotbar focus use the existing arc segment to the knot. Never imply that hover moves a stack.

Keep the native inventory and creative screens, menus, slot identities and action handlers. Share a slot-to-rectangle map across draw, hover, click, release, quick-craft traversal, touch return animation and tooltip anchoring. Treat the panel, detached hotbar and intervening thread area as inside for drop tests. Keep true outside drops. Preserve both buttons, shift-click, double-click gather, drag split, number swaps, offhand swap, drop modifiers, crafting remainders and recipe placement. No synthetic inventory mutations. If a loader cannot remap all paths together, retain the native layout and skin it in place.

Recipes toggles the native book including filtering, search, paging and ghost placement. Dock its measured bounds 8 gu left of the card and centre the pair when space permits. Otherwise use vanilla narrow overlay behaviour and block covered slots. Restore focus to Recipes on close. Respect the native book shortcut and modded widgets.

Tab and Shift+Tab traverse equipment, crafting, Recipes, storage and hotbar. Arrows move spatially within a group. Enter or Space invokes the focused primary action, Shift+Enter quick-moves. Preserve bound keys and native secondary actions. Text fields own typing first. Escape dismisses the active child first, then closes normally. Narrate group, slot, item, count, restrictions and carried stack on change.

### Tooltip

The example card is (454,198,133,64). Use a 12-gu side gap. Diamond at (466,213), name left middle (473,212), enchantments at x 464 and y 226, 236, lore at (464,250). Keep the first authored lore line distinct with 4 extra gu of breathing room. Let the card grow for every remaining vanilla line, advanced details, images and mod components in their original order. Preserve rarity and formatting, wrap by measured width, flip sides around the book or effects, then use native cursor placement clamped 6 gu inside the window. Keep hovered stack and cursor clear. Never intercept pointer input.

## Creative

Reuse the shell and arc. Title left middle (214,52) at 11. Search field (344,44,83,16) enters native Search on focus. Keep query, tag search, caret, selection and IME handling native. Nine category icons at (224 + 24c,81) with 22-gu targets. Run a hairline from (214,95) to (426,95). Underline the active tab by 20 gu with a 6-gu hollow diamond. Show translated tab names on focus and hover.

Catalogue centres are (224 + 24c,115 + 24r), nine across and five down. Scroll track (433,105,1,116), 6-gu diamond thumb, 10-gu hit width. Wheel and thumb use the native row offset. Tab page controls at (220,244) and (264,244), page count between them. Hide pagination for one page. Enumerate actual tabs, including saved hotbars, operator and mod tabs. Inventory at (372,233,54,22) opens the creative player tab. Reuse player positions there, replace the crafting region with the native destroy slot at (416,120) and a Back to blocks action in the Recipes position. Keep clone, delete, shift-delete, creative drag, middle click and saved-toolbar shortcuts native.

## Containers

The common vanilla container screens wear the same glass, wells, type, hover language and tooltip as the inventory. They are skinned **in place** (`ContainerSkin`, core `ContainerLayout`): the vanilla screen stays open with its own image rectangle, slot positions, recipe-book shift, widgets, menu and click handling. Nothing is remapped, so shift-click, drag-split, double-click gather, number keys, offhand swap, drop, quick craft, the recipe book and ghost recipes, and every mod or server menu that relies on slot coordinates behave exactly as in vanilla. Same switch as the inventory (Settings › HUD › Nocten inventory); off gives the vanilla screens.

| Screen (exact vanilla class) | Chrome around vanilla's slots |
| --- | --- |
| Crafting table (`CraftingScreen`) | 3 × 3 wells, a thread arrow (x 89…113, y 43) with a chevron that lights when there is a result, a 24-unit output well. Native recipe book, tinted to the card |
| Chest, barrel, ender chest, double chest, every 9 × N menu (`ContainerScreen`) | Wells only. Vanilla's geometry already fits 1…6 rows on every GUI scale, so no scrolling is needed |
| Shulker box (`ShulkerBoxScreen`) | Wells only |
| Furnace, blast furnace, smoker (`FurnaceScreen`, `BlastFurnaceScreen`, `SmokerScreen`) | The flame as one tall diamond outline (centre x 64, y 44) filled from the bottom with the burn time left, glowing while lit; the cook progress as one arrow (x 81 → 109, y 43) whose arrowhead is joined to the line and lights when done; a 24-unit output well. Native recipe book, tinted |
| Dispenser, dropper (`DispenserScreen`), hopper (`HopperScreen`) | Wells only |
| Grindstone (`GrindstoneScreen`) | The two inputs join in one thread to the output; vanilla's error (input but no output) turns it danger red with the slash |
| Brewing stand (`BrewingStandScreen`) | Fuel as one gauge right under the blaze powder's well; one line down from the ingredient that forks to all three bottles and fills as the brew runs (trunk first, then the branches); the bubbles as three dots beside it, lighting from the bottom (all lit while brewing with Reduced motion) |

Values are vanilla GUI units relative to the image, like vanilla's textures; the skin draws in gu (360 per window height) so radii, hairlines and type match the inventory. Wells are 17 units in vanilla's 18-unit pitch (the 16-unit item fits), outputs 24. The title uses Ui.TITLE on vanilla's title row, always left-aligned at the card padding (x 8, as the inventory; vanilla centres some), clipped to the image; the player inventory label becomes a section label with a hairline and diamond. The hover wash, halo, selection ring, lower diamond, keyboard focus inset (26.4 focuses slot widgets), drag-visited inset and invalid slash follow the inventory table above. The item tooltip is the inventory's restyled one (`SkinTooltip`, shared), placed as vanilla places it (12 right and up of the pointer, flipped at the window edge); bundle and mod tooltip images, and the recipe book's ghost tooltip on empty slots, stay native. The world blurs once under the crisp HUD (the inventory's backdrop) with the same veil. Open fades the glass in over 150 ms (none with Reduced motion or High contrast); close is immediate because vanilla closes containers itself.

Stack counts use the inventory's Nocten numerals (Plex, bottom right, dark keyline): the slot's `itemDecorations` call gets an empty count text, so vanilla still draws the durability bar and cooldown, and quick-craft counts stay vanilla's. While a skinned container is open the HUD steps back: the thread, its items and vitals fade out (the card's hotbar wells show them), the item-lore pill is not drawn and the compass fades; the Ward's detail card stays (an inventory is open).

**What stays vanilla's own drawing:** items and durability bars (other mods hook them), ghost recipes, the carried stack, the recipe-book toggle button and any widget another mod adds. Only exact vanilla classes are skinned; a modded subclass keeps its own background.

**Implementation.** Version mixins only swap paint, and none cancels a vanilla method as a whole (the first version cancelled `extractBackground` and `extractLabels` at HEAD, which silently skipped every other mod's injections into them): `ContainerVeilMixin` replaces only Screen's in-game dim call (reached through the screen's `super.extractBackground`) with `ContainerSkin.background`; `ContainerBackgroundMixin` skips only the texture and gauge `blit`/`blitSprite` calls inside each screen's `extractBackground` (MixinExtras `@WrapWithCondition`); `ContainerChromeMixin` skips only vanilla's two label texts in `extractLabels` and adds the tooltip pass; `ContainerSlotMixin` hides the slot highlight, swaps the count and (26.4) hands the slot widget's item tooltip to Nocten. The tooltip always falls back to vanilla's: 26.3 cancels vanilla's only after the Nocten one drew; 26.4 claims it frame by frame (`ContainerSkin.claimTooltip`) and gives it back for the rest of the screen as soon as a claimed frame shows no Nocten tooltip (another mod cancelled the carried-item pass) or the Nocten one throws. `RecipeBookTintMixin` brackets the native book with `NoctenTint`. The image rectangle and label anchors are read through `InventoryAccess.Frame` (shadowed fields, no accessor interfaces), so the shared code compiles unchanged for Fabric 26.4.1, Fabric 26.3 and LabyMod 26.3. No per-frame allocations: titles, tooltip lines and the palette are rebuilt only when their inputs change.

### Still vanilla

These screens keep vanilla's look for now. Each draws interactive parts (text fields, scrolling recipe lists, buttons, previews) inside its background pass or as bespoke widgets, so restyling them safely means redrawing those parts too:

- Anvil (rename field, cost line), smithing table (cycling template hints, armour-stand preview, error arrow)
- Enchanting table (book model, three option buttons with glyphs and costs), beacon (power and confirm buttons)
- Stonecutter, loom, cartography table (scrollable recipe or pattern lists and map previews drawn in the background)
- Villager and wandering trader trades (trade list buttons, scroll bar, level bar), crafter (slot toggles drawn per slot)
- Horse, camel, llama and other mount inventories, lectern, book screens

## Motion and access

| Change | Timing |
| --- | --- |
| Open | 150 ms cubic ease-out for veil and glass, sheen lifts 3 gu. Slots and hit areas stay fixed from frame one |
| Hover | 80 ms ease-out in, 100 ms linear out. Tooltip follows vanilla timing |
| Focus | 120 ms smoothstep for the thread endpoint. Snap the ring immediately. Crossfade between gutters to avoid sweeping over items |
| Tab | 120 ms cubic ease-out underline. Replace catalogue and hit map together immediately |
| Close | 90 ms linear decorative fade only where supported. Never defer screen close |

Reduced motion snaps all states, removes flashes, tracking, travel and glow ramps. Keep the static connector and ring. High contrast uses opaque background or white Paper, opposite ink, 1-gu well outlines, 2-gu double focus, a keyed connector and no bloom. Target at least 4.5∶1 for text and 3∶1 for controls over the final composite. Use shape and narration alongside colour. Test both settings together.

## Sprite handoff

White alpha masks, sizes in source pixels. Insets are per side in source pixels. Tint at draw time. Keep runtime stack textures independent.

| Asset | Size | Treatment |
| --- | --- | --- |
| Existing glass and glass_ring | 32 × 32 logical, border 7 | Reuse for card and tooltip |
| inventory_well and inventory_well_ring | 48 × 48 each, border 16 | Nine-slice at 4 px/gu, radius 12 px |
| inventory_portal_ring | 64 × 64, border 24 | Nine-slice at 4 px/gu |
| inventory_sky and inventory_ridge | 272 × 372 each | Fixed clipped gradient and stepped silhouette |
| inventory_star | 16 × 16 | Four-point highlight, static |
| inventory_stat | 64 × 64, border 28 | Nine-slice pill at 4 px/gu |
| inventory_invalid | 32 × 32 | Diagonal 8-gu slash |
| Equipment fallbacks | Five 16 × 16 masks | Generate only where native empty hints are unavailable |

Reuse Ui.diamond, diamondRing, line, polyline, glassShape and existing glow sprites. Cache sampled curves and masks. No per-slot blur or per-frame texture generation.

Before shipping, compare 720p, 1080p and 4K over snow and caves. Check all nine held positions and spacing presets, left-handed skins, large translations, full lore, recipe book open during a resize, dragging through gutters, creative scrolling and keyboard-only play on both loaders.
