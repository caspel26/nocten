package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.EffectPills;
import dev.caspel.nocten.core.HitFeedback;
import dev.caspel.nocten.core.LabelLayout;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.HotbarLayout.Gear;
import dev.caspel.nocten.core.HotbarLayout.EquipmentLayout;
import dev.caspel.nocten.core.MapMath;
import dev.caspel.nocten.core.MapOptions;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.Waypoint;
import dev.caspel.nocten.core.WorldMarker;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Side modules of the HUD: offhand, equipment, effect pills, compass (with the death marker), biome title, the
 * low-health vignette, the damage direction arc and the death marker in the world.
 */
final class HudExtras {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final Identifier ARMOUR_ICON = Identifier.withDefaultNamespace("hud/armor_full");
	private static final int HAND = Gear.HAND;
	private static final Crest[] crests = {new Crest(), new Crest(), new Crest(), new Crest(), new Crest()};

	// Keep the socket in the layout until the frame has faded away.
	private static final class Crest {
		Object item;
		boolean visible;
		long changedAt;

		boolean update(ItemStack stack, boolean show, long now) {
			Object next = stack.isEmpty() ? null : stack.getItem();
			if (visible != show || (show && next != item)) changedAt = now;
			item = next;
			visible = show;
			return show || (changedAt != 0 && Fx.travel() && now - changedAt < 160);
		}

		float amount(long now) {
			if (!Fx.travel()) return visible ? 1 : 0;
			float t = Ui.ease(Math.clamp((now - changedAt) / 160f, 0f, 1f));
			return visible ? t : 1 - t;
		}
	}
	private static long equipUntil;
	private static final WorldEntryTitle entry = new WorldEntryTitle();
	private static Ui.Rect biomeBounds;

	private HudExtras() {}

	/** Draws one widget shifted by its Studio offset. */
	static void at(GuiGraphicsExtractor g, String id, double u, Runnable draw) {
		at(g, id, u);
		draw.run();
		g.pose().popMatrix();
	}

	/** Pushes the pose shifted by a widget's Studio offset (pair with popMatrix); no lambda per frame. */
	private static void at(GuiGraphicsExtractor g, String id, double u) {
		var o = NoctenState.offsets().get(id);
		g.pose().pushMatrix();
		g.pose().translate((float) (o.dx() * u), (float) (o.dy() * u));
	}

	static boolean critical(Player p) { return p.getHealth() + p.getAbsorptionAmount() <= 6; }

	/** {@code dy} shifts the bottom-anchored parts (see NoctenHud.bottomShift); top-anchored parts stay put. */
	static void draw(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Profile prof, HotbarLayout lay, Themes.Colors c,
			int cx, double u, float dy, boolean combat, long now) {
		Settings.Features f = prof.features();
		var screen = mc.gui.screen();
		// a vanilla or other mod's screen with its own background (Advancements, Options...) hides the top widgets and
		// fades the gear: they sat blurred right under its title. Chat, death, containers and Nocten's own menus decide
		// for themselves.
		boolean foreign = screen != null && !(screen instanceof Canvas) && !(screen instanceof net.minecraft.client.gui.screens.ChatScreen)
				&& !(screen instanceof net.minecraft.client.gui.screens.DeathScreen)
				&& !(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>);
		boolean chrome = !foreign && (!(screen instanceof Canvas cv) || cv.hudChrome());
		// Spectators get the game's spectator menu and no Nocten navigation chrome under it (no gear, no vitals).
		boolean spectator = p.isSpectator();
		g.pose().pushMatrix();
		g.pose().translate(0, dy);
		handBounds = armorBounds = rightBounds = null;
		// The armour and offhand never show through a Nocten menu (Settings, Prism, Theme, onboarding, the pause rail)
		// or a foreign screen: they fade out while one is open. HUD Studio, where they are moved, keeps them.
		boolean menu = foreign || screen instanceof Canvas && !(screen instanceof StudioScreen);
		gearVeil = Ui.approach(gearVeil, menu ? 0 : 1, NoctenHud.frameDt, 160, false);
		float veil = Fx.fade(gearVeil);
		if (Guard.on(Guard.GEAR) && mark(g)) try {
			Guard.probe(Guard.GEAR);
			if (f.equipmentLayout() == EquipmentLayout.WARD) {
				Ward.update(p, f, combat, now);
				if (gearVeil > 0.001f) ward(g, mc, p, lay, c, cx, u, dy, prof.reducedMotion(), now);
				else lastWard = null;
			} else if (gearVeil > 0.001f && !spectator) {
				int mask = f.equipment() ? equipment(p, f, now) : 0;
				var gear = lay.gear(g.guiWidth() / u, f.equipmentLayout(), mask);
				if (f.offhand() && crests[HAND].update(p.getOffhandItem(), !p.getOffhandItem().isEmpty(), now))
					gearRow(g, mc, p, gear, c, cx, u, 0, now);
				if (mask != 0) gearRow(g, mc, p, gear, c, cx, u, mask, now);
			}
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.GEAR, e); lastWard = null; handBounds = armorBounds = null; }
		Fx.restore(veil);
		if (Guard.on(Guard.STATUS) && mark(g)) try {
			Guard.probe(Guard.STATUS);
			if (mc.gameMode != null && mc.gameMode.canHurtPlayer()) StatusRows.readout(g, p, lay, cx, u);
			if (critical(p) && !spectator) criticalNumber(g, p, lay, c, cx, u);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.STATUS, e); }
		g.pose().popMatrix();
		Minimap.topPills = 0;
		effectRows = 0;
		boolean effects = f.effects() && Guard.on(Guard.EFFECTS);
		if (effects) trackLongest(p.getActiveEffects()); // even while a screen hides the stack, so the rings stay true
		MapOptions map = f.map();
		// a fight hides the navigation, except a boss fight (dragon, Wither, raid): there the player needs it most, so
		// the minimap stays and the compass moves below the boss bars
		int boss = HudSignals.bossBottom(g.guiHeight());
		boolean calm = !combat || boss > 0;
		boolean mapShown = map.shown() && calm && chrome && Guard.on(Guard.MINIMAP);
		if (effects && chrome && mark(g)) try {
			Guard.probe(Guard.EFFECTS);
			effects(g, mc, p, c, u, mapShown);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.EFFECTS, e); }
		if (mc.level != null) Waypoints.gather(p, mc.level, NoctenHud.frame);
		if (mapShown && mark(g)) try {
			Guard.probe(Guard.MINIMAP);
			MapTerrain.scan(mc, p, now, map.caves());
			at(g, "minimap", u);
			Minimap.draw(g, mc, p, map, c, u, now, NoctenHud.frameDt);
			g.pose().popMatrix();
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.MINIMAP, e); }
		WorldEntryTitle.compassFloor = Float.NEGATIVE_INFINITY;
		// a skinned container's card and title sit where the compass is (854x480): the compass fades out under it
		compassVeil = Ui.approach(compassVeil, ContainerSkin.owning() ? 0 : 1, NoctenHud.frameDt, 160, false);
		if (f.compass() && calm && chrome && compassVeil > 0.001f && Guard.on(Guard.COMPASS) && mark(g)) try {
			Guard.probe(Guard.COMPASS);
			float cprev = Fx.fade(compassVeil);
			at(g, "compass", u);
			if (boss > 0) g.pose().translate(0, boss);
			compass(g, mc, p, c, cx, u);
			if (boss > 0) WorldEntryTitle.compassFloor += (float) (boss / u);
			g.pose().popMatrix();
			Fx.restore(cprev);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.COMPASS, e); }
		// the clock, left of the compass: it shares the compass's veil and moves below boss bars with it
		if (f.clock() != Settings.Clock.OFF && calm && chrome && compassVeil > 0.001f && Guard.on(Guard.CLOCK) && mark(g)) try {
			Guard.probe(Guard.CLOCK);
			float cprev = Fx.fade(compassVeil);
			at(g, "clock", u);
			if (boss > 0) g.pose().translate(0, boss);
			clock(g, mc, c, cx, u, f);
			g.pose().popMatrix();
			Fx.restore(cprev);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.CLOCK, e); }
		biomeBounds = null;
		if (f.biomeTitle() && f.worldEntry() != Settings.WorldEntry.OFF && Guard.on(Guard.BIOME) && mark(g)) try {
			Guard.probe(Guard.BIOME);
			at(g, "biome", u); biomeBounds = entry.draw(g, mc, p, c, cx, u, now, f.worldEntry()); g.pose().popMatrix();
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.BIOME, e); biomeBounds = null; }
		// Performance stays out of the way of the game's own F3 screen, which already shows the frame rate there.
		if (f.performance() && chrome && !mc.debugEntries.isOverlayVisible() && Guard.on(Guard.PERFORMANCE) && mark(g)) try {
			Guard.probe(Guard.PERFORMANCE);
			performance(g, mc, p, u);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.PERFORMANCE, e); }
		if (Guard.on(Guard.MARKERS) && mark(g)) try {
			Guard.probe(Guard.MARKERS);
			if (chrome && map.worldMarkers()) waypointMarkers(g, mc, p, c, u, now);
			if (chrome && !Waypoints.deathHere) deathMarker(g, mc, p, prof, c, u, now);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.MARKERS, e); }
		if (Guard.on(Guard.BORDERS) && !spectator && mark(g)) try {
			Guard.probe(Guard.BORDERS);
			if (critical(p)) criticalBorders(g, f, prof, c, u, now);
			if (f.damageDirection()) damageArc(g, p, prof, c, u, now);
		} catch (RuntimeException | LinkageError e) { failed(g, Guard.BORDERS, e); }
	}

	/** The pose depth and opacity at the start of a guarded widget (no allocation): {@link #failed} returns to them. */
	private static int markDepth;
	private static float markOpacity;

	private static boolean mark(GuiGraphicsExtractor g) { markDepth = Guard.depth(g); markOpacity = Fx.opacity; return true; }

	private static void failed(GuiGraphicsExtractor g, int part, Throwable e) {
		Guard.unwind(g, markDepth);
		Fx.restore(markOpacity);
		Guard.fail(part, e);
	}

	private static float gearVeil = 1, compassVeil = 1;

	/** The game's Main Hand option: Left mirrors the Ward and the medallion. */
	static boolean leftHanded(Minecraft mc) {
		return mc.options != null && mc.options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.LEFT;
	}

	/** The Ward's bounds at the last frame (gu), for the pointer test; null when it was not drawn. */
	private static Ui.Rect lastWard;

	/**
	 * The Ward and the offhand medallion, each at its own Studio offset; they rest on the thread while in place. The
	 * Ward's detail card opens while an inventory or HUD Studio is open, or while the pointer of any open screen is on
	 * the Ward (last frame's bounds; {@code dy} is the bottom shift the pose already carries).
	 */
	private static void ward(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u,
			float dy, boolean reduced, long now) {
		if (p.isSpectator()) { lastWard = null; return; }
		double width = g.guiWidth() / u, height = g.guiHeight() / u;
		Ward.lastWidth = width;
		Ward.lastLay = lay;
		var row = lay.gear(width, EquipmentLayout.WARD, 15, leftHanded(mc));
		boolean thread = lay.wardOnThread(row);
		float cxg = (float) (cx / u);
		var screen = mc.gui.screen();
		boolean inspect = screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> || screen instanceof StudioScreen;
		boolean hover = false;
		if (screen != null && lastWard != null) {
			var w = mc.getWindow();
			double mx = mc.mouseHandler.getScaledXPos(w) / u, my = (mc.mouseHandler.getScaledYPos(w) - dy) / u;
			hover = mx >= lastWard.x() && mx <= lastWard.x() + lastWard.w() && my >= lastWard.y() && my <= lastWard.y() + lastWard.h();
		}
		Ward.reveal(inspect, hover, now);
		lastWard = null;
		if (Ward.armourShown(now)) {
			Ward.fit(lay, row, width);
			var box = Ward.box(lay, row, false, true, width);
			var off = gearShift(box, "equipment", width, height);
			armorBounds = lastWard = box.moved(cx / u, off.dx(), off.dy());
			g.pose().pushMatrix();
			g.pose().translate((float) (off.dx() * u), (float) (off.dy() * u));
			g.pose().scale((float) u, (float) u);
			Ward.drawWard(g, mc, lay, row, c, cxg, thread && off.dx() == 0 && off.dy() == 0, width, reduced, now);
			g.pose().popMatrix();
		}
		if (Ward.handShown(now)) {
			var box = Ward.box(lay, row, true, false, width);
			var off = gearShift(box, "offhand", width, height);
			handBounds = box.moved(cx / u, off.dx(), off.dy());
			g.pose().pushMatrix();
			g.pose().translate((float) (off.dx() * u), (float) (off.dy() * u));
			g.pose().scale((float) u, (float) u);
			Ward.drawMedallion(g, mc, p, lay, row, c, cxg, thread && off.dx() == 0 && off.dy() == 0, width, reduced, now);
			g.pose().popMatrix();
		}
	}

	/** FPS and ping, top left, off by default (DESIGN_SPEC "Laterali"). Ping only on a server. */
	private static void performance(GuiGraphicsExtractor g, Minecraft mc, Player p, double u) {
		int fps = mc.getFps(), ping = -1;
		var conn = mc.getConnection();
		if (conn != null && !mc.isLocalServer()) {
			var info = conn.getPlayerInfo(p.getUUID());
			if (info != null) ping = info.getLatency();
		}
		if (fps != perfFps || ping != perfPing) { // the numbers change about once a second: the text is built then, not every frame
			perfFps = fps;
			perfPing = ping;
			perfText = fps + " fps" + (ping >= 0 ? "   " + ping + " ms" : "");
		}
		NoctenHud.text(g, perfText, 12, 10.6, 0.86f, Ui.WHITE, u);
	}

	private static int perfFps = -1, perfPing = -2;
	private static String perfText = "";

	static int equipment(Player p, Settings.Features f, long now) {
		if (f.equipmentLayout() == EquipmentLayout.WARD) { // the Ward shows every piece worn
			int worn = 0;
			for (int i = 0; i < ARMOR.length; i++) if (!p.getItemBySlot(ARMOR[i]).isEmpty()) worn |= 1 << i;
			return worn;
		}
		for (int i = 0; i < ARMOR.length; i++) {
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			if (crests[i].item != (st.isEmpty() ? null : st.getItem())) equipUntil = now + 4000;
		}
		int mask = 0;
		for (int i = 0; i < ARMOR.length; i++) {
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			boolean show = !st.isEmpty() && (now < equipUntil || f.fullEquipmentSet() || warning(st));
			if (crests[i].update(st, show, now)) mask |= 1 << i;
		}
		return mask;
	}

	static double remaining(ItemStack st) {
		return st.isDamageableItem() ? Durability.left(st.getDamageValue(), st.getMaxDamage()) : 1;
	}

	private static boolean warning(ItemStack st) {
		return Durability.level(remaining(st)) != Durability.OK;
	}

	private static int wearColor(Themes.Colors c, int level) {
		return level == Durability.CRIT ? c.dangerText() : level == Durability.LOW ? c.durabilityLow()
				: Ui.highContrast() ? Ui.WHITE : c.selection();
	}

	// Bounds in bottom-anchored gu. Split has two independent hit areas but one Studio offset.
	record GearBox(double x, double y, double width, double height) {
		Ui.Rect moved(double centre, double dx, double dy) {
			return new Ui.Rect((float) (centre + x + dx), (float) (y + dy), (float) width, (float) height);
		}
	}

	static int sockets(Gear row, int mask) {
		if (mask == 0) return 1 << HAND;
		if (row.layout() == EquipmentLayout.WARD) return 15 | (1 << Gear.SCORE);
		return (row.layout() == EquipmentLayout.THREAD ? mask : 15) | (1 << Gear.SCORE);
	}

	private static boolean showTab(Gear row, ItemStack stack) {
		return warning(stack);
	}

	static GearBox gearBox(Gear row, Player p, int bits) {
		boolean hand = bits == (1 << HAND);
		if (row.layout() == EquipmentLayout.WARD) return Ward.box(Ward.lastLay, row, hand, p != null, Ward.lastWidth);
		double l = Double.POSITIVE_INFINITY, t = l, r = -l, b = -l;
		for (; bits != 0; bits &= bits - 1) {
			int i = Integer.numberOfTrailingZeros(bits);
			var point = row.at(i);
			boolean tab = p != null && i != Gear.SCORE && showTab(row, i == HAND ? p.getOffhandItem() : p.getItemBySlot(ARMOR[i]));
			l = Math.min(l, point.x() - (tab ? 13 : Gear.RADIUS) * row.scale());
			r = Math.max(r, point.x() + (tab ? 13 : Gear.RADIUS) * row.scale());
			t = Math.min(t, point.y() - (tab ? 23 : 11) * row.scale());
			b = Math.max(b, point.y() + 17 * row.scale());
		}
		if (row.layout() == EquipmentLayout.RAIL || row.layout() == EquipmentLayout.SQUARE)
			l -= 3 * row.scale(); // include the spine beside the leftmost crest
		return new GearBox(l, t, r - l, b - t);
	}

	record Shift(double dx, double dy) {}

	static Shift gearShift(GearBox box, String id, double width, double height) {
		var o = NoctenState.offsets().get(id);
		return clampShift(box, o.dx(), o.dy(), width, height);
	}

	static Shift clampShift(GearBox box, double dx, double dy, double width, double height) {
		return new Shift(Math.clamp(dx, -width / 2 - box.x(), width / 2 - box.x() - box.width()),
				Math.clamp(dy, 360 - height - box.y(), 360 - box.y() - box.height()));
	}

	private static Ui.Rect handBounds, armorBounds, rightBounds;

	static float clearGear(float x, float width, float bottom, float height) {
		bottom = above(handBounds, x, width, bottom, height);
		bottom = above(armorBounds, x, width, bottom, height);
		bottom = above(rightBounds, x, width, bottom, height);
		return above(handBounds, x, width, bottom, height);
	}

	private static float above(Ui.Rect box, float x, float width, float bottom, float height) {
		if (box == null || x + width + 4 <= box.x() || x >= box.x() + box.w() + 4
				|| bottom - height >= box.y() + box.h() + 4) return bottom;
		return Math.min(bottom, box.y() - 6);
	}

	private static void gearRow(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout.Gear row, Themes.Colors c,
			int cx, double u, int mask, long now) {
		int slots = sockets(row, mask);
		var box = gearBox(row, p, slots);
		var offset = gearShift(box, mask == 0 ? "offhand" : "equipment", g.guiWidth() / u, g.guiHeight() / u);
		var bounds = box.moved(cx / u, offset.dx(), offset.dy());
		if (mask == 0) handBounds = bounds;
		else if (row.layout() == EquipmentLayout.SPLIT) {
			armorBounds = gearBox(row, p, slots & 3).moved(cx / u, offset.dx(), offset.dy());
			rightBounds = gearBox(row, p, slots & ~3).moved(cx / u, offset.dx(), offset.dy());
		} else armorBounds = bounds;
		g.pose().pushMatrix();
		g.pose().translate(cx + (float) (offset.dx() * u), (float) (offset.dy() * u));
		float scale = (float) (u * row.scale());
		g.pose().scale(scale, scale);
		int fill = Ui.alpha(Ui.highContrast() ? 255 : 218, Ui.mix(c.background(), c.deep(), 0.4f));
		int active = mask == 0 ? 1 << HAND : mask;
		int weakest = -1;
		double min = 1;
		float open = 0;
		for (int bits = active; bits != 0; bits &= bits - 1) {
			int i = Integer.numberOfTrailingZeros(bits);
			open = Math.max(open, crests[i].amount(now));
			if (i == HAND) continue;
			double left = remaining(p.getItemBySlot(ARMOR[i]));
			if (left < min) { min = left; weakest = i; }
		}
		if (mask != 0 && open > 0) {
			boolean attached = handBounds != null && offset.equals(gearShift(gearBox(row, p, 1 << HAND),
					"offhand", g.guiWidth() / u, g.guiHeight() / u));
			float prev = Fx.fade(open);
			connect(g, row, mask, attached);
			Fx.restore(prev);
			g.pose().pushMatrix();
			moveTo(g, row, Gear.SCORE);
			float opacity = Fx.fade(open);
			g.pose().translate(0, 14);
			crest(g, ItemStack.EMPTY, 0, -14, true, fill, Ui.link(), false, now);
			// the icon and the number keep 2 gu between them (they touched)
			g.pose().pushMatrix();
			g.pose().translate(-3.5f, -23.5f);
			g.pose().scale(7 / 8f, 7 / 8f);
			HudBridge.blit(g, ARMOUR_ICON, 0, 0, 8, 8, Ui.WHITE);
			g.pose().popMatrix();
			String value = Ui.num(p.getArmorValue());
			Ui.textCenter(g, value, 0, -14.5f, Math.min(0.8f, 13 / Ui.width(value, Ui.STRONG)), Ui.WHITE, Ui.STRONG);
			Fx.restore(opacity);
			g.pose().popMatrix();
		}
		slots &= ~(1 << Gear.SCORE);
		for (int bits = slots; bits != 0; bits &= bits - 1) {
			int i = Integer.numberOfTrailingZeros(bits);
			ItemStack st = i == HAND ? p.getOffhandItem() : p.getItemBySlot(ARMOR[i]);
			boolean ghost = (active & (1 << i)) == 0;
			float amount = ghost ? open * (Ui.highContrast() ? 0.65f : 0.32f) : crests[i].amount(now);
			if (ghost) st = ItemStack.EMPTY;
			if (amount > 0) {
				g.pose().pushMatrix();
				moveTo(g, row, i);
				float opacity = Fx.fade(amount);
				crest(g, st, 0, 0, true, fill, Ui.link(), i == weakest, now);
				if (!st.isEmpty()) NoctenHud.item(g, mc, st, -8, -9, 1, ItemOverlay.Shape.CREST);
				if (showTab(row, st)) {
					// never squeezed: at 854x480 a 16-gu "100%" read as "1C0%". The tab grows to its text instead.
					String label = Ui.percent((int) Math.max(1, Math.round(remaining(st) * 100)));
					float k = 0.8f, lw = Ui.width(label, Ui.STRONG, k), tw = Math.max(20, lw + 6);
					int level = Durability.level(remaining(st));
					int ink = Ui.alpha(Ui.highContrast() || level == Durability.CRIT ? 255 : 217, wearColor(c, level));
					Ui.glassShape(g, -tw / 2, -23.5f, tw, 10.5f, fill, threadInk(Ui.link())); // 2 gu clear of the crest rim
					Ui.text(g, label, -lw / 2, -22.4f, k, ink, Ui.STRONG);
				}
				Fx.restore(opacity);
				g.pose().popMatrix();
			}
		}
		g.pose().popMatrix();
	}

	private static void moveTo(GuiGraphicsExtractor g, Gear row, int id) {
		var point = row.at(id);
		g.pose().translate((float) (point.x() / row.scale()), (float) (point.y() / row.scale()));
	}

	private static void link(GuiGraphicsExtractor g, Gear row, int a, int b) {
		var from = row.at(a);
		var to = row.at(b);
		float x = (float) (from.x() / row.scale()), y = (float) (from.y() / row.scale()) + 14;
		float tx = (float) (to.x() / row.scale()), ty = (float) (to.y() / row.scale()) + 14;
		int ink = threadInk(Ui.link());
		if (x == tx) {
			// Route vertical links around the gauge and the percentage tab.
			Ui.bar(g, x, y, x - 12, y, 0.5f, ink);
			Ui.bar(g, x - 12, y, x - 12, ty, 0.5f, ink);
			Ui.bar(g, x - 12, ty, x, ty, 0.5f, ink);
		} else Ui.bar(g, x, y, tx, ty, 0.5f, ink);
	}

	private static void connect(GuiGraphicsExtractor g, Gear row, int mask, boolean attached) {
		switch (row.layout()) {
			case THREAD -> {
				int last = Gear.SCORE;
				for (int i = 0; i < HAND; i++) if ((mask & (1 << i)) != 0) {
					link(g, row, last, i);
					last = i;
				}
				if (attached) link(g, row, last, HAND);
			}
			case SPLIT -> {
				link(g, row, 0, 1);
				link(g, row, 2, 3);
				link(g, row, 3, Gear.SCORE);
				if (attached) link(g, row, HAND, 0);
			}
			case SQUARE -> {
				link(g, row, 0, 1);
				link(g, row, 1, Gear.SCORE);
				link(g, row, 0, 2);
				link(g, row, 2, 3);
				if (attached) link(g, row, 3, HAND);
			}
			case RAIL -> {
				for (int i = 0; i < 3; i++) link(g, row, i, i + 1);
				link(g, row, 3, Gear.SCORE);
				if (attached) link(g, row, Gear.SCORE, HAND);
			}
			case HALO -> {
				for (int i = 0; i < HAND; i++) link(g, row, Gear.SCORE, i);
				if (attached) link(g, row, 3, HAND);
			}
		}
	}

	static int threadInk(int edge) { return Ui.highContrast() ? Ui.solid(edge) : Ui.alpha(150, edge); }

	// Shared shield silhouette. The two sloping edges form a single gauge, drained from the right.
	static void crest(GuiGraphicsExtractor g, ItemStack st, float x, float y, boolean hud, int fill, int edge,
			boolean marked, long now) {
		int r = Gear.RADIUS - 1;
		float node = y + (hud ? 14 : 9);
		Ui.rect(g, x - r + 2, y - 10, 2 * r - 4, 1, edge);
		Ui.rect(g, x - r + 1, y - 9, 2 * r - 2, 1, fill);
		Ui.rect(g, x - r, y - 8, 2 * r, 13, fill);
		for (int j = 0; j < 4; j++) {
			int w = Math.round(r * (3.5f - j) / 4);
			Ui.rect(g, x - w, y + 5 + j, 2 * w, 1, fill);
		}
		double left = remaining(st);
		int level = Durability.level(left);
		int ink = Ui.solid(wearColor(Ui.colors(), level));
		boolean gauge = !st.isEmpty() && st.isDamageableItem();
		// the same rule as the Ward's card: what is left solid and clearly lit, a warning in its colour and thicker
		int gaugeInk = level == Durability.OK && !Ui.highContrast() ? Ui.solid(Ui.mix(ink, Ui.WHITE, 0.25f)) : ink;
		float gw = level == Durability.OK ? 1 : 1.6f;
		int track = !gauge ? edge : Ui.solid(Ui.mix(fill, edge, Ui.highContrast() ? 0.44f : 0.32f));
		for (int side = -1; side <= 1; side += 2) {
			float end = x + side * r;
			Ui.bar(g, end - side * 2, y - 9.5f, end, y - 7.5f, 1, edge);
			Ui.rect(g, end - 0.5f, y - 8, 1, 13, edge);
			Ui.bar(g, end, y + 5, x, y + 9, 1, track);
			if (!gauge) continue;
			float t = (float) Math.clamp(2 * left - (side > 0 ? 1 : 0), 0, 1);
			if (t * r < 1) continue;
			if (side < 0) Ui.bar(g, end, y + 5, end + r * t, y + 5 + 4 * t, gw, gaugeInk);
			else Ui.bar(g, x, y + 9, x + r * t, y + 9 - 4 * t, gw, gaugeInk);
		}
		if (!st.isEmpty() && st.getRarity() != net.minecraft.world.item.Rarity.COMMON) {
			var color = net.minecraft.network.chat.Style.EMPTY.withColor(st.getRarity().color()).getColor();
			if (color != null) Ui.diamond(g, x, y - 9, 4, Ui.solid(color.getValue()));
		}
		if (hud) Ui.rect(g, x - Ui.hair(g, 0.5f) / 2, y + 9, Ui.hair(g, 0.5f), 5, threadInk(edge));
		Ui.diamond(g, x, node, 4, marked || level != Durability.OK ? ink : Ui.solid(edge));
	}

	/** The longest duration seen for each active effect, so a pill's ring can show how much is left. */
	private static final java.util.Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Integer> longest = new java.util.HashMap<>();
	/** The stack of this frame: the effects with an icon, their time left, endless or not, a stable id, and their order. */
	private static final int MAX_EFFECTS = 48;
	private static final MobEffectInstance[] stack = new MobEffectInstance[MAX_EFFECTS];
	private static final int[] stackLeft = new int[MAX_EFFECTS], stackId = new int[MAX_EFFECTS], stackOrder = new int[MAX_EFFECTS];
	private static final boolean[] stackEndless = new boolean[MAX_EFFECTS];

	/**
	 * Status effects as one tidy stack of glass pills in the top right, 4 gu apart, all one width: icon with a ring that
	 * empties, the effect's name and level (a small Roman numeral), the time left on the right (m:ss, hours and minutes
	 * when long, infinity for an endless effect). The effect ending first is on top, endless ones last; past
	 * {@link EffectPills#MAX_ROWS} the last row says "+N". A harmful effect carries a small diamond on its ring and runs
	 * out in the alarm colour; under 10 s a pill breathes where it is (steady with Reduced motion), so nothing jumps.
	 */
	private static void effects(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, double u, boolean map) {
		Collection<MobEffectInstance> list = p.getActiveEffects();
		int n = 0;
		for (MobEffectInstance e : list) {
			if (!e.showIcon() || n >= MAX_EFFECTS) continue;
			stack[n] = e;
			stackLeft[n] = e.getDuration();
			stackEndless[n] = e.isInfiniteDuration();
			stackId[n] = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getId(e.getEffect().value());
			n++;
		}
		if (n == 0) { Minimap.topPills = 0; return; }
		EffectPills.order(stackLeft, stackEndless, stackId, n, stackOrder);
		int rows = EffectPills.shown(n);
		syncNames(mc);
		// one width for the whole column: the widest pill (names are capped, so it never runs across the screen)
		float pw = 0, ph = (float) EffectPills.HEIGHT;
		for (int r = 0; r < rows; r++) {
			MobEffectInstance e = stack[stackOrder[r]];
			String num = EffectPills.roman(e.getAmplifier());
			float nw = Ui.width(name(e), Ui.STRONG, NAME_K), mw = num.isEmpty() ? 0 : Ui.width(num, Ui.STRONG, NUMERAL_K);
			float tw = Ui.width(EffectPills.time(e.getDuration(), e.isInfiniteDuration()), Ui.STRONG, TIME_K);
			pw = Math.max(pw, (float) EffectPills.width(nw, mw, Math.max(tw, Ui.width("0:00", Ui.STRONG, TIME_K))));
		}
		double W = g.guiWidth() / u, H = g.guiHeight() / u;
		// The stack follows its Studio offset, kept on the screen. In its place the minimap moves down under it; moved,
		// it steps below the minimap instead of sliding under it.
		var off = NoctenState.offsets().get("effects");
		double odx = off.dx(), ody = off.dy(), push = 0;
		boolean moved = odx != 0 || ody != 0;
		var mo = NoctenState.offsets().get("minimap");
		double mapX = Minimap.lastX + mo.dx(), mapY = Minimap.lastY + mo.dy(), mapD = Minimap.D;
		long now = Fx.millis();
		boolean reduced = NoctenState.settings().active().reducedMotion();
		double breath = EffectPills.breath(now / 1000.0, reduced);
		int total = rows + (rows < n ? 1 : 0);
		Minimap.topPills = moved ? 0 : total;
		effectRows = total;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		for (int r = 0; r < total; r++) {
			boolean more = r == rows;
			String moreText = more ? EffectPills.more(n - rows) : null;
			float w = more ? Ui.width(moreText, Ui.STRONG, TIME_K) + 14 : pw;
			float x = (float) (W - 8 - w), y = (float) EffectPills.stackY(r, 8);
			if (moved) {
				x = (float) Math.clamp(x + odx, 4, Math.max(4, W - 4 - w));
				y = (float) Math.clamp(y + ody + push, 4, Math.max(4, H - 4 - ph));
				if (map && Minimap.lastX >= 0 && x < mapX + mapD + 3 && x + w > mapX - 3 && y < mapY + mapD + 3 && y + ph > mapY - 3) {
					double below = mapY + mapD + 4 - y;
					push += below;
					y += (float) below;
				}
			}
			if (more) { morePill(g, x, y, w, ph, moreText, c); continue; }
			MobEffectInstance e = stack[stackOrder[r]];
			boolean endless = e.isInfiniteDuration(), ending = EffectPills.runningOut(e.getDuration(), endless);
			Integer max = longest.get(e.getEffect());
			pill(g, e, x, y, w, ph, EffectPills.time(e.getDuration(), endless), EffectPills.roman(e.getAmplifier()),
				EffectPills.ring(e.getDuration(), max == null ? 0 : max, endless), ending, harmful(e), c, ending ? breath : 0);
		}
		g.pose().popMatrix();
	}

	/** Rows of the stack drawn this frame, for the game test. */
	static int effectRows;
	private static final float NAME_K = 0.74f, NUMERAL_K = 0.62f, TIME_K = 0.86f;

	private static void trackLongest(Collection<MobEffectInstance> list) {
		int seen = 0;
		for (MobEffectInstance e : list) {
			seen++;
			Integer was = longest.get(e.getEffect());
			if (was == null || e.getDuration() > was) longest.put(e.getEffect(), e.getDuration());
		}
		if (longest.size() > seen) longest.keySet().removeIf(k -> list.stream().noneMatch(e -> e.getEffect().equals(k)));
	}

	private static final java.util.Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Identifier> sprites = new java.util.HashMap<>();
	/** Each effect's name in the game's language, already shortened to the pill's room (built once, not per frame). */
	private static final java.util.Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, String> names = new java.util.HashMap<>();
	private static String namesLang;
	private static float namesScale;

	/** Forgets the names when the language or the text size (window, HUD size) changed. */
	private static void syncNames(Minecraft mc) {
		String lang = mc.getLanguageManager().getSelected();
		float scale = Ui.width("Effect", Ui.STRONG, NAME_K);
		if (!java.util.Objects.equals(lang, namesLang) || scale != namesScale) { names.clear(); namesLang = lang; namesScale = scale; }
	}

	private static String name(MobEffectInstance e) {
		String s = names.get(e.getEffect());
		if (s == null) {
			String full = e.getEffect().value().getDisplayName().getString();
			s = dev.caspel.nocten.core.TextFit.clip(full, (float) EffectPills.NAME_MAX, t -> Ui.width(t, Ui.STRONG, NAME_K));
			names.put(e.getEffect(), s);
		}
		return s;
	}

	private static Identifier sprite(MobEffectInstance e) {
		Identifier s = sprites.get(e.getEffect());
		if (s == null) {
			Identifier id = Identifier.parse(e.getEffect().getRegisteredName());
			sprites.put(e.getEffect(), s = Identifier.fromNamespaceAndPath(id.getNamespace(), "mob_effect/" + id.getPath()));
		}
		return s;
	}

	/** A harmful effect (poison, wither, slowness...): only these carry the alarm colour. */
	private static boolean harmful(MobEffectInstance e) {
		return e.getEffect().value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL;
	}

	private static int pillFill(Themes.Colors c) {
		return Ui.alpha(Ui.highContrast() ? 255 : Math.max(184, Ui.tinted(0xC4)), Ui.mix(c.background(), c.deep(), 0.4f));
	}

	/** The last row when the stack is full: "+N" for the effects left out, quiet. */
	private static void morePill(GuiGraphicsExtractor g, float x, float y, float w, float h, String t, Themes.Colors c) {
		Ui.spriteN(g, "pill", x, y, w, h, pillFill(c));
		Ui.spriteN(g, "pill_ring", x, y, w, h, Ui.alpha(Ui.highContrast() ? 0x90 : Ui.edge(0x1C), 0xFFFFFF));
		Ui.text(g, t, x + 7, y + 4.1f, TIME_K, Ui.highContrast() ? Ui.WHITE : Ui.solid(Ui.mix(c.structure(), 0xFFFFFF, 0.55f)), Ui.STRONG, true);
	}

	/**
	 * One pill in gu: glass body, icon with its ring on the left cap, the name and numeral, the time on the right. A
	 * pill running out ({@code ending}) breathes: in the alarm colour for a harmful effect, in the theme's selection
	 * colour for a good one. A harmful effect's ring is in the alarm colour and carries a small diamond (its shape, not
	 * only its colour, says so).
	 */
	private static void pill(GuiGraphicsExtractor g, MobEffectInstance e, float x, float y, float w, float h, String t, String num,
			double ring, boolean ending, boolean harmful, Themes.Colors c, double breath) {
		boolean hc = Ui.highContrast(), alarm = ending && harmful;
		int fill = pillFill(c);
		int edge = Ui.alpha(hc ? 0x90 : Ui.edge(0x1C), 0xFFFFFF);
		int tone = harmful ? c.dangerText() : Ui.mix(c.selection(), 0xFFFFFF, 0.35f);
		if (ending && Fx.lights() && breath > 0)
			Fx.glow(g, x + w / 2, y + h / 2, w + 18, h + 14, Ui.alpha((float) ((harmful ? 0.28 : 0.2) * breath), harmful ? c.danger() : c.structure()));
		Ui.spriteN(g, "pill", x, y, w, h, fill);
		Ui.spriteN(g, "pill_ring", x, y, w, h, ending ? (hc ? Ui.solid(tone) : Ui.alpha(0.45f + 0.4f * (float) breath, tone)) : edge);
		float icx = x + 4 + 6.5f, icy = y + h / 2;
		g.pose().pushMatrix();
		g.pose().translate(icx - 4.5f, icy - 4.5f);
		g.pose().scale(9 / 18f, 9 / 18f);
		int tint = Fx.apply(0xFFFFFFFF); // fades with the HUD (recording mode)
		if ((tint >>> 24) != 0) HudBridge.blit(g, sprite(e), 0, 0, 18, 18, tint);
		g.pose().popMatrix();
		int ringRgb = harmful ? c.dangerText() : Ui.mix(c.selection(), 0xFFFFFF, 0.5f);
		circle(g, icx, icy, 6.2f, 1, 1f, Ui.alpha(hc ? 0.5f : 0.24f, 0xFFFFFF));
		circle(g, icx, icy, 6.2f, ring, 1.3f, Ui.alpha(0.95f, ringRgb));
		if (harmful) { // the harmful mark: a small diamond on the ring's lower right, with a dark rim so it reads on any icon
			Ui.diamond(g, icx + 4.6f, icy + 4.6f, 5.2f, Ui.solid(Ui.mix(c.background(), c.deep(), 0.4f)));
			Ui.diamond(g, icx + 4.6f, icy + 4.6f, 3.4f, Ui.solid(c.dangerText()));
		}
		float tx = x + 4 + 13 + 3;
		String name = name(e);
		int nameInk = hc ? Ui.WHITE : Ui.alpha(0.9f, 0xFFFFFF);
		tx += Ui.text(g, name, tx, y + 4.9f, NAME_K, nameInk, Ui.STRONG, true);
		if (!num.isEmpty()) Ui.text(g, num, tx + 3, y + 5.5f, NUMERAL_K, hc ? Ui.WHITE : Ui.solid(Ui.mix(c.structure(), 0xFFFFFF, 0.5f)), Ui.STRONG, true); // a caption: opaque
		boolean inf = t == EffectPills.INFINITE; // the infinity sign is small in the font: a little larger, on the same line
		Ui.textRight(g, t, x + w - 6, y + (inf ? 3.2f : 4.1f), inf ? 1.1f : TIME_K, Ui.solid(alarm ? c.dangerText() : 0xFFFFFF), Ui.STRONG);
	}

	private static final int CIRCLE = 20;
	private static final float[] CX = new float[CIRCLE + 1], CY = new float[CIRCLE + 1];
	static {
		for (int i = 0; i <= CIRCLE; i++) { double a = 2 * Math.PI * i / CIRCLE; CX[i] = (float) Math.sin(a); CY[i] = (float) -Math.cos(a); }
	}

	/** An arc of radius {@code r} from angle {@code a0} to {@code a1} (radians from the top, clockwise), as short strokes. */
	static void arc(GuiGraphicsExtractor g, float cx, float cy, float r, double a0, double a1, float th, int argb) {
		if (a1 - a0 < 1e-4) return;
		int n = Math.max(1, (int) Math.ceil((a1 - a0) / (2 * Math.PI / 28)));
		float px = cx + (float) Math.sin(a0) * r, py = cy - (float) Math.cos(a0) * r;
		for (int i = 1; i <= n; i++) {
			double a = a0 + (a1 - a0) * i / n;
			float qx = cx + (float) Math.sin(a) * r, qy = cy - (float) Math.cos(a) * r;
			Ui.line(g, px, py, qx, qy, th, argb);
			px = qx;
			py = qy;
		}
	}

	/** A ring from the top, clockwise, for {@code share} of the way round. */
	private static void circle(GuiGraphicsExtractor g, float cx, float cy, float r, double share, float th, int argb) {
		double end = Math.clamp(share, 0, 1) * CIRCLE;
		int whole = (int) end;
		for (int i = 0; i < whole; i++) Ui.line(g, cx + CX[i] * r, cy + CY[i] * r, cx + CX[i + 1] * r, cy + CY[i + 1] * r, th, argb);
		double rest = end - whole;
		if (rest > 0.02 && whole < CIRCLE) {
			double a = 2 * Math.PI * end / CIRCLE;
			Ui.line(g, cx + CX[whole] * r, cy + CY[whole] * r, cx + (float) Math.sin(a) * r, cy - (float) Math.cos(a) * r, th, argb);
		}
	}

	// ---- clock ----
	/**
	 * The clock's right edge sits this far left of the screen centre: clear of the compass strip (84 gu each side) and
	 * of the compass's HUD Studio box (120 gu each side), so the two boxes never overlap in Studio.
	 */
	static final float CLOCK_RIGHT = 126;
	/** The clock's box for HUD Studio, in gu: wide enough for "12:59 PM  Day 999". */
	static final float CLOCK_W = 78, CLOCK_TOP = 5, CLOCK_H = 17;
	private static long clockDay = Long.MIN_VALUE, realKey = Long.MIN_VALUE;
	private static String clockDayText = "";
	private static int realMinute;

	/**
	 * Settings > HUD > Clock: a small time line left of the compass, level with its letters, in the compass's own
	 * manner (white text with a soft shadow on the world, no card). Game time: the world's time (24-hour, or 12-hour by
	 * Clock format) after a diamond that is solid while the sun is up and hollow at night, then the day count, dim.
	 * Real time: this computer's clock after the clock icon, display only. Strings come from tables; the computer's
	 * time is read once a minute.
	 */
	private static void clock(GuiGraphicsExtractor g, Minecraft mc, Themes.Colors c, int cx, double u, Settings.Features f) {
		boolean real = f.clock() == Settings.Clock.REAL;
		int minute;
		if (real) {
			long key = System.currentTimeMillis() / 60000;
			if (key != realKey) { realKey = key; var t = java.time.LocalTime.now(); realMinute = t.getHour() * 60 + t.getMinute(); }
			minute = realMinute;
		} else {
			if (mc.level == null) return;
			long t = mc.level.getOverworldClockTime();
			minute = dev.caspel.nocten.core.GameClock.minuteOfDay(t);
			long day = dev.caspel.nocten.core.GameClock.day(t);
			if (day != clockDay) { clockDay = day; clockDayText = "Day " + day; }
		}
		String time = dev.caspel.nocten.core.GameClock.format(minute, f.clock12h());
		float k = 0.9f, dk = 0.74f;
		float tw = Ui.width(time, Ui.STRONG, k), dw = real ? 0 : Ui.width(clockDayText, Ui.STRONG, dk);
		float total = 10 + tw + (real ? 0 : 5 + dw);
		float x = (float) (cx / u) - CLOCK_RIGHT - total, cy = 13.9f;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		if (real) Ui.icon(g, "clock", x, cy - 3.75f, 7.5f, Ui.solid(Ui.mix(c.structure(), 0xFFFFFF, 0.55f)));
		else if (dev.caspel.nocten.core.GameClock.daytime(minute)) {
			Ui.diamond(g, x + 3.6f, cy, 8.6f, Ui.alpha(Ui.shade(0.6f), c.shadow()));
			Ui.diamond(g, x + 3.6f, cy, 6.6f, Ui.solid(c.highlight()));
		} else {
			Ui.diamond(g, x + 3.6f, cy, 8.8f, Ui.alpha(Ui.shade(0.6f), c.shadow()));
			Ui.diamondRing(g, x + 3.6f, cy, 7.2f, Ui.solid(Ui.mix(c.structure(), 0xFFFFFF, 0.8f)));
		}
		Ui.text(g, time, x + 10, 10.6f, k, Ui.WHITE, Ui.STRONG, true);
		if (!real) Ui.text(g, clockDayText, x + 10 + tw + 5, 11.5f, dk, Ui.highContrast() ? Ui.WHITE : Ui.alpha(0.82f, 0xFFFFFF), Ui.STRONG, true);
		g.pose().popMatrix();
	}

	private static final String[] DIR = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	/** Compass as in ui/01: N in the highlight colour, intercardinals smaller, white ticks every 15 degrees, a marker on top. */
	private static void compass(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, int cx, double u) {
		double yaw = ((p.getYRot() % 360) + 540) % 360; // 0 = north (-Z), clockwise
		double cxg = cx / u, span = 62, px = 1.35;
		compassMarks(mc, p, c, cxg, yaw, span, px);
		cardinals = 0;
		markerLabel = false;
		for (int a = 0; a < 360; a += 15) {
			double d = ((a - yaw + 540) % 360) - 180;
			if (Math.abs(d) > span) continue;
			double x = cxg + d * px;
			float fade = (float) Math.min(1, (1 - Math.abs(d) / span) * 1.8);
			// ticks make room for the markers; the letters stay, and a marker on one steps aside (compassMarkers)
			if (a % 45 != 0) for (int m = 0; m < marks; m++) fade *= (float) Math.clamp((Math.abs(x - markX[m]) - 3.5) / 4, 0, 1);
			if (a % 45 == 0) {
				String t = DIR[a / 45];
				float k = t.length() > 1 ? 0.78f : 0.98f;
				cardX[cardinals] = x;
				cardHalf[cardinals++] = Ui.width(t, Ui.STRONG, k) / 2;
				int col = Ui.alpha(fade, a == 0 ? c.highlight() : 0xFFFFFF);
				NoctenHud.text(g, t, x - Ui.width(t, Ui.STRONG, k) / 2, t.length() > 1 ? 11.4 : 10.4, k, col, u);
			} else {
				g.pose().pushMatrix();
				g.pose().scale((float) u, (float) u);
				Ui.rect(g, (float) x - 0.9f, 11, 1.8f, 5, Ui.alpha(0.6f * fade, c.shadow()));
				Ui.rect(g, (float) x - 0.4f, 11.4f, 0.8f, 4.2f, Ui.alpha(fade, 0xFFFFFF));
				g.pose().popMatrix();
			}
		}
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.spriteF(g, "caret", (float) cxg - 3.6f, 2.2f, 7.2f, 7.2f, Ui.alpha(0x99, c.shadow()));
		Ui.spriteF(g, "caret", (float) cxg - 2.8f, 2.8f, 5.6f, 5.6f, Ui.solid(c.highlight()));
		g.pose().popMatrix();
		if (marks > 0) compassMarkers(g, cxg, u);
		// a server (or world) with the reducedDebugInfo game rule hides the coordinates from F3: the compass hides them too
		boolean coords = !mc.showOnlyReducedInfo();
		if (coords) {
			String xyz = coordinates(p.getBlockX(), p.getBlockY(), p.getBlockZ());
			NoctenHud.text(g, xyz, cxg - Ui.width(xyz, Ui.STRONG, 0.9f) / 2, 22.6, 0.9f, 0xFFFFFFFF, u);
		}
		// the block ends under the coordinates, or under the focused marker's name and distance
		WorldEntryTitle.compassFloor = (float) ((markerLabel ? 40 : coords ? 31.5 : 22) + NoctenState.offsets().get("compass").dy());
	}

	private static int xyzX = Integer.MIN_VALUE, xyzY, xyzZ;
	private static String xyzText = "";

	/** The coordinates line, rebuilt only when the block position changes. */
	private static String coordinates(int x, int y, int z) {
		if (x != xyzX || y != xyzY || z != xyzZ) { xyzX = x; xyzY = y; xyzZ = z; xyzText = x + "   " + y + "   " + z; }
		return xyzText;
	}

	private static void criticalNumber(GuiGraphicsExtractor g, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u) {
		String hpText = Ui.num((int) Math.ceil(p.getHealth()));
		NoctenHud.text(g, hpText, cx / u + lay.heartsLeft() - 1 - Ui.width(hpText, Ui.STRONG, 1.16f), lay.rowY(lay.slotX(1)) - 5, 1.16f, Ui.solid(c.dangerText()), u);
	}

	/**
	 * Low health ("Red edges at low health"): a soft red vignette reaching 28 gu in from every edge, 12..18% at the
	 * middle of the edges and up to 32% in the corners, breathing slowly (steady with Reduced motion). High contrast
	 * draws no soft light: thin crisp borders instead, as before.
	 */
	private static void criticalBorders(GuiGraphicsExtractor g, Settings.Features f, Settings.Profile prof, Themes.Colors c, double u, long now) {
		if (!f.criticalBorders()) return;
		int w = g.guiWidth(), h = g.guiHeight();
		if (!Fx.lights()) {
			double pulse = prof.reducedMotion() ? 0.5 : 0.5 + 0.5 * Math.sin(now / 1000.0 * Math.PI * 2);
			int col = Ui.alpha((int) (60 + 70 * pulse), c.danger()), t = Math.max(2, (int) Math.round(3 * h / 360.0));
			g.fill(0, 0, w, t, col);
			g.fill(0, h - t, w, h, col);
			g.fill(0, t, t, h - t, col);
			g.fill(w - t, t, w, h - t, col);
			return;
		}
		double s = now / 1000.0;
		float edge = (float) HitFeedback.vignetteEdge(s, prof.reducedMotion());
		float corner = (float) HitFeedback.cornerExtra(edge, HitFeedback.vignetteCorner(s, prof.reducedMotion()));
		// the glow_line profile has faded to about 5% at 0.62 of its half width: the band is wide enough to reach depth d
		float d = (float) (HitFeedback.VIGNETTE_DEPTH * u), band = 3.2f * d;
		int col = Ui.alpha(edge, c.danger());
		Fx.glowLine(g, 0, 0, w, 0, band, col);
		Fx.glowLine(g, 0, h, w, h, band, col);
		Fx.glowLine(g, 0, 0, 0, h, band, col);
		Fx.glowLine(g, w, 0, w, h, band, col);
		if (corner > 0) {
			int cc = Ui.alpha(corner, c.danger());
			float k = 3.2f * d;
			Fx.glow(g, 0, 0, k, k, cc);
			Fx.glow(g, w, 0, k, k, cc);
			Fx.glow(g, 0, h, k, k, cc);
			Fx.glow(g, w, h, k, k, cc);
		}
	}

	// ---- damage direction ----
	private static final double[] AP = new double[2], AQ = new double[2];

	/**
	 * A short thin arc on the screen edge toward the last thing that hurt the player, fading over 250 ms. It follows the
	 * view while it fades (turning toward the attacker moves it to the top). Reduced motion: a brief soft tint on that
	 * side of the screen instead. High contrast: the crisp arc without its glow.
	 */
	private static void damageArc(GuiGraphicsExtractor g, Player p, Settings.Profile prof, Themes.Colors c, double u, long now) {
		if (!HudSignals.hasSource() || !HudSignals.hit.active(now)) return;
		double ms = HudSignals.hit.progress(now) * HitFeedback.ARC_MS;
		float a = (float) HitFeedback.arcAlpha(ms);
		if (a <= 0.01f) return;
		double ang = HitFeedback.relativeAngle(HudSignals.sourceX() - p.getX(), HudSignals.sourceZ() - p.getZ(), p.getYRot());
		float W = (float) (g.guiWidth() / u), H = (float) (g.guiHeight() / u), mx = W / 2, my = H / 2;
		int rgb = Ui.mix(c.danger(), 0xFFFFFF, 0.2f);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		if (prof.reducedMotion()) {
			// the side it came from, softly tinted: top for ahead, bottom (above the hotbar) for behind
			float k = (float) (0.22 * (1 - ms / HitFeedback.ARC_MS));
			double abs = Math.abs(ang);
			if (abs <= 45) Fx.glowLine(g, 0, 0, W, 0, 70, Ui.alpha(k, c.danger()));
			else if (abs >= 135) Fx.glowLine(g, 0, H, W, H, 70, Ui.alpha(k, c.danger()));
			else if (ang > 0) Fx.glowLine(g, W, 0, W, H, 70, Ui.alpha(k, c.danger()));
			else Fx.glowLine(g, 0, 0, 0, H, 70, Ui.alpha(k, c.danger()));
			g.pose().popMatrix();
			return;
		}
		double rx = mx - 26, top = my - 26, bottom = Math.min(my - 26, 92);
		int n = 8;
		double span = 13;
		for (int i = 0; i < n; i++) {
			HitFeedback.arcPoint(ang - span + 2 * span * i / n, rx, top, bottom, AP);
			HitFeedback.arcPoint(ang - span + 2 * span * (i + 1) / n, rx, top, bottom, AQ);
			float win = (float) Math.sin(Math.PI * (i + 0.5) / n);
			float x0 = mx + (float) AP[0], y0 = my + (float) AP[1], x1 = mx + (float) AQ[0], y1 = my + (float) AQ[1];
			if (Fx.lights()) Fx.glowLine(g, x0, y0, x1, y1, 10, Ui.alpha(0.45f * a * win, c.danger()));
			Ui.line(g, x0, y0, x1, y1, 1.6f + 0.8f * win, Ui.alpha(a * (0.35f + 0.65f * win), rgb));
		}
		g.pose().popMatrix();
	}

	// ---- death marker ----
	private static final double[] MP = new double[3];
	private static int lastMetres = -1;
	private static String metres = "";

	private static String metres(double d) {
		int m = (int) Math.round(d);
		if (m != lastMetres) { lastMetres = m; metres = m + " m"; }
		return metres;
	}

	/**
	 * After a respawn, where the player died: a faint diamond floating over the spot (clamped to the screen edges,
	 * above the hotbar, when it is off screen or behind), with the distance under it. It fades out within 6 blocks.
	 */
	private static void deathMarker(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Profile prof, Themes.Colors c, double u, long now) {
		WorldMarker m = HudSignals.death;
		if (mc.level == null || !m.active(p.getX(), p.getY(), p.getZ(), HudSignals.dimension(mc.level), now)) return;
		double dist = m.distance(p.getX(), p.getY(), p.getZ());
		float fade = (float) WorldMarker.fade(dist);
		if (fade <= 0.01f) return;
		var cam = mc.gameRenderer.mainCamera();
		var at = cam.position();
		float fov = cam.getFov();
		if (!(fov > 1)) fov = mc.options.fov().get();
		double bob = Fx.travel() ? 0.12 * Math.sin(now / 1000.0 * 1.6) : 0;
		float W = (float) (g.guiWidth() / u), H = (float) (g.guiHeight() / u);
		WorldMarker.project(m.x() - at.x, m.y() + 1.3 + bob - at.y, m.z() - at.z, cam.yRot(), cam.xRot(), fov, W, H, 18, 44, 112, MP);
		boolean onScreen = MP[2] > 0;
		float x = (float) MP[0], y = (float) MP[1], a = fade * (onScreen ? 0.85f : 0.7f);
		int rgb = Ui.mix(c.dangerText(), 0xFFFFFF, 0.35f);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float size = onScreen ? 12 : 9;
		if (Fx.lights()) Fx.glowDiamond(g, x, y, size * 2.6f, Ui.alpha(0.30f * a, c.danger()));
		Ui.diamond(g, x, y, size + 2.4f, Ui.alpha(Ui.shade(0.55f) * a, c.shadow()));
		Ui.diamondRing(g, x, y, size, Ui.alpha(a, rgb));
		Ui.diamond(g, x, y, size * 0.36f, Ui.alpha(a, rgb));
		String t = metres(dist);
		float tw = Ui.width(t, Ui.STRONG, 0.78f);
		float tx = Math.clamp(x - tw / 2, 4, W - 4 - tw);
		Ui.text(g, t, tx, y + size / 2 + 3.5f, 0.78f, Ui.alpha(a, 0xFFFFFF), Ui.STRONG, true);
		g.pose().popMatrix();
	}

	// ---- markers on the compass strip: waypoints of this dimension, and the session death marker ----
	private static final int MARKS = Waypoints.MAX + 1;
	private static final double[] markX = new double[MARKS], markDist = new double[MARKS];
	private static final int[] markCount = new int[MARKS];
	private static final int[] markRgb = new int[MARKS];
	private static final float[] markAlpha = new float[MARKS];
	private static final String[] markName = new String[MARKS];
	private static final boolean[] markIn = new boolean[MARKS];
	private static int marks;
	/** The cardinal letters on the strip this frame (centre and half width, gu), and whether a marker label is drawn. */
	private static final double[] cardX = new double[8], cardHalf = new double[8];
	private static int cardinals;
	private static boolean markerLabel;

	/**
	 * Where each marker sits on the compass strip, in gu (held at the strip's edge when outside it): the visible
	 * waypoints of this world and dimension (nearest first), and the death marker when no Death waypoint took its place.
	 */
	private static void compassMarks(Minecraft mc, Player p, Themes.Colors c, double cxg, double yaw, double span, double px) {
		marks = 0;
		if (mc.level == null) return;
		for (int i = 0; i < Waypoints.nearCount && marks < MARKS; i++) {
			Waypoint w = Waypoints.near[i];
			double dist = Waypoints.nearDist[i];
			float fade = (float) WorldMarker.fade(dist);
			if (fade <= 0.01f) continue;
			mark(cxg, yaw, span, px, WorldMarker.compassBearing(w.x() + 0.5 - p.getX(), w.z() + 0.5 - p.getZ()), dist, fade, Minimap.colour(w, c), w.name());
		}
		WorldMarker m = HudSignals.death;
		if (!Waypoints.deathHere && marks < MARKS && m.active(p.getX(), p.getY(), p.getZ(), HudSignals.dimension(mc.level), Fx.millis())) {
			double dist = m.distance(p.getX(), p.getY(), p.getZ());
			if (WorldMarker.fade(dist) > 0.01)
				mark(cxg, yaw, span, px, WorldMarker.compassBearing(m.x() - p.getX(), m.z() - p.getZ()), dist, (float) WorldMarker.fade(dist),
					Ui.mix(c.dangerText(), 0xFFFFFF, 0.35f), null);
		}
	}

	private static void mark(double cxg, double yaw, double span, double px, double bearing, double dist, float fade, int rgb, String name) {
		double d = HitFeedback.wrap(bearing - yaw);
		double x = cxg + Math.clamp(d, -(span - 4), span - 4) * px;
		for (int i = 0; i < marks; i++) {
			if (Math.abs(x - markX[i]) >= 6) continue;
			markCount[i]++;
			return;
		}
		markCount[marks] = 1;
		markX[marks] = x;
		markIn[marks] = Math.abs(d) < span - 4;
		markDist[marks] = dist;
		markRgb[marks] = rgb;
		markAlpha[marks] = fade * (markIn[marks] ? 1f : 0.6f);
		markName[marks] = name;
		marks++;
	}

	/**
	 * The markers on the compass strip: small diamonds in their colours (a marker on a cardinal letter steps just beside
	 * it, so the letter stays readable; a stack shows its count to the right, with a shadow); the one nearest the centre
	 * of the strip (the way you face) also gets its name and distance under the coordinates, in white after a small
	 * diamond in its colour (a light colour on a bright sky was unreadable as text).
	 */
	private static void compassMarkers(GuiGraphicsExtractor g, double cxg, double u) {
		Themes.Colors c = NoctenState.shownColors();
		int focus = -1;
		for (int m = 0; m < marks; m++) if (markIn[m] && (focus < 0 || Math.abs(markX[m] - cxg) < Math.abs(markX[focus] - cxg))) focus = m;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		for (int m = marks - 1; m >= 0; m--) {
			float a = markAlpha[m];
			float x = (float) markX[m];
			// a stack's count sits right of its diamond: a marker left of a letter keeps the count clear of it too
			// (it read "2S"), so the room on that side includes the count's width
			float cw = markCount[m] > 1 ? Ui.width(Ui.num(markCount[m]), Ui.STRONG, 0.7f) + 1.5f : 0;
			for (int i = 0; i < cardinals; i++) {
				double left = cardHalf[i] + 4 + cw, right = cardHalf[i] + 4;
				if (x < cardX[i] && cardX[i] - x < left) x = (float) (cardX[i] - left);
				else if (x >= cardX[i] && x - cardX[i] < right) x = (float) (cardX[i] + right);
			}
			if (markCount[m] > 1) {
				Ui.diamondRing(g, x, 10.5f, 7, Ui.alpha(a, markRgb[m]));
				Ui.text(g, Ui.num(markCount[m]), x + 4.4f, 12.6f, 0.7f, Ui.alpha(a, Ui.WHITE), Ui.STRONG, true);
			}
			Ui.diamond(g, x, 13.5f, 8.4f, Ui.alpha(Ui.shade(0.6f) * a, c.shadow()));
			Ui.diamond(g, x, 13.5f, m == focus ? 6.8f : 6.2f, Ui.alpha(a, markRgb[m]));
		}
		g.pose().popMatrix();
		if (focus < 0 || Math.abs(markX[focus] - cxg) > 30) return;
		markerLabel = true;
		String t = metres(markDist[focus]);
		String name = markName[focus] == null ? "Death" : markName[focus];
		float k = 0.74f, a = 0.9f * markAlpha[focus];
		float nw = Ui.width(name, Ui.STRONG, k), tw = Ui.width(t, Ui.STRONG, k), x0 = (float) (cxg - (6 + nw + 5 + tw) / 2);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.diamond(g, x0 + 2.2f, 35.6f, 5.4f, Ui.alpha(Ui.shade(0.6f) * a, c.shadow()));
		Ui.diamond(g, x0 + 2.2f, 35.6f, 4, Ui.alpha(a, markRgb[focus]));
		g.pose().popMatrix();
		NoctenHud.text(g, name, x0 + 6, 32.2, k, Ui.alpha(a, 0xFFFFFF), u);
		NoctenHud.text(g, t, x0 + 6 + nw + 5, 32.2, k, Ui.alpha(a, Ui.dim()), u);
	}

	// ---- waypoints floating in the world ----
	private static final int[] wpMetres = new int[Waypoints.MAX];
	private static final String[] wpLabel = new String[Waypoints.MAX];
	private static final float[] wpX = new float[Waypoints.MAX], wpY = new float[Waypoints.MAX], wpSize = new float[Waypoints.MAX], wpA = new float[Waypoints.MAX],
		wpNw = new float[Waypoints.MAX], wpDw = new float[Waypoints.MAX], wpLx = new float[Waypoints.MAX], wpLy = new float[Waypoints.MAX], wpLw = new float[Waypoints.MAX];
	private static final boolean[] wpOn = new boolean[Waypoints.MAX], wpShow = new boolean[Waypoints.MAX], wpDraw = new boolean[Waypoints.MAX];

	private static String wpDistance(int slot, double d) {
		int m = (int) Math.round(d);
		if (wpLabel[slot] == null || wpMetres[slot] != m) { wpMetres[slot] = m; wpLabel[slot] = MapMath.distance(d); }
		return wpLabel[slot];
	}

	/**
	 * Settings > Map > Waypoints in the world: a diamond floating 1.2 blocks over each visible waypoint, with its name
	 * and distance, smaller when far (core MapMath.markerScale), held at the screen's sides when it is off to the side,
	 * hidden when it is behind you, fading out within 6 blocks. Reduced motion: no bob. High contrast: no halo.
	 */
	private static void waypointMarkers(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, double u, long now) {
		if (mc.level == null || Waypoints.nearCount == 0) return;
		var cam = mc.gameRenderer.mainCamera();
		var at = cam.position();
		float fov = cam.getFov();
		if (!(fov > 1)) fov = mc.options.fov().get();
		float W = (float) (g.guiWidth() / u), H = (float) (g.guiHeight() / u);
		double bob = Fx.travel() ? 0.1 * Math.sin(now / 1000.0 * 1.4) : 0;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float k = 0.78f;
		int n = Waypoints.nearCount;
		for (int i = 0; i < n; i++) { // first pass, nearest first: project and size each label so crowded ones can be spread out
			Waypoint w = Waypoints.near[i];
			double dist = Waypoints.nearDist[i];
			float fade = (float) WorldMarker.fade(dist);
			wpShow[i] = wpDraw[i] = false;
			if (fade <= 0.01f) continue;
			double dx = w.x() + 0.5 - at.x, dy = w.y() + 1.2 + bob - at.y, dz = w.z() + 0.5 - at.z;
			if (WorldMarker.depth(dx, dy, dz, cam.yRot(), cam.xRot()) <= 0.2) continue; // behind: hidden
			WorldMarker.project(dx, dy, dz, cam.yRot(), cam.xRot(), fov, W, H, 18, 44, 112, MP);
			boolean onScreen = MP[2] > 0;
			float x = (float) MP[0], y = (float) MP[1];
			float size = (float) ((onScreen ? 11 : 8.5) * MapMath.markerScale(dist));
			String d = wpDistance(i, dist);
			float dw = Ui.width(d, Ui.STRONG, 0.7f), nw = onScreen ? Ui.width(w.name(), Ui.STRONG, k) : 0;
			float total = onScreen ? nw + 4 + dw : dw;
			wpX[i] = x; wpY[i] = y; wpSize[i] = size; wpA[i] = fade * (onScreen ? 0.95f : 0.75f); wpOn[i] = onScreen; wpNw[i] = nw; wpDw[i] = dw;
			wpLx[i] = Math.clamp(x - total / 2, 4, W - 4 - total);
			wpLy[i] = y + size / 2 + 3.2f;
			wpLw[i] = total;
			wpShow[i] = wpDraw[i] = true;
		}
		LabelLayout.place(wpLx, wpLy, wpLw, 8f, n, wpShow); // labels never overlap; a crowded one is left off (its diamond stays)
		for (int i = n - 1; i >= 0; i--) {
			if (!wpDraw[i]) continue;
			Waypoint w = Waypoints.near[i];
			float x = wpX[i], y = wpY[i], size = wpSize[i], a = wpA[i];
			// under the world-entry card the diamond steps back (its label is left off below) so the card reads
			if (biomeBounds != null && x > biomeBounds.x() && x < biomeBounds.x() + biomeBounds.w() && y > biomeBounds.y() && y < biomeBounds.y() + biomeBounds.h()) a *= 0.3f;
			int rgb = Minimap.colour(w, c);
			if (Fx.lights()) Fx.glowDiamond(g, x, y, size * 2.6f, Ui.alpha(0.26f * a, rgb));
			Ui.diamond(g, x, y, size + 2.4f, Ui.alpha(Ui.shade(0.55f) * a, c.shadow()));
			Ui.diamondRing(g, x, y, size, Ui.alpha(a, rgb));
			Ui.diamond(g, x, y, size * 0.42f, Ui.alpha(a, rgb));
			if (!wpShow[i]) continue;
			if (biomeBounds != null && wpLx[i] < biomeBounds.x() + biomeBounds.w() && wpLx[i] + wpLw[i] > biomeBounds.x()
					&& wpLy[i] < biomeBounds.y() + biomeBounds.h() && wpLy[i] + 8 > biomeBounds.y()) continue;
			String d = wpDistance(i, Waypoints.nearDist[i]);
			float tx = wpLx[i], ty = wpLy[i];
			if (wpOn[i]) {
				Ui.text(g, w.name(), tx, ty, k, Ui.alpha(a, 0xFFFFFF), Ui.STRONG, true);
				Ui.text(g, d, tx + wpNw[i] + 4, ty + 0.6f, 0.7f, Ui.alpha(a, Ui.mix(rgb, 0xFFFFFF, 0.45f)), Ui.STRONG, true);
			} else Ui.text(g, d, tx, ty, 0.7f, Ui.alpha(a, 0xFFFFFF), Ui.STRONG, true);
		}
		g.pose().popMatrix();
	}
}
