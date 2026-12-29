# Proofs of concept (product/TECH_NOTES.md), decisions

The brief listed six proofs of concept. After the HUD and menus were built and measured in game, each one was
re-judged against what the product needs now. Nothing below is a claim of a test that was not run.

| # | Proof of concept | Decision | Why |
|---|---|---|---|
| 1 | One blurred world copy per frame, shared by all panels | **Done in another form** | The pause rail keeps the world sharp on the right by copying the frame before the GUI draws (`SharpWorld`, `GameRendererMixin`) and using the game's own blur once per frame, with a ramp (`Canvas.rampedBlur`). No custom blur pipeline: the game's blur is allowed once per frame and that is all the menus need. |
| 2 | Pennant shader (swallowtail, tint, fading opacity) | **Dropped** | The approved images show a rounded glass bar, not a swallowtail flag (docs/status.md, Pennant). The bar is drawn with sprites and fills; no shader is needed, so there is no pipeline to keep alive on Vulkan and OpenGL. |
| 3 | Thread and node as a ribbon mesh with a soft edge | **Replaced by strokes** | The thread is a handful of rotated quads (`Ui.bar`, about 200 fills instead of about 3500 one-pixel rectangles) and the node a rounded stroke (core `Knot`). Profiled: the change saves about 0.4 ms a frame; a custom mesh would save little more and needs a render pipeline per loader. True anti-aliasing is still missing (the GUI pipeline has no multisampling); the soft under-stroke hides most of it. |
| 4 | The same shapes in a LabyMod 4 addon | **Shared sources** | `fabric/common/client` is synchronised into `labymod/`, so the shapes are the same code. The addon builds; it has never been run in a client (docs/labymod.md). |
| 5 | Luminance behind the HUD, read late and asynchronously | **Dropped** | Readability is solved without sampling the world: a local Shade backing (`Ui.protect`), opaque secondary text, High contrast. The Theme editor estimates contrast from scene samples taken once, not per frame. An asynchronous GPU read-back would add a stall risk for no visible gain. |
| 6 | MSDF text for names and numbers | **Dropped** | Each face exists at oversample 2, 3, 4 and 6 and `Ui.sync()` picks the one closest to the window's pixels per gu, so glyphs are drawn near 1:1 (docs/status.md, #01). MSDF would need a custom text pipeline and would still send server lore through the game font. |

If any of these returns, keep it behind a switch that is off by default, as the brief asked.
