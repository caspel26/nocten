# Note tecniche (ricerca del 28 dicembre 2026, da riverificare)

Nulla è stato compilato o provato in Minecraft.

## Verificato in documentazione o segnalazioni
- **Vulkan è il renderer predefinito da 26.4** (8 dicembre 2026), OpenGL è il ripiego. Fonte terza: https://suegofaults.com/minecraft-guides/minecraft-java-vulkan-default-26-4/
- Mojang consiglia di usare le API di rendering interne e lasciare OpenGL: https://www.minecraft.net/en-us/article/another-step-towards-vibrant-visuals-for-java-edition
- Fabric registra gli elementi HUD con `HudElementRegistry`: https://docs.fabricmc.net/develop/rendering/hud
- I metodi pronti di `GuiGraphicsExtractor` disegnano forme rettangolari; per il resto `BufferBuilder`. Scissor rettangolare e annidabile: https://docs.fabricmc.net/develop/rendering/gui-graphics
- La sfocatura vanilla è ammessa una volta per frame, poi eccezione `Can only blur once per frame`: https://github.com/Luke100000/ImmersiveAircraft/issues/357
- La guida HUD di LabyMod 4 descrive tre tipi di widget e non cita geometria, sfocatura o shader: https://dev.labymod.net/pages/addon/features/hud-widgets/

## Proof of concept, in ordine di rischio
1. Copia sfocata del mondo, una per frame, condivisa da tutti i pannelli. Senza usare la sfocatura vanilla.
2. Shader per Pennant: coda di rondine, tinta, opacità sfumata. Su Vulkan e su OpenGL.
3. Filo e nodo come mesh a nastro con bordo sfumato, ricostruita solo durante l'animazione.
4. Le stesse forme in un addon LabyMod 4.
5. Luminanza dietro l'HUD: lettura ridotta e in ritardo di qualche frame, senza bloccare la GPU.
6. Testo MSDF per nomi e numeri. La lore del server passa sempre dal font di Minecraft, per non perdere i glifi.

## Ripiego
Senza sfocatura: tinta piena. Senza forme curve: curvature 0. Il design deve restare riconoscibile.

## Architettura suggerita
Nucleo comune senza dipendenze grafiche (stato, layout, molle, temi, analisi lore) e un renderer per piattaforma e famiglia di versioni. Partire da 26.4 più una sola versione precedente.

## Differenze fra prototipo e gioco
Il prototipo usa Canvas 2D. Scene, sprite, item e lore sono originali. L'oggetto in mano è solo una sagoma per occupare lo spazio.
