# Nocten by Caspel — Product design and UX audit

## Overall verdict

Nocten has a recognizable visual identity. The curved hotbar, selection diamond, lilac thread and integrated item lore are strong enough to distinguish it from most Minecraft HUD mods.

The implementation is already surprisingly close to the approved prototypes in **layout geometry**. Its biggest weaknesses are rendering quality, visual hierarchy, interaction completeness and customization depth.

The prototypes look like a carefully designed game interface. Several implemented screens still look like a collection of custom Minecraft controls arranged according to that interface.

| Area | Current assessment | Main problem |
|---|---:|---|
| Exploration HUD | 7.5/10 | Rendering quality and selection geometry |
| Pause menu | 8/10 | Typography and material depth |
| Settings | 5.5/10 | Hierarchy, discoverability and interaction |
| Theme editor | 6.5/10 | Preview fidelity and editing workflow |
| Prism | 5/10 | Contrast, complexity and unreliable state feedback |
| HUD Studio | 4/10 | Extremely limited editing capabilities |
| Nexus | 6/10 | Unclear commands and input model |
| Onboarding | 5.5/10 | Passive instruction instead of guided interaction |
| Accessibility | 5/10 | Contrast, focus and keyboard completeness |
| Product completeness | 6/10 | Missing personalization and recovery tools |

These are subjective design assessments based on the supplied captures and a read-only source review. Performance concerns are identified from implementation patterns and have not been benchmarked.

I have excluded differences caused purely by the superflat test world, vanilla item textures, player equipment and mock resource packs.

## Design conventions

The following recommendations use the existing 360-gu design coordinate system. At 1920 × 1080, 1 gu corresponds to 3 physical pixels.

Recommended default Lilac Nights tokens:

| Token | Value | Purpose |
|---|---|---|
| Thread | `#B9A0E7` | Active controls, connections and progress |
| Selection | `#F1E9FF` | Selected elements and focus |
| Glass | `#291F43` | Elevated surfaces |
| Shade | `#0E0D12` | Background protection and shadows |
| Danger | `#FF687C` | Critical states |
| Primary text | `#F7F5FC` | Titles and active controls |
| Secondary text | `#D1CCDF` | Descriptions and metadata |
| Muted text | `#B2ABCA` | Inactive but readable information |

Use the equivalent semantic roles for every other theme.

### File locations

File references below are relative to:

- **Fabric:** `fabric/common/client/java/dev/caspel/nocten/fabric/`
- **Core:** `core/src/main/java/dev/caspel/nocten/core/`
- **Resources:** `fabric/common/resources/assets/nocten/`

---

# P0 — Must fix

These issues affect readability, trust, data integrity or fundamental interaction.

## 01. Shared UI — Typography looks visibly rasterized

The most pervasive discrepancy across the entire product. Compare the pause-menu lettering and Theme labels against the reference. The implementation has jagged diagonals, uneven stems, inconsistent apparent weight and visibly pixelated curves.

The fonts are already the correct families. The rendering pipeline needs attention.

**Fix**

- Preserve Space Grotesk for headings and IBM Plex Sans Condensed for controls.
- Implement a dedicated antialiased glyph atlas or SDF text renderer with linear filtering.
- Rasterize at the required physical resolution and avoid repeatedly scaling already rasterized glyphs.
- Snap baselines to physical pixels.
- Establish heading, body and caption sizes of approximately 10.5, 7.5 and 6.5 gu respectively.
- Replace Minecraft's hard text shadow on custom typography with a 0.6-gu offset shadow at 45% opacity.
- Preserve Minecraft's native rendering for intentional pixel typography and unsupported glyphs.

The existing `oversample: 6.0` demonstrates that increasing oversampling alone is unlikely to resolve the problem.

**Files:** `Ui.java`, `NoctenHud.java`, `Canvas.java`, `font/ui.json`, `font/strong.json`, `font/title.json`, new `TextRenderer.java`.

## 02. Prism — The background destroys readability

The approved Prism screen has a dark, atmospheric background. The implementation is washed out against the sky, with secondary labels, inactive diamonds and the selected pack competing with the world.

`PrismScreen` currently applies a `0x50` veil, approximately 31% opacity. Settings uses approximately 63%.

**Fix**

- Raise Prism's default Shade veil to `0xB0` opacity.
- Apply approximately 5–7 gu of effective background blur.
- Keep the HUD outside the veil where practical, matching the reference.
- Give secondary text at least `#D1CCDF` on sufficiently dark backing.
- Validate text contrast against white sky, snow, lava and bright resource packs.
- Target 4.5:1 for normal text and 3:1 for meaningful graphical controls.

**Files:** `PrismScreen.java`, `Backdrop.java`, `Ui.java`, `Contrast.java`.

## 03. Shared UI — Contrast depends too heavily on the world

The existing accessibility report already acknowledges failures over a white world. Settings, Theme, Prism and HUD labels all inherit this problem.

The Theme screen's nearly white role names against a blue sky are especially weak.

**Fix**

- Introduce centralized foreground protection in `Ui`.
- Guarantee readable backing under important labels, using a local Shade gradient or glass surface.
- Give floating HUD text a 0.65-gu dark outline at 75% opacity.
- Calculate contrast using the composited foreground and background colors.
- Add a High Contrast mode with opaque panels, stronger separators and white focus outlines.
- Keep a minimum backing opacity for critical information even when custom material tint is zero.

**Files:** `Ui.java`, `ThemeScreen.java`, `HudExtras.java`, `SettingsScreen.java`, `Themes.java`, `Contrast.java`.

## 04. Prism — A server-specific resource mix can remain active after leaving

`PrismRuntime.tick()` only initiates a reload when the newly entered server has a saved assignment.

Moving from a server with a custom mix to single-player or another unassigned server can leave the previous resources applied.

**Fix**

- Compare the previous and newly effective mixes at every server transition.
- Reload whenever their effective resource selections differ, including transitions to the global preset.
- Coalesce overlapping reload requests.
- Display a short notification such as “Everyday restored”.
- Add regression tests for assigned server → unassigned server → single-player → assigned server.

**Files:** `PrismRuntime.java`, `PrismStore.java`, `NoctenHud.java`, `PrismMix.java`.

## 05. Prism — Failed reloads can leave the editor stuck

`reloadNow()` clears `reloading` through `thenRun()`. An exceptional completion bypasses that code.

Furthermore, the runtime records the applied mix during resource preparation, before successful completion of the entire reload.

**Fix**

- Handle completion with `whenComplete`.
- Maintain separate draft, pending and successfully applied mixes.
- On failure, restore the previous working selection and release the loading state.
- Present a persistent error with **Retry**, **Restore previous** and **Details**.
- Disable conflicting mutations during a reload.
- Never display a preset as applied until the reload succeeds.

**Files:** `PrismScreen.java`, `PrismRuntime.java`, `PrismStore.java`.

## 06. HUD Studio — Widgets can be moved outside the usable screen

Studio draws an 8-gu safe margin, but its movement implementation only snaps horizontally to the screen centre. The core offset limit of ±240 gu does not guarantee visibility.

Players can lose widgets, particularly after changing resolution or GUI scale.

**Fix**

- Clamp the entire rendered widget bounding box to the 8-gu safe area.
- Snap to all four safe edges, both centre axes and nearby widget edges within 4 gu.
- Revalidate positions whenever resolution or HUD scale changes.
- Add **Bring all widgets into view** and **Reset layout**.
- Store normalized anchors alongside gu offsets.

**Files:** `StudioScreen.java`, `WidgetOffsets.java`, `StudioLayout.java`, `HudExtras.java`.

## 07. HUD Studio — The editor does not reliably represent the rendered HUD

Studio calculates its own widget rectangles using a fixed 360-gu height and independent approximations. The actual HUD has additional size and anchoring transformations.

The implementation also shows empty rectangles for inactive widgets, leaving the player to guess how their final layout will look.

**Fix**

- Create one shared layout calculation returning rendered bounds, anchor, scale and visibility for every widget.
- Use those bounds for rendering, hit testing, snapping and persistence.
- Show representative sample content for inactive widgets while editing.
- Mark simulated content with a small `Preview` badge.
- Validate Auto, 2×, 3× and 4× at every supported aspect ratio.

**Files:** `StudioScreen.java`, `NoctenHud.java`, `HudExtras.java`, `HotbarLayout.java`, `StudioLayout.java`.

## 08. HUD Studio — Editing silently affects every profile

Studio's visibility and full-equipment controls call `NoctenState.update(null, ...)`. A null target explicitly updates every profile.

A player editing Combat can unintentionally alter Exploration. Widget offsets are also globally stored.

**Fix**

- Display an always-visible scope selector such as `Editing Exploration ▾`.
- Default to the active profile.
- Offer an explicit **All profiles** selection.
- Store widget layouts per profile, with an optional shared layout.
- Make visibility changes, equipment mode, scale and movement part of the same draft.
- Show a summary before applying changes across every profile.

**Files:** `StudioScreen.java`, `NoctenState.java`, `WidgetOffsets.java`, `Settings.java`.

## 09. All editors — Saving and cancelling are inconsistent

Studio saves on Esc. Theme discards on Esc. Settings saves immediately. Prism persists changes before applying them.

Players cannot confidently predict what leaving a screen will do.

**Fix**

Adopt a consistent editing contract.

| Action | Behaviour |
|---|---|
| Enter / Apply | Commit the draft |
| Esc | Return immediately when unchanged |
| Esc with changes | Present Save, Discard and Continue editing |
| Ctrl+Z | Undo |
| Ctrl+Y / Ctrl+Shift+Z | Redo |
| Reset | Reset the selected property, with undo |

Keep immediate changes for simple Settings toggles, accompanied by a short Undo notification.

**Files:** `Canvas.java`, `StudioScreen.java`, `ThemeScreen.java`, `SettingsScreen.java`, `PrismScreen.java`, `NoctenState.java`.

## 10. Configuration — Failures are too easy to miss

Some errors are available through `lastError`, some are only rendered inside particular screens, and some writes in `ClientPrefs` and onboarding silently ignore exceptions.

A successful unrelated save can also clear a previous error.

**Fix**

- Centralize configuration errors by subsystem.
- Surface a persistent warning such as “Layout could not be saved”.
- Provide **Retry**, **Open config folder** and **Details**.
- Preserve unreadable files before replacing them.
- Keep a last-known-good backup for settings, layouts and Prism presets.
- Prevent malformed properties from aborting initialization.
- Distinguish temporary in-memory changes from successfully persisted changes.

**Files:** `NoctenState.java`, `ClientPrefs.java`, `PrismRuntime.java`, `Settings.java`, `WidgetOffsets.java`, `PrismStore.java`.

## 11. Shared UI — Keyboard accessibility is incomplete

Keyboard input exists, but several important operations remain difficult or impossible without a mouse. Settings scope changes are click-driven, and Prism's open preset menu currently handles Esc without providing complete keyboard selection.

The custom drawing system also lacks a consistent visible focus model.

**Fix**

- Implement a shared focus tree with Tab and Shift+Tab navigation.
- Use arrows within grids and segmented choices.
- Give every focused control a 1-gu Selection outline with a 2-gu offset.
- Distinguish hover, keyboard focus, active selection and disabled state.
- Support Enter, Space and Esc consistently.
- Expose control labels, values and states to Minecraft's narration system.
- Provide complete keyboard access to dropdowns, pack insertion and profile scope.

**Files:** `Canvas.java`, `Ui.java`, `SettingsScreen.java`, `PrismScreen.java`, `ThemeScreen.java`, `StudioScreen.java`, version-specific `NoctenScreen.java`.

---

# P1 — Should fix

## 12. HUD — The selection diamond needs to become the actual knot

The prototype's thread curves into the selected diamond, producing a continuous shape. The current implementation draws an independent diamond on top of the thread.

This is a small geometric difference with considerable impact on Nocten's signature visual identity.

**Fix**

- Preserve the existing 30-gu diamond.
- Break the thread approximately 8–10 gu on each side of the selection centre.
- Join both sides to the lower diamond edges using cubic Bézier curves.
- Round the four corners to approximately 1.5 gu.
- Use a 1.8-gu Selection stroke with a 0.7-gu dark outer keyline.
- Animate the combined geometry as one object.

**Files:** `NoctenHud.java`, `HotbarLayout.java`, `Ui.java`, new `ThreadRenderer.java`.

## 13. HUD — The thread and UI geometry look aliased

The thin hotbar curve, pause rail and Theme thread show staircase artifacts. The effect becomes particularly obvious on a flat background.

**Fix**

- Replace sequences of tiny rectangles with an antialiased triangle strip or SDF geometry renderer.
- Calculate curves analytically at physical framebuffer resolution.
- Use a minimum visible stroke of 1.5 physical pixels.
- Maintain approximately 1 gu for structural lines and 1.8 gu for progress.
- Share the geometry renderer across the HUD, Pulse, Theme and pause rail.

**Files:** `Ui.java`, `NoctenHud.java`, `HubScreen.java`, `ThemeScreen.java`, `PulseScreen.java`.

## 14. HUD — Equipment sits too high relative to the reference

In the real capture, the boots and durability value align closer to the health row. In the approved prototype, they sit alongside the hotbar items and shield.

This creates an unnecessary diagonal jump between equipment and offhand.

**Fix**

- Move the equipment group down approximately 18–21 gu at the default layout.
- Align its visual centre with the offhand centre within 2 gu.
- Keep 3 gu between the equipment icon and percentage.
- Reserve a stable 18-gu width for durability percentages.
- Display a clear low-durability state at 15%, with an optional warning at 5%.

**Files:** `HudExtras.java`, `StudioScreen.java`, `HotbarLayout.java`.

## 15. HUD — Lore needs better information hierarchy

The compact pennant is close to the approved reference. Expanded lore becomes dense, particularly when secondary metadata appears below the main effects.

The real Theme preview is substantially taller than its reference, partly because it displays extra sample content.

**Fix**

- Cap compact lore width at approximately 235 gu.
- Use 8-gu horizontal padding and 4-gu vertical padding.
- Separate item name, effects and metadata into visual groups.
- Use 9-gu line height for primary effects and 8-gu for metadata.
- Show four primary lines in the standard expanded preview.
- Preserve complete server lore through an explicit full-detail mode.
- Replace ambiguous `+13` with a discoverable hint such as `+13 · Alt` when space permits.

**Files:** `NoctenHud.java`, `LoreModel.java`, `SlotSwitchController.java`, `ThemeScreen.java`.

## 16. HUD — Critical health resembles a screen border

The current critical-health capture shows a rigid translucent pink rectangle around the entire viewport. It resembles a debugging overlay or window border.

**Fix**

- Replace the 3-gu flat border with an inward 24–32-gu gradient.
- Place the strongest Danger color in the corners.
- Reduce centre-edge opacity to approximately 12–18%.
- Pulse slowly between 18% and 32% opacity.
- Keep the numeric HP indicator and red thread.
- Provide independent settings for vignette, damage flash and heartbeat.
- Use a static subtle vignette with Reduced Motion.

**Files:** `HudExtras.java`, `StatusRows.java`, `Settings.java`, `SettingsScreen.java`.

## 17. HUD — Damage feedback temporarily obscures remaining health

In the critical-health screenshot, seven white hearts dominate the three remaining red hearts. The information a player needs most becomes visually subordinate.

**Fix**

- Reduce the solid white hold from 350 ms to approximately 120–160 ms by default.
- Transition lost health into a translucent muted-danger ghost.
- Drain the ghost over approximately 300–450 ms.
- Keep remaining health fully saturated throughout the animation.
- Offer Classic, Subtle and Off damage feedback.
- Always preserve absorption, poison, wither and freezing distinctions.

This deliberately revises the existing motion specification.

**Files:** `StatusRows.java`, `Settings.java`, `product/MOTION.md`.

## 18. HUD Studio — It needs to become a genuine layout editor

The current editor exposes five movable widgets and a keyboard instruction panel. The central hotbar, health, hunger, XP and lore remain largely outside the editing model.

For a HUD customization mod, this is the biggest functional gap.

**Fix**

Support independent editing for:

- Hotbar group.
- Health and absorption.
- Hunger.
- XP level and progress.
- Item lore.
- Equipment and offhand.
- Compass and coordinates.
- Status effects.
- Performance.
- Biome title.
- Air and mount health where supported.

Add a linked-group model so the default composition remains easy to preserve.

**Files:** `StudioScreen.java`, `StudioLayout.java`, `WidgetOffsets.java`, `NoctenHud.java`, `StatusRows.java`, `HudExtras.java`.

## 19. HUD Studio — Missing per-widget scale, opacity and anchors

Global HUD size is insufficient for players who want a larger compass, smaller potion timers or a more prominent health display.

**Fix**

Add a contextual inspector approximately 120–145 gu wide with:

| Property | Range |
|---|---|
| Scale | 50–200%, 5% steps |
| Opacity | 20–100%, 5% steps |
| X / Y | Editable gu values |
| Anchor | Nine screen anchors |
| Visibility | Always, contextual, hidden |
| Lock position | Toggle |
| Reset widget | Action |

Support scroll-wheel scaling while holding Ctrl and precise numeric entry.

**Files:** `StudioScreen.java`, `WidgetOffsets.java`, `StudioLayout.java`, `Settings.java`, `HudExtras.java`.

## 20. HUD Studio — Undo operates at the wrong granularity

Each drag update calls `WidgetOffsets.set()`, which pushes a history snapshot. A single drag can consume much of the 64-entry undo history.

Visibility and full-set changes also bypass layout undo.

**Fix**

- Capture the original state on mouse-down.
- Apply temporary changes during movement.
- Push exactly one history entry on release.
- Group held-arrow movement into one entry until 250 ms of inactivity.
- Include scale, visibility, alignment and reset in the same history.
- Add visible Undo and Redo controls.

**Files:** `WidgetOffsets.java`, `StudioScreen.java`, `NoctenState.java`.

## 21. Settings — The horizontal layout is excessively stretched

At 1080p, the label is around x=380 while its toggle is around x=1440. The player must visually trace a large empty area to connect them.

The screenshot also has a huge amount of unused lower space.

**Fix**

At a 640-gu width, use approximately:

- 16-gu outer margins.
- 88-gu navigation column.
- 12-gu column gaps.
- 290-gu settings column.
- Remaining width for contextual help.
- 21–23-gu row height.
- 4-gu internal row padding.

Bring controls closer to labels and use a subtle horizontal highlight across the active row. Centre the complete composition on ultrawide displays.

**Files:** `SettingsScreen.java`, `Ui.java`.

## 22. Settings — Toggles and focus states are ambiguous

A filled white diamond and an outlined dark diamond carry too many meanings simultaneously. The same geometry represents toggles, selection, focus and decoration.

**Fix**

- Use a 24 × 10-gu switch track.
- Position the knob left for Off and right for On.
- Fill the active track with Thread at 65% opacity.
- Display `On` or `Off` in the contextual description.
- Reserve hollow row diamonds for navigation.
- Apply a 10% Selection background to the focused row.
- Provide a minimum 16 × 16-gu hit area for small controls.

**Files:** `Ui.java`, `SettingsScreen.java`, `ThemeScreen.java`.

## 23. Settings — Search exists, but behaves like an invisible command mode

Typing immediately modifies the query. There is little indication of input focus, and editing capabilities are limited. Zero-result recovery is minimal.

**Fix**

- Add a visible search field with a magnifying-glass icon and caret.
- Support Ctrl+F, Ctrl+A, paste, Delete, Home and End.
- Esc clears the current query before leaving Settings.
- Add a clickable clear icon.
- Search aliases such as `HP`, `hearts`, `armor`, `durability`, `FPS` and `potions`.
- Show matching category breadcrumbs.
- Make Studio-only features discoverable through search results that open the correct inspector.

**Files:** `SettingsScreen.java`, `Canvas.java`, `StudioScreen.java`.

## 24. Settings — Saving on every slider movement is a performance risk

The settings update path synchronously saves properties and invalidates the slot controller. The slider can invoke this repeatedly during a drag.

That creates unnecessary disk activity and potential inconsistent HUD animation.

**Fix**

- Keep slider edits in memory during interaction.
- Persist on mouse release or after 300 ms of keyboard inactivity.
- Skip unchanged values.
- Rebuild the lore controller only when its relevant settings change.
- Use immutable snapshots and serialized background writes where appropriate.
- Flush pending settings safely on disconnect or shutdown.

**Files:** `SettingsScreen.java`, `NoctenState.java`, `Settings.java`, `SlotSwitchController.java`.

## 25. Theme — The editor lacks the reference's material depth

The real panels appear flat, blue-grey and heavily outlined. The prototype uses deeper glass, restrained highlights, soft shadows and a subtle darkening behind the upper palette.

**Fix**

- Use Glass mixed with Shade for the panel base at approximately 88–92% opacity.
- Add a 0.5-gu upper edge highlight at 15% white.
- Replace the uniform border with a subtle 8–12% edge.
- Add a 5-gu soft shadow with a 2-gu downward offset.
- Use 6-gu corner radii.
- Add an upper Shade gradient fading to zero around y=80 gu.
- Give role swatches white outlines and soft ambient shadows.

**Files:** `ThemeScreen.java`, `Ui.java`, `Backdrop.java`, `SharpWorld.java`.

## 26. Theme — Profile preview can be misleading

The existing implementation previews the active HUD profile. Editing an inactive profile can therefore produce changes that are saved without appearing in the HUD.

**Fix**

- Temporarily render the selected editing profile.
- Show `Previewing Combat` or `Previewing Exploration`.
- Restore the actual active profile when leaving.
- When editing multiple profiles, show mixed values explicitly.
- Keep Shift automation suspended for preview purposes only.
- Changing editing scope must not silently overwrite unrelated customizations.

**Files:** `ThemeScreen.java`, `NoctenState.java`, `ShiftController.java`, `NoctenHud.java`.

## 27. Theme — The color editor needs professional editing controls

The visual color controls are attractive, but the workflow remains relatively slow for players who already know the colors they want.

**Fix**

- Make the displayed hexadecimal value editable.
- Support six-digit hex paste and copying.
- Add a two-dimensional saturation/lightness picker with a hue strip.
- Provide previous/current color swatches.
- Double-click a slider to restore its default.
- Add individual role resets and recent colors.
- Show the final clamped color when theme safety limits apply.
- Provide undo for palette changes.

Keep the mathematically correct `261°` hue for `#B9A0E7`. The reference's `300°` value is inaccurate.

**Files:** `ThemeScreen.java`, `ThemeStyle.java`, `Ui.java`, `Canvas.java`.

## 28. Theme — Preview thumbnails do not represent the actual HUD accurately

The current thumbnails use simplified diamonds and placeholder-like elements. The reference shows miniature versions of the complete HUD.

Contrast scores are derived from representative scene averages, which can hide local readability problems.

**Fix**

- Reuse the production HUD rendering path for thumbnail composition.
- Render scaled hearts, hunger, items, equipment and the real selected node.
- Include genuine low-health content in Combat.
- Measure contrast across several sampled regions behind the actual text.
- Label scores as estimates when using static scene data.
- Clicking a scene should expand it into a full-size preview.
- Keep the world and these previews independent of the player's current inventory.

**Files:** `ThemeScreen.java`, `NoctenHud.java`, `StatusRows.java`, `Contrast.java`.

## 29. Prism — The pack matrix is difficult to understand

Some cells use tiny dots, others hollow diamonds, selected diamonds, dark diamonds or larger focus diamonds. Their meanings are not immediately clear.

In the real capture, the Server pack column looks meaningful even when no server pack is available.

**Fix**

Define a consistent four-state language.

| State | Representation |
|---|---|
| Unavailable | No interactive marker |
| Available | 5-gu hollow diamond |
| Selected | 8-gu Thread diamond with white outline |
| Focused | Additional 12-gu Selection ring |

- Show a 160-ms tooltip explaining which pack currently supplies each asset.
- Hide or explicitly label an absent server pack.
- Disable impossible selections.
- Add a compact legend.
- Keep locked resources visibly distinct.
- Change the instructional text according to the active input device.

**Files:** `PrismScreen.java`, `PrismMix.java`, `PrismRuntime.java`.

## 30. Prism — The layout will not scale well with real pack collections

The screenshot contains a manageable number of packs. Many players use substantially larger collections, longer names and multiple compatibility warnings.

The current evenly distributed columns and single-line unused-pack list are fragile.

**Fix**

- Enforce a minimum column width of 62 gu.
- Horizontally scroll the pack grid when necessary.
- Pin asset names and the resulting provider column.
- Replace the unused-pack row with a searchable, scrollable drawer.
- Include pack icon, resolution, compatibility and source.
- Show full names on hover or focus.
- Add a clear empty state and an **Open resource packs folder** action.

**Files:** `PrismScreen.java`, `PrismRuntime.java`, `Ui.java`.

## 31. Prism — Preview and application are too easily confused

Hovering changes the displayed effective result, clicking persists a choice and actual resources change after reload. These are three distinct states with insufficient separation.

**Fix**

- Label hover changes explicitly as `Preview`.
- Keep selections in a draft.
- Display a persistent footer such as `3 changes pending`.
- Provide **Apply & reload**, **Discard** and **Undo**.
- Include a before/after provider summary.
- Make Hold to see the world explain when the currently loaded world still reflects the old mix.
- Warn before closing with unapplied changes.

**Files:** `PrismScreen.java`, `PrismRuntime.java`, `PrismStore.java`, `PrismMix.java`.

## 32. Nexus — Commands are visually attractive but difficult to learn

Nine unfamiliar icons replace the hotbar. Only the currently selected command is explained. The static `1 to 9 · V close` hint also assumes default bindings.

The source polls physical number keys directly.

**Fix**

- Show small slot numbers under each command icon.
- On first use, display all command names above their respective slots.
- Offer an optional persistent labels mode.
- Support mouse selection through an optional cursor-based mode.
- Support arrow navigation and Enter confirmation.
- Resolve bindings from Minecraft's actual mappings.
- Allow users to reorder commands, remove unused actions and assign their own shortcuts.
- Preserve the selected hotbar slot without transient gameplay changes.

**Files:** `NexusController.java`, `Nexus.java`, `NoctenClient.java`, `SettingsScreen.java`.

## 33. Onboarding — Too much reading, too little demonstration

The first page explains the product through a large card while most of the actual HUD is obscured. The side cards resemble clipped content. The empty gap between the main card, progress thread and controls weakens the composition.

**Fix**

Replace the current sequence with four short interactive steps.

1. Choose Compact, Balanced or Detailed.
2. Switch slots and try expanded lore.
3. Open Nexus and select a harmless preview command.
4. Choose a theme, HUD scale and motion preference.

Use a 260-gu-wide card, a maximum of three lines of explanatory text, a clearly visible live HUD and progress controls approximately 12 gu beneath the card.

Provide **Use defaults**, **Skip**, **Back** and **Replay introduction**. Use actual bindings throughout.

**Files:** `OnboardingScreen.java`, `NoctenState.java`, `SettingsScreen.java`, `NexusController.java`.

## 34. Profiles — Missing player-controlled profile management

Automatic Exploration/Combat switching is a strong feature. Server overrides already exist. Players still need editable profiles for building, PvP, recording, exploration and modpacks.

**Fix**

Add a dedicated profile manager with:

- Create, duplicate, rename and delete.
- Per-server and per-dimension assignments.
- Manual override with a visible return-to-automatic action.
- Adjustable Combat hold duration, defaulting to 8 seconds.
- Rule priority and a small explanation of why a profile is active.
- Optional per-profile widget layout, theme and resource mix.

Prevent deleting the last usable profile.

**Files:** `Shift.java`, `ShiftController.java`, `Settings.java`, `ClientPrefs.java`, `HubScreen.java`, new `ProfilesScreen.java`.

## 35. Performance — Blur restoration uses expensive full-frame operations

`SharpWorld` copies a full-resolution framebuffer, applies blur and reconstructs the sharp region with narrow vertical strips. The pause rail and Theme screen can generate substantial rendering work.

This is particularly relevant at 1440p, 4K and high-refresh-rate displays.

**Fix**

- Replace the vertical strip ramp with one gradient-mask shader pass.
- Reuse allocated render targets.
- Use quarter- or half-resolution blur where visually acceptable.
- Skip restoration work when blur is disabled.
- Provide Off, Low and High material quality.
- Cache static geometry and pack previews.
- Measure additional CPU and GPU frame time at 1080p and 4K.
- Target less than 0.5 ms additional CPU time for the normal HUD and less than 2 ms additional GPU time for menus on the chosen reference hardware.

These are proposed performance budgets.

**Files:** `SharpWorld.java`, `Backdrop.java`, `mixin/GameRendererMixin.java`, `ThemeScreen.java`, `Ui.java`, version-specific `HudBridge.java`.

---

# P2 — Polish

## 36. Pause and Hub — Improve hierarchy without redesigning the rail

The pause rail is one of the closest matches to its prototype. The main remaining issue is that every entry carries nearly identical visual weight.

The secondary links also spread farther horizontally than the prototype.

**Fix**

- Preserve the rail's 23-gu left position.
- Use approximately 10-gu main labels and 7-gu metadata.
- Use 18.5-gu row spacing.
- Reduce inactive primary text opacity to approximately 85%.
- Keep the selected row fully white.
- Animate its 2-gu horizontal indent over 120 ms.
- Use narrower 8-gu gaps between secondary links.
- Add a restrained separator before Save and quit.
- Explain unfamiliar module names through contextual descriptions after 350 ms of hover or focus.

**Files:** `HubScreen.java`, `Ui.java`, `Entry.java`.

## 37. Compass and effects — Improve readability and customization

The current compass pointer is a filled lilac triangle with a dark outline. The prototype uses a lighter outlined pointer. The directions disappear too aggressively toward the edges.

The effects column does not explain effect names or levels.

**Fix**

- Use a 6 × 4-gu Selection pointer with a 0.65-gu Shade outline.
- Keep adjacent cardinal directions at a minimum 45% opacity.
- Use tabular numerals for coordinates and timers.
- Allow individual toggles for heading, coordinates, biome and dimension.
- Add optional XYZ labels.
- Support effect names, amplifier levels and configurable expiry thresholds.
- Provide an optional compact two-column effect layout.

**Files:** `HudExtras.java`, `Settings.java`, `SettingsScreen.java`, `StudioScreen.java`.

## 38. Shared UI — Add purposeful motion and predictable timing

Most of the interface would benefit from motion that connects state changes. Overusing springs on every control would make the mod feel sluggish.

**Fix**

| Interaction | Recommended duration |
|---|---:|
| Hover highlight | 80 ms |
| Focus movement | 100 ms |
| Toggle | 120 ms |
| Dropdown | 140 ms |
| Rail opening | 180 ms |
| Panel transition | 180–220 ms |
| Profile change notification | 1.5 s |
| Tooltip delay | 350 ms |

Keep the hotbar spring critically damped. With Reduced Motion, eliminate travel and scale transitions while retaining short opacity feedback.

**Files:** `Spring.java`, `Canvas.java`, `Ui.java`, `HubScreen.java`, `ThemeScreen.java`, `product/MOTION.md`.

## 39. Settings — Preset sharing and recovery are missing

Users cannot conveniently transfer an entire HUD configuration between installations or share a layout with friends.

**Fix**

- Add **Export preset**, **Import preset** and **Duplicate preset**.
- Use versioned, human-readable JSON.
- Include layout, palette, typography, visibility and profile rules.
- Exclude server addresses, seen-item history and Echo history by default.
- Validate imported values before applying.
- Preview a summary of differences.
- Allow importing only Theme, Layout or Everything.
- Automatically create a recovery snapshot before importing.

**Files:** `Settings.java`, `ThemeStyle.java`, `WidgetOffsets.java`, `NoctenState.java`, new `PresetCodec.java`, new `PresetScreen.java`.

## 40. Visual testing — The current capture environment hides real problems

The superflat world is useful for alignment checks. It is insufficient for judging contrast, visual competition, scene-dependent readability and motion.

The large shield and effect particles also obscure parts of several captures.

**Fix**

Create repeatable capture fixtures for:

- Bright snow.
- Dark caves.
- Dense forests.
- Nether lava.
- Rain and water.
- Combat with multiple effects.
- Mounted and underwater gameplay.
- Long translated strings.
- Long server item lore.
- Resource-pack collections containing 20+ packs.

Capture clean HUD comparisons with particles disabled, followed by separate stress tests using normal gameplay conditions. Include screenshots before and after each significant UI change and motion recordings for interactive states.

**Files:** Fabric client game-test suite, `docs/screenshots.md`, `docs/accessibility.md`, `docs/status.md`.

---

# Missing functions and expected features

The distinction between missing, partial and existing functionality matters here. Nocten already implements several features that the screenshots alone would not reveal.

| Function | Current state | Recommendation |
|---|---|---|
| Per-widget positioning | Partial | Extend beyond the five Studio widgets |
| Per-widget scaling | Missing | 50–200% with numeric input |
| Per-widget opacity | Missing | Independent opacity and contextual fading |
| Widget anchors | Partial | Nine anchors and responsive positioning |
| Widget locking | Missing | Prevent accidental movement |
| Snap guides | Partial | Edges, centre lines and nearby widgets |
| Layout presets | Missing | Compact, Balanced, Detailed, Minimal |
| Configuration import/export | Missing | Versioned portable presets |
| Named custom HUD profiles | Limited | Full profile management |
| Per-server profiles | Existing | Improve visibility and management |
| Per-dimension profiles | Missing | Overworld, Nether, End and custom dimensions |
| Automatic combat profile | Existing | Configurable trigger rules and duration |
| Settings search | Existing | Proper editable field and cross-module results |
| Undo and redo | Partial | Transaction-based history across every editor |
| Contextual tooltips | Partial | Consistent hover and keyboard-focus descriptions |
| Key rebinding | Existing | Extend to mouse buttons and complete module shortcuts |
| Key conflict detection | Existing | Add direct conflict resolution |
| Theme editing | Existing | Improve workflow, portability and preview |
| Theme color picker | Partial | Editable hex, copy/paste and recent colors |
| Prism presets | Existing | Rename, delete, export and recovery |
| Resource-pack rollback | Incomplete | Restore last successfully applied mix |
| Numeric health | Partial | Always, critical only or hidden |
| Armor points display | Missing by design | Optional vanilla-compatible indicator |
| Durability display | Partial | All pieces, held items and configurable thresholds |
| Coordinate formatting | Limited | XYZ labels, dimension conversion and precision |
| Effect customization | Limited | Names, levels, sorting and expiry warnings |
| Crosshair customization | Missing | Optional shape, size, color and dynamic feedback |
| HUD hiding rules | Limited | Inventory, recording, peaceful periods and individual contexts |
| Mouse-only operation | Partial | Accessible editing and alternative command selection |
| Keyboard-only operation | Partial | Reach every control without a mouse |
| Screen narration | Incomplete | Accessible labels, state announcements and focus |
| High Contrast mode | Incomplete | Independent accessibility preset |
| Reduced Motion | Existing | Extend consistently to every transition and damage effect |
| First-run onboarding | Existing | Interactive configuration and replay |
| Configuration recovery | Partial | Persistent warnings, backup and restore |
| Reset all / safe mode | Incomplete | Recover the default HUD with a dedicated shortcut |
| Localization | Needs expansion | Externalize hardcoded UI strings and test longer translations |

## Features I would deliberately keep optional

Nocten should protect its lightweight identity. Adding every common HUD module to the default screen would undermine the approved design.

These additions belong in optional modules, disabled by default:

- FPS, ping and frame-time graphs.
- Armor points and exact durability.
- Keystrokes and CPS.
- Inventory preview.
- Clock and playtime.
- Directional damage indicators.
- Waypoints and navigation.
- Custom crosshair.
- Recording and streaming profiles.
- Always-visible numeric health and hunger.

The approved Exploration HUD should remain the default experience.

---

# The 10 changes that would make the biggest visible difference

Ranked by perceptual impact across the product.

| Rank | Change | Expected impact |
|---:|---|---|
| 1 | **Implement genuinely antialiased typography** | Immediately improves every single screen and removes the strongest visual discrepancy with the prototypes. |
| 2 | **Rebuild Prism's background, contrast and marker hierarchy** | Transforms the weakest major menu into a readable, intentional interface. |
| 3 | **Implement continuous antialiased thread and selection-knot geometry** | Gives Nocten a polished and recognizable signature element. |
| 4 | **Turn HUD Studio into a complete visual editor** | Makes customization a defining product feature. |
| 5 | **Rework glass materials, shadows and edge lighting** | Restores the depth and atmosphere of the approved Theme prototype. |
| 6 | **Compact Settings and improve focus and toggle states** | Makes the interface easier to scan and substantially less empty. |
| 7 | **Replace the critical-health rectangle with a soft vignette** | Makes combat feedback feel integrated with gameplay. |
| 8 | **Correct equipment alignment and refine lore hierarchy** | Improves the screen players spend most of their time looking at. |
| 9 | **Render real HUD content inside Theme previews** | Makes personalization feel tangible and trustworthy. |
| 10 | **Replace passive onboarding with interactive configuration** | Gives new players immediate understanding and ownership of their HUD. |

**My recommendation:** preserve the approved visual direction. Nocten does not need another wholesale redesign. Its greatest opportunity is to bring the rendering, editing experience and interaction quality up to the standard already established by its prototypes.
