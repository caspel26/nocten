/* Caspel Essentials — HUD prototype engine.
   Everything is laid out in Minecraft GUI units (gu): height is always 360 gu, 1 gu = 1 item texel.
   Sprites are only ever drawn at whole multiples and snapped to device pixels. */
const HUD = (() => {
  const THEMES = {
    lilac: { name: 'Lilac Nights', p: '#B9A0E7', a: '#7952BB', s: '#5F3DA5', d: '#2A1F45', bg: '#0D0D10', h: '#A687EA', hi: '#F1E9FF' },
    ember: { name: 'Ember', p: '#F0B27A', a: '#C4622D', s: '#8F3F1E', d: '#3A1D14', bg: '#100C0A', h: '#FF9A5A', hi: '#FFF0DF' },
    tide: { name: 'Tide', p: '#8FD6CF', a: '#2F8F8A', s: '#1F6A70', d: '#12343B', bg: '#0A0F11', h: '#5FC9C0', hi: '#E6FFFB' },
  };
  const MC = { black: '#000000', dblue: '#0000AA', dpurple: '#AA00AA', gold: '#FFAA00', gray: '#AAAAAA', dgray: '#555555', blue: '#5555FF', green: '#55FF55', aqua: '#55FFFF', red: '#FF5555', pink: '#FF55FF', yellow: '#FFFF55', white: '#FFFFFF' };
  const g = (t, c = 'gray', s = '') => [t, MC[c] || c, s];
  // Sample items. Server lore is a plain list of styled runs: no structure is assumed.
  const ITEMS = [
    { id: 'axe', name: 'Timber Axe', c: '#FFD27A', dur: [1290, 1561], lore: [[g('Efficiency VII')], [g('Unbreaking III')], [], [g('Fells the whole tree at once.', 'yellow')], [g('Sneak to cut a single log.', 'dgray')]] },
    { id: 'bow', name: 'Stormcaller of the Ninth Tide', c: '#7FD4FF', dur: [212, 384], lore: [
      [g('Bow Power: '), g('+318', 'red')], [g('Draw Speed: '), g('+22%', 'green')], [g('Critical Chance: '), g('+14%', 'green')], [g('Soulbound', 'dpurple')], [],
      [g('Ability: Undertow ', 'gold', 'b'), g('HOLD SNEAK', 'yellow', 'b')], [g('Arrows leave a current that drags')], [g('enemies toward the point of impact.')], [g('Every third shot summons a '), g('Tidal', 'aqua'), g(' bolt')], [g('for '), g('240%', 'red'), g(' of your bow power.')], [g('Mana Cost: '), g('60', 'blue')], [g('Cooldown: '), g('12s', 'green')], [],
      [g('"The sea remembers who it lost."', 'dgray', 'i')], [], [g('Quiver Slot I: '), g('Barbed Tips', 'green')], [g('Quiver Slot II: '), g('Empty', 'dgray')], [],
      [g('LEGENDARY BOW', 'gold', 'b')]] },
    null,
    { id: 'fruit', name: 'Honeyed Quince', c: '#FFFFFF', n: 6, lore: [[g('Restores 8 hunger over 5s.')], [g('Consumable', 'blue')]] },
    { id: 'sword', name: 'Moonlit Blade', c: '#C9A6FF', dur: [1561, 1561], lore: [
      [g('Damage: '), g('+42', 'red')], [g('Requires Level 15', 'yellow')], [], [g('Ability: Crescent Cut ', 'gold', 'b'), g('RIGHT CLICK', 'yellow', 'b')], [g('Slash in a wide arc for '), g('160%', 'red'), g(' damage')], [g('and slow enemies for 3 seconds.')], [g('Cooldown: '), g('8s', 'green')], [], [g('Souls: '), g('1,204', 'aqua')], [g('EPIC SWORD', 'dpurple', 'b')]] },
    { id: 'potion', name: 'Veil Draught', c: '#FF9BFF', n: 3, lore: [[g('Invisibility (3:00)', 'blue')], [g('Brewed under a new moon.', 'dgray', 'i')]] },
    { id: 'bread', name: 'Bread', c: '#FFFFFF', n: 24, lore: [] },
    { id: 'bucket', name: 'Water Bucket', c: '#FFFFFF', lore: [] },
    { id: 'torch', name: 'Torch', c: '#FFFFFF', n: 41, lore: [] },
  ];
  const F = { name: '"Grenze"', data: '"IBM Plex Sans Condensed"', px: '"Jersey 10"' };

  /* ---------- colour ---------- */
  const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
  const A = (h, a) => { const c = rgb(h); return `rgba(${c[0]},${c[1]},${c[2]},${a})`; };
  const L = c => { const f = x => (x /= 255) <= .03928 ? x / 12.92 : ((x + .055) / 1.055) ** 2.4; return .2126 * f(c[0]) + .7152 * f(c[1]) + .0722 * f(c[2]); };
  const lifted = {};
  // adaptive contrast: raise a server colour toward white, hue kept, until it clears the ratio on the dark ground
  function lift(h, ratio = 5.2, ground = .022) {
    const k = h + ratio; if (lifted[k]) return lifted[k];
    let c = rgb(h), t = 0; while ((L(c) + .05) / (ground + .05) < ratio && t < 1) { t += .04; c = rgb(h).map(x => x + (255 - x) * t); }
    return lifted[k] = '#' + c.map(x => Math.round(x).toString(16).padStart(2, '0')).join('');
  }

  /* ---------- assets ---------- */
  const spr = {}, dark = {}, white = {}; const bgs = {};
  const mk = (w, h) => { const c = document.createElement('canvas'); c.width = Math.max(1, Math.round(w)); c.height = Math.max(1, Math.round(h)); return c; };
  const img = src => new Promise((r, j) => { const i = new Image(); i.onload = () => r(i); i.onerror = j; i.src = src; });
  async function loadSprites(base = '') {
    const names = await (await fetch(base + 'sprites.json')).json(); const at = await img(base + 'sprites.png');
    names.forEach((n, i) => {
      const s = /^[hfe]_/.test(n) ? 9 : 16, c = mk(s, s), x = c.getContext('2d'); x.drawImage(at, (i % 12) * 16, (i / 12 | 0) * 16, s, s, 0, 0, s, s); spr[n] = c;
      for (const [o, col] of [[dark, '#08040f'], [white, '#ffffff']]) { const d = mk(s, s), y = d.getContext('2d'); y.drawImage(c, 0, 0); y.globalCompositeOperation = 'source-in'; y.fillStyle = col; y.fillRect(0, 0, s, s); o[n] = d; }
    });
  }
  async function loadScene(name, src) { bgs[name] = bgs[name] || await img(src || 'bg/' + name + '.jpg'); return bgs[name]; }

  /* A "surface" = one output size + scene: background, one shared blur, luminance probe */
  function surface(W, H, scene) {
    const im = bgs[scene], base = mk(W, H), x = base.getContext('2d'); x.imageSmoothingQuality = 'high';
    const sw = Math.min(im.width, im.height * W / H), sh = sw * H / W; x.drawImage(im, (im.width - sw) / 2, (im.height - sh) / 2, sw, sh, 0, 0, W, H);
    const q = 6, sm = mk(W / q, H / q), y = sm.getContext('2d'); y.drawImage(base, 0, 0, sm.width, sm.height);
    const bl = mk(W / q, H / q), z = bl.getContext('2d'); const r = 5 * (H / 360) / q; z.filter = `blur(${r}px)`; z.drawImage(sm, 0, 0);
    if (z.filter === undefined || z.filter === 'none') { const t = mk(sm.width / 6, sm.height / 6); t.getContext('2d').drawImage(sm, 0, 0, t.width, t.height); z.drawImage(t, 0, 0, bl.width, bl.height); }
    const pr = mk(64, 36), p = pr.getContext('2d', { willReadFrequently: true }); p.drawImage(base, 0, 0, 64, 36); const d = p.getImageData(0, 0, 64, 36).data;
    const lum = (x0, y0, x1, y1) => { let s = 0, n = 0; for (let j = Math.max(0, y0 * 36 | 0); j < Math.min(36, Math.ceil(y1 * 36)); j++) for (let i = Math.max(0, x0 * 64 | 0); i < Math.min(64, Math.ceil(x1 * 64)); i++) { const o = (j * 64 + i) * 4; s += L([d[o], d[o + 1], d[o + 2]]); n++; } return n ? s / n : 0; };
    return { W, H, u: H / 360, gw: W / (H / 360), base, blur: bl, lum, layer: mk(W, H), mask: mk(W, H) };
  }

  /* ---------- state ---------- */
  // lore never crosses the crosshair: when its body would sit on the centre column it is capped, otherwise it may grow
  const fresh = (o = {}) => Object.assign({
    hud: 'thread', lore: 'pennant', mode: 'compact', lines: 2, sel: 4, hp: 20, max: 20, abs: 0, hstate: 'red', food: 17, foodState: 'full', xp: .62, level: 27,
    curve: 1, theme: 'lilac', combat: false, alt: false, offhand: true, warn: { id: 'boots', pct: 12 }, armorAll: false, effects: [['strength', 70], ['speed', 32]], nav: true, biome: '', perf: false, server: false, held: true, reduced: false, items: ITEMS, opacity: 1,
    // animated values
    sx: null, open: 1, linesA: 1, ghost: null, dir: null, facing: 42, scroll: 0, diff: null, pulse: 0, grow: null, shown: true, biomeA: 1,
  }, o);

  const PITCH = 24, X = i => (i - 4) * PITCH;
  const hyp = (x, k) => (Math.sqrt(1 + (x / 70) ** 2) - 1) * k;

  /* ---------- drawing ---------- */
  function draw(ctx, sf, S) {
    const { u, gw, W, H } = sf, T = THEMES[S.theme], cx = gw / 2; const gh = 360; let c = ctx;
    ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.globalAlpha = 1; ctx.drawImage(sf.base, 0, 0); ctx.setTransform(u, 0, 0, u, 0, 0); ctx.lineJoin = 'round'; ctx.lineCap = 'round';
    const snap = v => Math.round(v * u) / u;
    const sx = S.sx == null ? X(S.sel) : S.sx; const items = S.items, it = items[S.sel];
    // luminance under the hotbar → how much help the strokes need (0 dark … 1 snow)
    const need = Math.min(1, sf.lum(.33, .86, .67, 1) / .45);

    const sprite = (n, x, y, k = 1, sh = .55, src = spr) => { const s = src[n]; if (!s) return; const w = s.width * k; c.imageSmoothingEnabled = false; const X0 = snap(x - w / 2), Y0 = snap(y - w / 2); if (sh) { const a = c.globalAlpha; c.globalAlpha = a * sh; c.drawImage(dark[n], X0, Y0 + k, w, w); c.globalAlpha = a; } c.drawImage(s, X0, Y0, w, w); c.imageSmoothingEnabled = true; };
    const font = (fam, size, w = 600, st = '') => { c.font = `${st} ${w} ${size}px ${fam}, sans-serif`; };
    // HUD text with a tight dark edge: readable on snow without a box
    const text = (s, x, y, col, al = 'left', edge = .8) => { c.textAlign = al; c.textBaseline = 'alphabetic'; if (edge) { if (edge > .7) { c.lineWidth = 1.5; c.strokeStyle = A('#08040f', .34 + .2 * need); c.strokeText(s, x, y + .3); } c.fillStyle = A('#08040f', .62); c.fillText(s, x, y + .9); } c.fillStyle = col; c.fillText(s, x, y); };
    const rhomb = (x, y, r, k = 2.2) => { c.beginPath(); const q = k; c.moveTo(x - q, y - r + q); c.quadraticCurveTo(x, y - r, x + q, y - r + q); c.lineTo(x + r - q, y - q); c.quadraticCurveTo(x + r, y, x + r - q, y + q); c.lineTo(x + q, y + r - q); c.quadraticCurveTo(x, y + r, x - q, y + r - q); c.lineTo(x - r + q, y + q); c.quadraticCurveTo(x - r, y, x - r + q, y - q); c.closePath(); };
    const rr = (x, y, w, h, r) => { c.beginPath(); c.roundRect(x, y, w, h, r); };
    // glass: shared blur clipped by the current path, then tint
    const glass = (tint, a) => { c.save(); c.clip(); c.globalAlpha *= 1; c.drawImage(sf.blur, 0, 0, gw, gh); c.fillStyle = A(tint, a); c.fillRect(0, 0, gw, gh); c.restore(); };

    /* world-side feedback */
    if (S.held && it) heldItem(c, sf, it.id);
    if (S.hp <= 6 && S.hud !== 'arc') { const k = (.34 + .12 * S.pulse) * (1 - S.hp / 9); for (const s of [0, 1]) { const gr = c.createLinearGradient(s ? gw : 0, 0, s ? gw - 110 : 110, 0); gr.addColorStop(0, `rgba(150,8,34,${k * 1.5})`); gr.addColorStop(1, 'rgba(150,8,34,0)'); c.fillStyle = gr; c.fillRect(0, 0, gw, gh); } }
    c.save(); c.strokeStyle = 'rgba(255,255,255,.92)'; c.lineWidth = 1; c.lineCap = 'butt'; c.beginPath(); c.moveTo(cx - 4.5, 180); c.lineTo(cx + 4.5, 180); c.moveTo(cx, 175.5); c.lineTo(cx, 184.5); c.stroke(); c.restore();

    /* ----- shared pieces ----- */
    const hearts = (x0, step, yf, dirR = 1) => { // left → right like vanilla
      const n = 10, unit = S.max / n; const gho = S.ghost == null ? S.hp : S.ghost;
      for (let i = 0; i < n; i++) {
        const x = x0 + i * step, y = yf(x) + (S.hp <= 4 && !S.reduced ? Math.round(Math.sin(i * 7 + S.pulse * 9)) * .7 : 0), v = S.hp / unit - i, gv = gho / unit - i;
        let k = v >= 1 ? 'h_' + S.hstate : v >= .5 ? 'h_' + S.hstate + '_half' : 'h_empty'; sprite(k, x, y);
        if (v < .99 && gv > v + .01 && gv >= .5) { c.globalAlpha = .9; sprite('h_flash', x, y, 1, 0); c.globalAlpha = 1; }
        if (S.abs / 2 > i) sprite('h_gold', x, y - 8);
      }
    };
    const food = (x0, step, yf) => { for (let i = 0; i < 10; i++) { const x = x0 + i * step, v = S.food / 2 - (9 - i); sprite(v >= 1 ? 'f_' + S.foodState : v >= .5 ? 'f_' + S.foodState + '_half' : 'f_empty', x, yf(x)); } };
    const slotItem = (i, x, y) => {
      const t = items[i]; if (!t) return; sprite(t.id, x, y, 1, .6);
      if (t.dur && t.dur[0] < t.dur[1]) { const p = t.dur[0] / t.dur[1], X0 = snap(x - 6.5), Y0 = snap(y + 8.2); c.fillStyle = A('#08040f', .8); c.fillRect(X0 - .5, Y0 - .5, 14, 2); c.fillStyle = p > .5 ? '#e9e4f4' : p > .2 ? '#ffc45e' : '#ff6b7d'; c.fillRect(X0, Y0, snap(13 * p), 1); }
      if (t.n > 1) { font(F.data, 8, 700); text(t.n, x + 9.5, y + 10, '#fff', 'right', 1); }
    };
    const keys = (x, y, i) => { font(F.data, 6.6, 700); text(i + 1, x, y, i === S.sel ? T.hi : '#fff', 'center', 1); };
    const effectsPromoted = (x, y) => { const e = S.effects.filter(e => e[1] <= 10); e.forEach((f, i) => { const X0 = x + i * 30; sprite('e_' + f[0], X0, y); font(F.data, 9, 700); text(f[1] + 's', X0 + 7, y + 3, '#ffb3bd', 'left', 1); }); };
    const warnPiece = (x, y) => { if (S.armorAll) return; if (!S.warn) return; sprite(S.warn.id, x, y); font(F.data, 8.4, 700); text(S.warn.pct + '%', x + 10, y + 3.4, '#ff9aa8', 'left', 1); };
    const armorRow = (x, y) => { [['helm', 88], ['chest', 71], ['legs', 64], ['boots', 12]].forEach(([n, p], i) => { const q = x + i * 20; sprite(n, q, y); c.fillStyle = A('#08040f', .8); c.fillRect(snap(q - 6.5), snap(y + 8), 14, 2); c.fillStyle = p > 50 ? '#e9e4f4' : p > 20 ? '#ffc45e' : '#ff6b7d'; c.fillRect(snap(q - 6), snap(y + 8.5), snap(13 * p / 100), 1); }); };

    let anchorY = 312, slotY, topY; // where lore may start

    /* ================= EVOLUTION A — THREAD ================= */
    if (S.hud === 'thread' || S.hud === 'knot') {
      const V2 = S.hud === 'knot'; // approved direction: hearts, level and hunger sit above the slots, the thread is shorter
      const k = 10 * S.curve, base = x => (V2 ? 351 : 344) - hyp(x, k), iy = x => base(x) - 14.5, R = 15; slotY = iy;
      const x0 = V2 ? -150 : -214, x1 = -x0, cy = iy(sx);
      // the thread: one stroke that ties a diamond knot around the held item
      const run = (a, b) => { for (let x = a; x < b; x += 3) c.lineTo(cx + x, base(x)); c.lineTo(cx + b, base(b)); };
      const knot = () => { const m = 9.5, h = 3.4; c.quadraticCurveTo(cx + sx - .6, base(sx) + .4, cx + sx - h, cy + R - h); c.lineTo(cx + sx - R + 2, cy + 2); c.quadraticCurveTo(cx + sx - R, cy, cx + sx - R + 2, cy - 2); c.lineTo(cx + sx - 2, cy - R + 2); c.quadraticCurveTo(cx + sx, cy - R, cx + sx + 2, cy - R + 2); c.lineTo(cx + sx + R - 2, cy - 2); c.quadraticCurveTo(cx + sx + R, cy, cx + sx + R - 2, cy + 2); c.lineTo(cx + sx + h, cy + R - h); c.quadraticCurveTo(cx + sx + .6, base(sx) + .4, cx + sx + m, base(sx + m)); };
      const whole = () => { c.beginPath(); c.moveTo(cx + x0, base(x0)); run(x0, sx - 9.5); knot(); run(sx + 9.5, x1); };
      // seat: state lands on the new slot in the same frame, the knot follows
      const seat = (x, a) => { rhomb(cx + x, iy(x), R - .4, 2); c.fillStyle = A(T.d, a); c.fill(); };
      if (Math.abs(sx - X(S.sel)) > 2) seat(X(S.sel), .6); seat(sx, .84);
      const end = c.createLinearGradient(cx + x0, 0, cx + x1, 0), fade = (col, a, m = 1) => { const q = c.createLinearGradient(cx + x0, 0, cx + x1, 0); q.addColorStop(0, A(col, 0)); q.addColorStop(.1, A(col, a * .7 * m)); q.addColorStop(.24, A(col, a)); q.addColorStop(.76, A(col, a)); q.addColorStop(.9, A(col, a * .7 * m)); q.addColorStop(1, A(col, 0)); return q; };
      whole(); c.lineWidth = 3.4; c.strokeStyle = fade('#08040f', .28 + .4 * need); c.stroke();
      whole(); c.lineWidth = 1; c.strokeStyle = fade('#ffffff', .62); c.stroke();
      if (S.hp <= 6) { c.beginPath(); c.moveTo(cx - 200, base(-200)); run(-200, -112); if (V2) { c.beginPath(); c.moveTo(cx - 140, base(-140)); run(-140, -104); } c.lineWidth = 1.2; c.strokeStyle = A('#ff6b7d', .7 + .3 * S.pulse); c.stroke(); }
      // XP is the lit part of the same thread
      const xa = -106, xe = xa + 212 * S.xp; c.save(); c.beginPath(); c.rect(cx + xa, 0, xe - xa, gh); c.clip(); whole(); c.lineWidth = 2; c.strokeStyle = T.p; c.stroke(); c.restore();
      whole(); c.save(); c.beginPath(); c.moveTo(cx + sx - 9.5, base(sx - 9.5)); knot(); c.lineWidth = 1.9; c.strokeStyle = T.hi; c.stroke(); c.restore();
      if (Math.abs(xe - sx) > 13) { rhomb(cx + xe, base(xe), 2.6, .5); c.fillStyle = '#08040f'; c.fill(); rhomb(cx + xe, base(xe), 1.9, .3); c.fillStyle = '#fff'; c.fill(); }
      for (let i = 0; i < 9; i++) slotItem(i, cx + X(i), iy(X(i)));
      if (V2) {
        const hy = x => iy(x - cx) - 21; hearts(cx - 92, 8, hy); food(cx + 20, 8, hy); font(F.data, 9.6, 700); text(S.level, cx, hy(cx) + 3.6, T.p === '#B9A0E7' ? '#D9C6FF' : T.hi, 'center', 1);
        if (S.hp <= 6) { font(F.name, 17, 700); text(S.hp % 1 ? S.hp.toFixed(1) : S.hp, cx - 101, hy(cx - 96) + 5, '#ff9aa8', 'right', 1); }
        if (S.max > 20) { font(F.data, 8, 700); text(S.hp + ' / ' + S.max, cx - 100, hy(cx - 96) + 4, '#fff', 'right', 1); }
        if (S.offhand) sprite('shield', cx - 166, base(-150) - 11); if (!S.armorAll) warnPiece(cx - 214, base(-150) - 11); else armorRow(cx - 252, base(-150) - 11); effectsPromoted(cx + 112, hy(cx + 100));
      } else {
      hearts(cx - 193, 8, x => base(x - cx) - 8); food(cx + 121, 8, x => base(x - cx) - 8);
      font(F.data, 9, 700); text(S.level, cx, 357.4, T.hi, 'center', 1);
      if (S.hp <= 6) { font(F.name, 17, 700); text(S.hp % 1 ? S.hp.toFixed(1) : S.hp, cx - 113, base(-113) - 17, '#ff9aa8', 'right', 1); }
      if (S.max > 20) { font(F.data, 8, 700); text(S.hp + ' / ' + S.max, cx - 114, base(-150) - 13, '#fff', 'right', 1); }
      if (S.offhand) sprite('shield', cx - 218, base(-218) - 10);
      if (!S.armorAll) warnPiece(cx - 262, base(-240) - 11); else armorRow(cx - 188, base(-160) - 24 - (S.abs ? 8 : 0));
      effectsPromoted(cx + 126, base(150) - 23);
      }
      if (S.alt) for (let i = 0; i < 9; i++) if (i !== S.sel) V2 ? keys(cx + X(i) - 9.5, iy(X(i)) - 3.2, i) : keys(cx + X(i), iy(X(i)) - 10.5, i);
      anchorY = V2 ? (S.abs ? 299 : 307) : 310;
    }

    /* ================= EVOLUTION B — CRESCENT ================= */
    if (S.hud === 'crescent') {
      const E = 146, yc = x => 332 - 7 * S.curve * (x / 96) ** 2, th = x => 14.6 * Math.max(0, 1 - (x / E) ** 2) ** (S.curve > .05 ? .62 : .16), bulge = x => 3.2 * Math.exp(-(((x - sx) / 11) ** 2)); slotY = yc;
      const up = x => yc(x) - th(x) - bulge(x), lo = x => yc(x) + th(x) + bulge(x) * .55;
      const shape = () => { c.beginPath(); c.moveTo(cx - E, yc(-E)); for (let x = -E; x <= E; x += 2) c.lineTo(cx + x, up(x)); for (let x = E; x >= -E; x -= 2) c.lineTo(cx + x, lo(x)); c.closePath(); };
      const edge = (f, a, b) => { c.beginPath(); for (let x = a; x < b; x += 2) c.lineTo(cx + x, f(x)); c.lineTo(cx + b, f(b)); };
      c.save(); c.shadowColor = 'rgba(8,4,15,.5)'; c.shadowBlur = 7 * u; c.shadowOffsetY = 2.5 * u; shape(); c.fillStyle = A(T.d, .5); c.fill(); c.restore();
      shape(); glass(T.d, .5 + .2 * need);
      const hl = c.createLinearGradient(cx - E, 0, cx + E, 0); hl.addColorStop(0, 'rgba(255,255,255,0)'); hl.addColorStop(.3, 'rgba(255,255,255,.42)'); hl.addColorStop(.62, 'rgba(255,255,255,.18)'); hl.addColorStop(1, 'rgba(255,255,255,0)');
      edge(up, -E, E); c.lineWidth = .8; c.strokeStyle = hl; c.stroke();
      // XP lives in the thickness of the lower rim
      const a0 = -128, a1 = 128, xe = a0 + (a1 - a0) * S.xp; edge(x => lo(x) - 1, a0, a1); c.lineWidth = 2; c.strokeStyle = 'rgba(8,4,15,.55)'; c.stroke(); edge(x => lo(x) - 1, a0, xe); c.lineWidth = 2; c.strokeStyle = T.p; c.stroke();
      // facet: a cut, bevelled plane, not a glowing button
      const R = 14.8, fx = cx + sx, fy = yc(sx); const facet = (x, y, a) => { rhomb(x, y, R, 1.6); c.fillStyle = A(T.bg, a); c.fill(); };
      if (Math.abs(sx - X(S.sel)) > 2) facet(cx + X(S.sel), yc(X(S.sel)), .55); facet(fx, fy, .78);
      c.lineCap = 'round'; c.lineWidth = 2; c.strokeStyle = T.hi; c.beginPath(); c.moveTo(fx - R + 1, fy); c.lineTo(fx, fy - R + 1); c.lineTo(fx + R - 1, fy); c.stroke(); c.strokeStyle = T.a; c.beginPath(); c.moveTo(fx - R + 1, fy + .8); c.lineTo(fx, fy + R - 1); c.lineTo(fx + R - 1, fy + .8); c.stroke();
      for (let i = 0; i < 9; i++) slotItem(i, cx + X(i), yc(X(i)));
      const hy = x => yc(x - cx) - th(x - cx) - 8.2; hearts(cx - 92, 8, hy); food(cx + 20, 8, hy);
      font(F.data, 9.6, 700); text(S.level, cx, hy(cx) + 4 - (Math.abs(sx) < 14 ? 2.6 * (1 - Math.abs(sx) / 14) : 0), T.p === '#B9A0E7' ? '#D9C6FF' : T.hi, 'center', 1);
      if (S.hp <= 6) { font(F.name, 17, 700); text(S.hp % 1 ? S.hp.toFixed(1) : S.hp, cx - 101, hy(cx - 96) + 5, '#ff9aa8', 'right', 1); }
      if (S.max > 20) { font(F.data, 8, 700); text(S.hp + ' / ' + S.max, cx - 100, hy(cx - 96) + 4, '#fff', 'right', 1); }
      if (S.offhand) { sprite('shield', cx - 164, yc(-130) + 2); }
      if (!S.armorAll) warnPiece(cx - 212, yc(-130) + 2); else armorRow(cx - 250, yc(-130) + 2);
      effectsPromoted(cx + 112, hy(cx + 100));
      if (S.alt) for (let i = 0; i < 9; i++) if (i !== S.sel) keys(cx + X(i), yc(X(i)) - 7.5, i);
      anchorY = S.abs ? 290 : 298;
    }

    /* ================= CURRENT — reconstruction of Ethereal Arc ================= */
    if (S.hud === 'arc') {
      const yc = x => 326 - 13.5 * (x / 108) ** 2, P27 = 27, XA = i => (i - 4) * P27; const ax = S.sx == null ? XA(S.sel) : S.sx / PITCH * P27; slotY = x => yc(x / PITCH * P27);
      const vg = c.createLinearGradient(0, 230, 0, 360); vg.addColorStop(0, 'rgba(13,9,24,0)'); vg.addColorStop(1, 'rgba(13,9,24,.5)'); c.fillStyle = vg; c.fillRect(0, 230, gw, 130);
      const pill = (x, y, w, h) => { rr(x, y, w, h, h / 2); glass(T.d, .5); c.lineWidth = .6; c.strokeStyle = 'rgba(255,255,255,.45)'; c.stroke(); };
      c.beginPath(); for (let x = -120; x <= 120; x += 3) c.lineTo(cx + x, yc(x) - 17); c.quadraticCurveTo(cx + 134, yc(120) - 18, cx + 130, yc(120)); c.quadraticCurveTo(cx + 130, yc(120) + 14, cx + 112, yc(112) + 18); for (let x = 112; x >= -112; x -= 3) c.lineTo(cx + x, yc(x) + 18); c.quadraticCurveTo(cx - 130, yc(120) + 14, cx - 130, yc(120)); c.quadraticCurveTo(cx - 134, yc(120) - 18, cx - 120, yc(120) - 17); c.closePath(); glass(T.d, .5); c.lineWidth = .7; c.strokeStyle = 'rgba(255,255,255,.4)'; c.stroke();
      const ln = (a, b, w, col) => { c.beginPath(); for (let x = a; x <= b; x += 2) c.lineTo(cx + x, yc(x) + 20.5); c.lineWidth = w; c.strokeStyle = col; c.stroke(); }; ln(-117, 117, .8, 'rgba(255,255,255,.4)'); ln(-117, -117 + 234 * S.xp, 1.7, T.p); { const x = -117 + 234 * S.xp; rhomb(cx + x, yc(x) + 20.5, 2, .2); c.fillStyle = '#fff'; c.fill(); }
      const k = 13 / 16; for (let i = 0; i < 9; i++) if (i !== S.sel) { const t = items[i]; if (!t) continue; c.imageSmoothingEnabled = false; c.drawImage(spr[t.id], cx + XA(i) - 6.5, yc(XA(i)) - 6.5, 13, 13); c.fillStyle = T.p; rhomb(cx + XA(i), yc(XA(i)) + 11.5, .9, 0); c.fill(); if (t.n > 1) { font(F.data, 6.4, 700); text(t.n, cx + XA(i) + 10, yc(XA(i)) + 7, '#fff', 'right', 0); } }
      { const x = cx + ax, y = yc(ax), gr = c.createLinearGradient(x - 14, y - 14, x + 14, y + 14); gr.addColorStop(0, '#c0a0ff'); gr.addColorStop(1, '#4b2d86'); rhomb(x, y, 16.5, 4); c.fillStyle = gr; c.fill(); c.lineWidth = .9; c.strokeStyle = '#e8dcff'; c.stroke(); rhomb(x, y - 21, 2, .2); c.fillStyle = T.p; c.fill(); if (it) { c.imageSmoothingEnabled = false; c.drawImage(spr[it.id], x - 9.6, y - 9.6, 19.2, 19.2); } }
      pill(cx - 221, 300, 84, 19); pill(cx + 137, 300, 84, 19); const sc = 6.6; for (let i = 0; i < 10; i++) { const v = S.hp / 2 - i, q = S.food / 2 - i; c.imageSmoothingEnabled = false; c.drawImage(spr[v >= 1 ? 'h_red' : v >= .5 ? 'h_red_half' : 'h_empty'], cx - 215 + i * 7.3, 306.4, sc, sc); c.drawImage(spr[q >= 1 ? 'f_full' : q >= .5 ? 'f_full_half' : 'f_empty'], cx + 143 + i * 7.3, 306.4, sc, sc); }
      font(F.data, 8.4, 700); text(S.level, cx, 356.4, T.p, 'center', 0);
      S.effects.slice(0, 3).forEach((e, i) => { const y = 291 + i * 19; pill(11, y, 52, 16); sprite('e_' + e[0], 20, y + 8, 1, 0); font(F.data, 7.4, 700); text(fmt(e[1]), 30, y + 10.8, e[1] <= 10 ? '#ff8398' : '#fff', 'left', 0); });
      pill(gw - 106, 322, 95, 24); [['helm', 88], ['chest', 71], ['legs', 64], ['boots', 12]].forEach(([n, p], i) => { c.imageSmoothingEnabled = false; c.drawImage(spr[n], gw - 102 + i * 18.4, 327, 11, 11); c.fillStyle = p > 20 ? T.p : '#ff8398'; c.fillRect(gw - 101 + i * 18.4, 340.6, 9 * p / 100 + 1, .9); }); font(F.data, 7, 700); text('12%', gw - 14, 336, '#ff8398', 'right', 0);
      anchorY = 300;
    }

    if (S.alt && S.hud !== 'arc') anchorY -= 4;
    /* ----- server overlays: action bar, sidebar, chat (drawn by the server, not ours) ----- */
    if (S.server) {
      const oldAnchor = anchorY; font(F.px, 10.8, 400); text('❤ 1,240/1,240     ✎ 380/380 Mana', cx, oldAnchor - 6, '#ffb0b0', 'center', 1); anchorY = oldAnchor - 17;
      const L0 = [['REALM OF TIDES', MC.gold], ['', ''], ['Zone  Sunken Court', '#fff'], ['Boss  Warden of Moss', MC.red], ['Purse  48,112', MC.yellow], ['Party  3/5', MC.green], ['', ''], ['play.example.net', MC.gray]]; const h = L0.length * 10 + 6, y = 128; c.fillStyle = 'rgba(0,0,0,.34)'; c.fillRect(gw - 112, y, 112, h); L0.forEach((l, i) => { font(F.px, 10.8, 400); if (l[0]) text(l[0], i ? gw - 107 : gw - 56, y + 11 + i * 10, l[1], i ? 'left' : 'center', .4); });
      [['Mira: pull the left pylon first', '#fff'], ['Party > Oren: healing in 3', '#8fd3ff'], ['You found a Tide Shard!', MC.green]].forEach((l, i) => { c.fillStyle = 'rgba(0,0,0,.36)'; c.fillRect(2, 268 + i * 10, 168, 10); font(F.px, 10.8, 400); text(l[0], 5, 276 + i * 10, l[1], 'left', .4); });
    }

    /* ----- lore ----- */
    if (it && S.lore !== 'off' && S.mode !== 'off' && S.open > .01) lore();
    function runs(line, y, x, al, size, alpha) { // styled runs, colour kept and lifted only if unreadable
      const orig = S.mode === 'original', fam = orig ? F.px : F.data; const ms = line.map(r => { font(fam, size, orig ? 400 : r[2] === 'b' ? 700 : 600, r[2] === 'i' ? 'italic' : ''); return c.measureText(r[0]).width; }); const w = ms.reduce((a, b) => a + b, 0); let q = al === 'left' ? x : al === 'right' ? x - w : x - w / 2; c.globalAlpha = alpha;
      const ed = S.hud === 'arc' ? 0 : .5; line.forEach((r, i) => { font(fam, size, orig ? 400 : r[2] === 'b' ? 700 : 600, r[2] === 'i' ? 'italic' : ''); text(r[0], q, y, lift(r[1]), 'left', ed); q += ms[i]; }); c.globalAlpha = 1; return w;
    }
    function content() {
      let l = it.lore, exp = S.alt || S.mode === 'expanded' || S.mode === 'original' || S.mode === 'structured', more = 0; if (S.diff && it.id === S.diff.id) return { l: [l[S.diff.i]], more: 0, exp: false, diff: true };
      if (!exp) { const n = S.combat ? 0 : S.lines, full = l.filter(a => a.length).length; const v = []; for (const a of l) { if (v.length >= n) break; if (a.length) v.push(a); } more = full - v.length; l = v; }
      if (S.mode === 'structured' && !S.combat) { const kv = [], rest = []; for (const a of l) { const s = a.map(r => r[0]).join(''), m = /^([^:"]{2,22}): (.+)$/.exec(s); if (m && a.length === 2 && !/^Ability/.test(s)) kv.push(a); else rest.push(a); } while (rest[0] && !rest[0].length) rest.shift(); return { l: rest.filter((a, i) => a.length || (rest[i - 1] && rest[i - 1].length)), kv, more: 0, exp }; }
      return { l, more, exp };
    }
    function lore() {
      const sheet = S.hud === 'arc'; const o = S.open, la = S.linesA, C = content(); const LH = S.mode === 'original' ? 10 : 10.2, fs = S.mode === 'original' ? 10.8 : 8; const nameC = lift(it.c); const blank = 4.5;
      { if (S.scroll && C.exp) C.l = C.l.slice(Math.min(S.scroll, Math.max(0, C.l.length - 6))); const spans = S.lore === 'inscription' || (S.lore === 'pennant' && S.sel === 4) || sheet, cap = (spans ? (S.hud === 'knot' ? 76 : 92) : 236) - (S.server ? 17 : 0) - (C.kv ? C.kv.length * LH : 0); let h = 0, i = 0; for (; i < C.l.length; i++) { h += C.l[i].length ? LH : 4.5; if (h > cap) break; } if (i < C.l.length) { C.cut = C.l.slice(i).filter(a => a.length).length; C.l = C.l.slice(0, i); } }
      const hOf = l => l.reduce((a, r) => a + (r.length ? LH : blank), 0); const kv = C.kv || []; const wOf = l => { font(S.mode === 'original' ? F.px : F.data, fs, 700); return Math.max(0, ...l.map(r => c.measureText(r.map(q => q[0]).join('')).width)); };
      const drawLines = (x, y, al, w) => { let q = y; for (const r of kv) { runs([[r[0][0].replace(/: $/, ''), '#AAAAAA', '']], q, x, 'left', fs, la); runs([r[1]], q, x + 104, 'right', fs, la); q += LH; } if (kv.length) q += 3; for (const r of C.l) { if (r.length) runs(r, q, x, al, fs, la); q += r.length ? LH : blank; } const ft = C.cut ? `Scroll · ${C.cut} more` : C.more && !S.combat ? `Alt · ${C.more} more` : ''; if (ft) { c.globalAlpha = la; font(F.data, 7, 600); text(ft, x, q - .6, A('#ffffff', .72), al, .5); c.globalAlpha = 1; } };
      const bodyH = (hOf(C.l) + kv.length * LH + (kv.length ? 3 : 0) + (C.cut || (C.more && !S.combat) ? 9 : 0)) * 1;
      // glass that has no outline: it is densest at the source and dissolves past the text
      const veil = (x, y, w, h, dir, a, end = 'swallow', lead = 0) => { // end cut at 45°, same angle as the diamond
        const n = Math.min(h / 2, end === 'swallow' ? 11 : 16), p = k => x + dir * k; const lc = sf.layer, l = lc.getContext('2d'); l.setTransform(1, 0, 0, 1, 0, 0); l.globalCompositeOperation = 'source-over'; l.clearRect(0, 0, W, H); l.setTransform(u, 0, 0, u, 0, 0);
        l.save(); l.beginPath(); l.moveTo(p(0), y); if (end === 'swallow') { l.lineTo(p(w), y); l.lineTo(p(w - n), y + h / 2); l.lineTo(p(w), y + h); } else { l.lineTo(p(w - n), y); l.lineTo(p(w), y + n); if (h > 2 * n) l.lineTo(p(w), y + h - n); l.lineTo(p(w - n), y + h); } l.lineTo(p(0), y + h); l.closePath(); l.clip();
        l.drawImage(sf.blur, 0, 0, gw, gh); l.fillStyle = A(T.d, .52); l.fillRect(0, 0, gw, gh); l.fillStyle = A(T.bg, .46 + .24 * Math.min(1, sf.lum(.35, .68, .65, .88) / .5)); l.fillRect(0, 0, gw, gh); l.fillStyle = 'rgba(255,255,255,.16)'; l.fillRect(0, y, gw, .5); l.restore();
        l.globalCompositeOperation = 'destination-in'; const q = l.createLinearGradient(p(0), 0, p(w), 0); q.addColorStop(0, 'rgba(0,0,0,1)'); q.addColorStop(Math.max(.2, 1 - 34 / w), 'rgba(0,0,0,.97)'); q.addColorStop(1, 'rgba(0,0,0,.42)'); l.fillStyle = q; l.fillRect(0, 0, gw, gh); ctx.globalAlpha = a; ctx.drawImage(lc, 0, 0, gw, gh); ctx.globalAlpha = 1; };

      if (sheet) { // current tooltip card
        const w = Math.max(134, wOf(C.l) + 24), h = 26 + bodyH + 5, x = Math.min(Math.max(cx + (S.sel - 4) * 27, 20 + w / 2), gw - 20 - w / 2), y = Math.max(8, 296 - 13.5 * ((S.sel - 4) / 4) ** 2 - h); c.globalAlpha = o; rr(x - w / 2, y, w, h, 12); glass(T.d, .62); c.lineWidth = .7; c.strokeStyle = 'rgba(255,255,255,.4)'; c.stroke(); font(F.name, 13, 500); text(it.name, x, y + 15, '#fff', 'center', 0); drawLines(x, y + 27, 'center'); c.globalAlpha = 1; return;
      }
      if (S.lore === 'inscription') {
        const lineH = bodyH ? bodyH + 5 : 0, y0 = anchorY - 4 - lineH * la; const size = S.combat ? 15 : 20;
        const put = () => { font(F.name, size, 600); text(it.name, cx, y0, nameC, 'center', .55); if (bodyH) drawLines(cx - (kv.length ? 52 : 0), y0 + 12, kv.length ? 'left' : 'center'); };
        // halo: the darkened blur hugs the letterforms, there is no plate
        const lc = sf.layer, l = lc.getContext('2d'); l.setTransform(1, 0, 0, 1, 0, 0); l.globalCompositeOperation = 'source-over'; l.clearRect(0, 0, W, H); const m = sf.mask, z = m.getContext('2d'); z.setTransform(1, 0, 0, 1, 0, 0); z.clearRect(0, 0, W, H); z.setTransform(u, 0, 0, u, 0, 0); z.lineJoin = 'round'; const keep = c; c = z; z.save(); const st = z.strokeText.bind(z);
        z.lineWidth = 7; z.strokeStyle = '#000'; font(F.name, size, 600); z.textAlign = 'center'; z.strokeText(it.name, cx, y0); if (bodyH) { z.lineWidth = 9; let q = y0 + 12; const all = [...kv.map(r => [[r[0][0] + '          ' + r[1][0]]]), ...C.l]; for (const r of all) { font(S.mode === 'original' ? F.px : F.data, fs, 700); if (r.length) { z.globalAlpha = la; z.strokeText(r.map(a => a[0]).join(''), cx, q - .5); } q += r.length ? LH : blank; } if (C.cut || (C.more && !S.combat)) z.strokeText(C.cut ? `Scroll · ${C.cut} more` : `Alt · ${C.more} more`, cx, q); } z.restore(); c = keep;
        l.filter = `blur(${4 * u}px)`; l.drawImage(m, 0, 0); l.drawImage(m, 0, 0); l.filter = 'none'; l.globalCompositeOperation = 'source-in'; l.drawImage(sf.blur, 0, 0, W, H); l.globalCompositeOperation = 'source-atop'; l.fillStyle = A(T.d, .5); l.fillRect(0, 0, W, H); l.fillStyle = A(T.bg, .34); l.fillRect(0, 0, W, H);
        c.globalAlpha = o; c.drawImage(lc, 0, 0, gw, gh); c.globalAlpha = o; put(); c.globalAlpha = 1; return;
      }
      if (S.lore === 'pennant') {
        const dir = S.dir || (S.sel < 4 ? -1 : 1); font(F.name, S.combat ? 13 : 15, 600); const nw = c.measureText(it.name).width; const w = Math.max(nw, C.l.length || kv.length ? wOf(C.l) : 0, kv.length ? 104 : 0, C.more ? 40 : 0) + 30; const full = (S.combat ? 17 : 20) + (bodyH ? bodyH + 5 : 0); const h = (S.combat ? 17 : 20) + (full - (S.combat ? 17 : 20)) * la; const x = cx + sx; const far = sx + dir * w; // the flag clears whatever the curve lifts under it
        let by = anchorY - 2; if (S.hud === 'thread') by = Math.min(by, 344 - hyp(far, 10 * S.curve) - (Math.abs(far) > 112 ? 17 : 0) - (dir < 0 && far < -205 ? 8 : 0) - (dir > 0 && far > 118 && S.effects.some(e => e[1] <= 10) ? 12 : 0) - (S.server ? 17 : 0)); else if (S.hud === 'knot') by -= hyp(Math.min(92, Math.abs(far)), 10 * S.curve); const y = by - h; const ww = w * (.35 + .65 * o);
        veil(x, y, ww, h, dir, o);
        c.globalAlpha = o; const tip = S.hud === 'thread' && !S.server ? slotY(sx) - 15 : by; c.lineWidth = 1.5; c.lineCap = 'butt'; c.strokeStyle = 'rgba(8,4,15,.5)'; c.beginPath(); c.moveTo(x, tip); c.lineTo(x, y); c.lineWidth = 3; c.stroke(); c.strokeStyle = nameC; c.lineWidth = 1.4; c.stroke();
        c.save(); c.beginPath(); c.rect(Math.min(x, x + dir * (ww + 4)), y - 4, ww + 4, h + 8); c.clip(); const tx = dir > 0 ? x + 8 : x - w + 21, al = 'left'; font(F.name, S.combat ? 13 : 15, 600); text(it.name, tx, y + (S.combat ? 12 : 13.6), nameC, al, .5); if (bodyH) drawLines(tx, y + 25.5, al); if (C.diff) { rhomb(tx - 4.2, y + 22.8, 2, .2); c.fillStyle = T.p; c.fill(); } c.restore(); c.globalAlpha = 1; return;
      }
      if (S.lore === 'facet') {
        const R = S.combat ? 19 : 27, k = S.combat ? 1 : 2, yb = anchorY - 3, fy = yb - R; const lines = bodyH; const rw = lines ? Math.max(wOf(C.l), kv.length ? 104 : 0, 30) + R + 30 : 0; font(F.name, S.combat ? 13 : 16, 600); const nw = c.measureText(it.name).width; const nl = nw > 128 ? wrap(it.name) : [it.name]; font(F.name, S.combat ? 13 : 16, 600); const lw = Math.max(...nl.map(a => c.measureText(a).width)) + R + 30; const hh = Math.max(24, Math.min(lines + 8, 999)); const top = lines > 2 * R - 12 ? yb - lines - 8 : fy - hh / 2; const lh = nl.length * 15 + 14;
        veil(cx, fy - lh / 2, lw * o, lh, -1, o, 'point'); if (lines) veil(cx + (lines > 2 * R - 12 ? 20 : 0), top, (rw - (lines > 2 * R - 12 ? 20 : 0)) * o, hh + (lines > 2 * R - 12 ? 6 : 0), 1, o * la, 'point');
        c.globalAlpha = o; rhomb(cx, fy, R * (.86 + .14 * o), 2.4); c.save(); c.shadowColor = 'rgba(8,4,15,.55)'; c.shadowBlur = 8 * u; c.fillStyle = A(T.d, .9); c.fill(); c.restore(); rhomb(cx, fy, R * (.86 + .14 * o), 2.4); glass(T.bg, .72);
        const q = R * (.86 + .14 * o) - .6; c.lineWidth = 1.3; c.strokeStyle = nameC; c.beginPath(); c.moveTo(cx - q, fy); c.lineTo(cx, fy - q); c.lineTo(cx + q, fy); c.stroke(); c.strokeStyle = A(it.c, .45); c.beginPath(); c.moveTo(cx - q, fy); c.lineTo(cx, fy + q); c.lineTo(cx + q, fy); c.stroke(); sprite(it.id, cx, fy, k, .5);
        c.globalAlpha = o; font(F.name, S.combat ? 13 : 16, 600); nl.forEach((a, i) => text(a, cx - R - 7, fy + 4.6 + (i - (nl.length - 1) / 2) * 15, nameC, 'right', .5)); if (lines) drawLines(cx + R + 7, top + 11.4, 'left'); c.globalAlpha = 1; return;
      }
    }
    function wrap(s) { const w = s.split(' '), h = Math.ceil(w.length / 2); return [w.slice(0, h).join(' '), w.slice(h).join(' ')]; }

    /* ----- top of screen ----- */
    if (S.hud === 'arc') { font(F.name, 11, 600); text(S.place || 'Birch Forest', 15, 22, '#fff', 'left', 0); font(F.data, 7, 600); text('412 / 71 / −1088', 15, 33, '#fff', 'left', 0); text('144 FPS · 23 ms', gw - 15, 21, '#fff', 'right', 0); text('NE', cx, 11, '#fff', 'center', 0); c.strokeStyle = 'rgba(255,255,255,.5)'; c.lineWidth = .5; c.beginPath(); c.moveTo(cx - 45, 15.5); c.lineTo(cx + 45, 15.5); c.stroke(); rhomb(cx, 15.5, 2.4, .2); c.fillStyle = T.p; c.fill(); }
    else {
      if (S.nav && !S.combat) { // compass that actually turns; coordinates belong to it
        const span = 62; c.lineCap = 'butt'; for (let d = -span; d <= span; d++) { const b = ((S.facing + d) % 360 + 360) % 360, r = Math.round(b); if (Math.abs(b - r) > .01 && false) continue; if (r % 15) continue; const X0 = cx + d * 1.35, a = 1 - Math.abs(d) / span; const lab = { 0: 'N', 45: 'NE', 90: 'E', 135: 'SE', 180: 'S', 225: 'SW', 270: 'W', 315: 'NW' }[r]; c.globalAlpha = Math.min(1, a * 1.8); if (lab) { font(F.data, lab.length > 1 ? 7 : 9, 700); text(lab, X0, 17, lab === 'N' ? T.hi : '#fff', 'center', 1); } else { c.fillStyle = A('#08040f', .6); c.fillRect(X0 - .9, 11, 1.8, 5); c.fillStyle = '#fff'; c.fillRect(X0 - .4, 11.4, .8, 4.2); } } c.globalAlpha = 1; c.beginPath(); c.moveTo(cx - 2.6, 4); c.lineTo(cx + 2.6, 4); c.lineTo(cx, 7.4); c.closePath(); c.fillStyle = A('#08040f', .6); c.lineWidth = 1.6; c.strokeStyle = A('#08040f', .6); c.stroke(); c.fillStyle = T.hi; c.fill(); font(F.data, 8, 600); text('412   71   −1088', cx, 28, '#fff', 'center', 1);
      }
      if (S.biome && S.biomeA > .01 && !S.combat) { c.globalAlpha = S.biomeA; font(F.name, 24, 600); text(S.biome, cx, 58, '#fff', 'center', .5); c.globalAlpha = 1; }
      S.effects.filter(e => e[1] > 10).forEach((e, i) => { const y = 14 + i * 13; sprite('e_' + e[0], gw - 14, y); font(F.data, 8, 600); text(fmt(e[1]), gw - 22, y + 3, '#fff', 'right', 1); });
      if (S.perf) { font(F.data, 8, 600); text('144 fps   23 ms', 12, 17, '#fff', 'left', 1); }
    }
  }
  const fmt = s => (s / 60 | 0) + ':' + String(Math.floor(s % 60)).padStart(2, '0');

  /* held item, extruded from the same sprite so the bottom-right corner is occupied as in a real frame */
  const heldCache = {};
  function heldItem(c, sf, id) {
    const lum = sf.lum(.6, .5, .9, .9), key = id; let big = heldCache[key];
    if (!big) { const s = 14; big = heldCache[key] = [mk(16 * s, 16 * s), mk(16 * s, 16 * s), mk(16 * s, 16 * s)]; [spr[id], dark[id], dark[id]].forEach((im, i) => { const x = big[i].getContext('2d'); x.imageSmoothingEnabled = false; x.drawImage(im, 0, 0, 16 * s, 16 * s); if (i === 1) { x.globalCompositeOperation = 'source-atop'; x.globalAlpha = .62; x.drawImage(spr[id], 0, 0, 16 * s, 16 * s); } }); }
    c.save(); const gw = sf.gw; c.translate(gw / 2 + Math.min(238, gw * .372), 322); const tool = ['sword', 'axe', 'bow'].includes(id), k = tool ? 150 : 84; if (tool) c.transform(-.66, .10, -.16, .98, 14, 2); else c.transform(.8, -.12, .16, .92, 0, 8);
    for (let i = 9; i > 0; i--) c.drawImage(big[1], -k / 2 + i * k / 150, -k / 2 + i * .35, k, k); c.drawImage(big[0], -k / 2, -k / 2, k, k); const dim = Math.max(0, .5 - lum * 2.2); if (dim) { c.globalAlpha = dim; for (let i = 9; i >= 0; i--) if (i === 0 || i === 9) c.drawImage(big[2], -k / 2 + i * k / 150, -k / 2 + i * .35, k, k); }
    c.restore();
  }

  return { THEMES, ITEMS, MC, loadSprites, loadScene, surface, fresh, draw, X, PITCH, F, bgs };
})();
if (typeof window !== 'undefined') window.HUD = HUD;
