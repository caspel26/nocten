# Specifica HUD: Thread ibrido con Pennant

Unità: gu. Schermo alto 360 gu, `u = altezza / 360`. `x` parte dal centro, `y` dall'alto.
Le posizioni degli sprite si arrotondano al pixel: `round(v * u) / u`.

## Filo
- Curva: `base(x) = 351 - 10 * curvature * (sqrt(1 + (x/70)^2) - 1)`. Curvature 0–1.6, 0 = rettilinea.
- Estensione da -150 a 150, con dissolvenza alle punte.
- Tre tratti sovrapposti: scuro 3.4 gu, bianco 1 gu al 62%, esperienza 2 gu in `structure`.
- Opacità del tratto scuro: `0.28 + 0.40 * need`. `need` è la luminanza media dietro la hotbar divisa per 0.45, massimo 1.
- Esperienza: da x = -106 a 106. In punta un rombo bianco, nascosto se è a meno di 13 gu dal nodo.

## Slot
- Nove, `x = (i - 4) * 24`, centro `y = base(x) - 14.5`. Item 16×16 a 1×, ombra 1 gu.
- Quantità: 8 gu bold, allineata a destra in (+9.5, +10), solo se maggiore di 1.
- Durabilità: barra 13×1 gu a y +8.2, solo se l'item è danneggiato. Chiara sopra il 50%, ambra sopra il 20%, poi rossa.
- Numeri dei tasti: solo con Alt, in alto a sinistra dell'item.

## Selezione
- Il filo sale, forma un rombo di semidiagonale 15 gu e ridiscende: un solo tratto continuo, 1.9 gu, colore `selection`.
- Interno in `deep` all'84%. L'item non viene ingrandito.
- Lo slot di arrivo si accende al 60% nello stesso frame, il nodo lo raggiunge.
- Slot vuoto: il nodo resta, nessuna lore.

## Vita, livello, fame
- Riga `y = base(x) - 35.5`. Cuori da x = -92, passo 8. Fame da x = 20, passo 8, si svuota da sinistra come in vanilla. Livello a x = 0.
- Sprite 9×9 del resource pack attivo.
- Danno: i cuori persi restano bianchi 350 ms, poi si svuotano.
- Assorbimento: seconda riga, 8 gu più in alto.
- Oltre 20 HP: ogni cuore vale un decimo del massimo, con numero `31 / 40` a sinistra.
- Da 6 HP in giù: numero grande a sinistra, tratto sinistro del filo rosso, bordi rossi disattivabili. Da 4 HP in giù i cuori tremano.

## Laterali
- Offhand x = -166. Pezzo critico x = -214, icona più percentuale. Set completo solo su richiesta, da x = -252.
- Effetti in alto a destra: icona e tempo, senza cornice. A 10 s o meno passano a destra della fame (x = 112).
- Bussola in alto al centro, coordinate sotto. Nascoste in combattimento.
- Bioma: titolo da 24 gu, circa 4 s, solo al cambio di zona.
- FPS e ping: spenti di default.

## Pennant
- Asta sullo slot, 1.4 gu, colore del nome dato dal server. Nome 15 gu, 13 in combattimento. Righe 8 gu, interlinea 10.2, riga vuota 4.5.
- Direzione: slot 1–4 verso sinistra, 5–9 verso destra. Testo sempre allineato a sinistra.
- Estremità a coda di rondine a 45°, massimo 11 gu. Nessun bordo.
- Vetro: mondo sfocato (raggio 5 gu), `deep` al 52%, `background` dal 46 al 70% in base alla luminanza. Opacità 100% all'asta, 42% in punta.
- Base a `y = 305`, più in alto agli slot esterni per seguire la curva, con assorbimento o con Alt.
- Action bar presente: si alza di 17 gu.
- Altezza massima del testo: 76 gu allo slot 5, 236 altrove. Oltre: `Scroll · n more`, rotella con Alt premuto.

## Modalità lore
| Modalità | Comportamento |
|---|---|
| Compact | Nome e prime 2 righe non vuote, poi `Alt · n more`. In combattimento solo il nome. |
| Expanded | Tutte le righe |
| Original | Tutte le righe, font attivo di Minecraft |
| Structured | Allinea solo righe `chiave: valore` a due segmenti. Il resto resta invariato. |
| Disabled | Nessuna lore |

Colori illeggibili: si schiariscono verso il bianco finché il contrasto arriva a 5,2:1.
Item aggiornato in mano: riappare solo la riga cambiata, per 1500 ms.

## Misure sui render 1920×1080
| | Attuale (ricostruita) | Thread ibrido |
|---|---|---|
| Schermo alterato, giorno, senza lore | 29,2% | 2,2% |
| Contrasto testo grigio della lore, neve | 2,4:1 | 5,7:1 |
| Contrasto testo grigio della lore, giorno | 3,8:1 | 6,0:1 |

## Accettazione
Nove scenari e quattro risoluzioni senza sovrapposizioni; mirino e action bar liberi con lore di 19 righe; 20 cambi slot al secondo senza pannelli accumulati; leggibile con curvature 0 e con tutti i temi; stesse informazioni con Reduced motion.
