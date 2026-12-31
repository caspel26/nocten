# Death screen and chat

The last two vanilla screens that clashed with Nocten. Both follow one rule: Nocten redraws, the game decides. Every
behaviour stays vanilla's own code; Nocten changes pixels and routes input.

Settings > HUD has two choices, **Death screen** and **Chat style**, each Nocten (default) or Vanilla. They are
per-profile like the other HUD rows (core `Settings.Features.deathScreen` / `chatStyle`, enum `Settings.Skin`); a
settings file without them reads Nocten (`SettingsTest.deathScreenAndChatStyleRoundTripAndDefaultWhenAbsent`).
Search finds them by death, died, respawn, game over, hardcore, spectate, score / chat, message, input, command,
suggestions, autocomplete and similar words.

## Death screen

### Look

Grid: the screen is 360 gu tall (as every Nocten screen), centred on any width.

| Part | Spec |
|---|---|
| World | The menu blur (theme's Blur, ramped in with the veil), a 23% neutral grey wash that drains the colour, the theme's veil at 65%, darker bands at the top (110 gu) and bottom (120 gu). Paper: the pale sheet of every Paper menu. High contrast: opaque veil. |
| Title | `You Died!` / `Game Over!` (vanilla's translated title) in **Grenze capitals**, tracked 2.4 gu, up to 2.5x (narrower on small windows), at y = 100, a faint shadow, a soft light behind it. The face is rasterised for its real size (`Ui.displayFace`), not a magnified body raster. Hardcore: the danger text tone. |
| Thread | A calm arc across 84% of the width (at most 500 gu) at y = 146, dipping 3.5 gu at its centre, fading out at both ends, 0.9 gu, with its soft light. Hardcore: danger. |
| Knot | The only ornament: a hollow diamond (9 gu) at the dip, a 3-gu diamond inside, "its light gone out". Hardcore: the inner diamond is danger. |
| Cause | Vanilla's cause-of-death component, its own colours, links and hovers kept, in IBM Plex (Ui.STRONG) and the secondary text colour, wrapped to 360 gu, centred under the thread. |
| Score | `SCORE` (from vanilla's "Score: %s" string, so it follows the language) small in Plex, the number in Grenze. |
| Actions | Two glass actions side by side (stacked when the window is too narrow), 20 gu tall: **Respawn** (or **Spectate World**) lit as the primary face, **Title Screen** as a glass card. Focus is the **backlight** (pointer or keyboard, one at a time, the label brightens); keyboard focus adds the one ring. No pills, no outlines for selection. |
| Delay | Vanilla's one-second wait: both actions at half opacity, a thin thread fills under Respawn over that second. |
| Draft report | When an unsent report draft exists (26.4 shows it on its button), the same `icon/draft_report` sprite sits at the right end of Title Screen. |

### Motion

Veil 0 to 650 ms; title fades and rises 6 gu from 120 ms; the thread draws left to right from 260 ms over 950 ms with a
light at its head, the knot appearing as the thread reaches it; cause from 560 ms, score from 680 ms, actions from
780 ms (420 ms each). The actions are ready when vanilla's buttons wake (1 s). **Reduced motion**: no entrance at all,
everything is there at once (the blur too). High contrast: no lights.

### How it is built

- `GuiDeathMixin` (Gui): the exact vanilla `DeathScreen` handed to `setScreen` (the combat-kill packet) and the one
  `setScreen(null)` builds itself for a dead player (`@ModifyExpressionValue` on the `NEW`) become
  `NoctenDeathScreen`. Both hooks are optional (`require = 0, expect = 0`).
- `DeathScreenMixin` (DeathScreen): a duck interface `DeathSkin.Source` with `@Shadow` fields (cause, hardcore,
  player). `DeathSkin.replace` swaps only screens that implement it: if the mixin is dropped, the screen stays
  vanilla. Its optional second hook gives the quit question (`DeathScreen.TitleConfirmScreen`, vanilla) the Nocten
  veil instead of the red gradient while the setting is on.
- `NoctenDeathScreen` (fabric/v26_x, synced into LabyMod) **subclasses DeathScreen**: vanilla's `init`, `tick` (the
  one-second delay), buttons, `player.respawn()`, the quit question with its own delay, hardcore / spectate, the
  reporting draft check and the narration of its widgets all run unchanged. The shim hands drawing to the shared
  `DeathSkin`, which moves vanilla's two buttons onto the Nocten actions (invisible hit targets), so a click is
  vanilla's own click. Arrows / Tab move the focus, Enter / Space call the vanilla button's `onPress` (nothing happens
  while it is inactive). Clicks on nothing are swallowed, so vanilla's invisible text positions can never be clicked;
  a link in the cause opens through vanilla's `clickUrlAction`. Hover tooltips of the cause come from an invisible
  (opacity 0, never drawn) pass of vanilla's text collector over the Nocten-drawn lines.
- Widgets other mods add to the death screen are drawn where they put them, with their own look.

### Limits

- **Desaturation is approximated**: a neutral grey wash plus the veil over the blur. There is no colour-matrix
  shader in the GUI pipeline.
- The quit question keeps vanilla's buttons and font (only its backdrop is Nocten's). On 26.4 Esc does nothing there,
  as in vanilla.
- 26.4's draft-report tooltip on Title Screen is not shown (the icon is).
- A resize runs vanilla's `init` again, and with it the one-second delay (vanilla behaves the same).

## Chat

### Look

| Part | Spec |
|---|---|
| Message strips | Each line's black bar becomes the theme's dark glass (`mix(background, deep, 0.55)`) at **vanilla's opacity** (Text Background Opacity and the HUD fade still decide it), a soft right end (the last 10 units fade out) instead of a hard edge, and a hairline **thread** 2.4 units inside the left edge in the structure colour. Trust markers draw over the edge as before. High contrast: nearly opaque, white thread. |
| Input field | The flat bar becomes a rounded glass field with the **Nocten focus ring** (the selection colour, white with High contrast) and a faint outer ring, a light along its top edge and a soft glow at its left; fades in over 120 ms when the chat opens (at once with Reduced motion). |
| Suggestions and usage | Vanilla's command suggestion rows and the usage / error line take the same glass and thread. Only while the chat screen is open (command blocks keep theirs). |
| Paper | The chat stays dark (warm Paper ink glass): it is part of the HUD drawn over the world, and vanilla's white chat text needs a dark ground. |

### How it is built (LabyMod-safe)

Three tiny `@WrapWithCondition` hooks on single `fill(IIIII)V` calls, all `require = 0, expect = 0`; nothing else in
the chat is touched, and a missed hook leaves that part vanilla:

- `ChatStripMixin`: the `fill` inside `ChatComponent$DrawingBackgroundGraphicsAccess.fill` and
  `$DrawingFocusedGraphicsAccess.fill` (the two drawing back-ends). Only pure black fills (backgrounds) are taken; the
  scroll bar keeps its colours. The click-capture back-end never fills. `ChatLiftMixin` (the lift above the hearts)
  changes the layout height and is untouched.
- `ChatInputMixin`: the first `fill` in `ChatScreen.extractRenderState` (the bar behind the EditBox).
- `ChatSuggestionsMixin`: the `fill`s in `CommandSuggestions$SuggestionsList.extractRenderState` and
  `CommandSuggestions.extractUsage` in the list's dark colour (the dotted "more" marks stay white).

Message text, fonts, colours, click and hover events, scrolling, signatures and trust markers, the queue line, the
EditBox (typing, caret, formatting, IME), history and command suggestions (Tab, arrows, tooltips) are vanilla.

### Limits

- **LabyMod draws its own chat messages** (with player heads); the vanilla back-ends are never loaded there, so the
  message strips stay LabyMod's. The input field and the suggestion list are restyled in LabyMod too (checked in its
  dev client).
- No timestamps (not asked for).
