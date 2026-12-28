package dev.caspel.nocten.fabric.test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Small resource packs written into the test run's resourcepacks folder, so Prism has real columns to show (ui/07):
 * Ember (made for 26.3), Meadow (16x blocks and mobs), Quiet Rain (sounds), Softline (32x items and interface),
 * and, not in use, Inkwell, Tall Grass and Nether Plus (needs a newer game). Test only.
 */
final class TestPacks {
	private TestPacks() {}

	static void write(Path dir) throws IOException {
		pack(dir, "Ember", 97, 97);
		png(dir, "Ember", "textures/block/stone.png", 16, (x, y) -> ((x + y) % 4 == 0) ? 0xFFB0502A : 0xFFE08A4A);
		png(dir, "Ember", "textures/item/stick.png", 16, (x, y) -> x == y ? 0xFFF0B27A : 0);
		png(dir, "Ember", "textures/gui/sprites/hud/heart/container.png", 9, (x, y) -> 0xFF3A1D14);

		pack(dir, "Meadow", 90, 110);
		// A grey checkerboard: tinted green by the biome, it is unmistakable on the superflat world.
		png(dir, "Meadow", "textures/block/grass_block_top.png", 16, (x, y) -> ((x / 4 + y / 4) % 2 == 0) ? 0xFFFFFFFF : 0xFF707070);
		png(dir, "Meadow", "textures/entity/meadow_marker.png", 16, (x, y) -> 0xFF7CBD6B);

		pack(dir, "Quiet Rain", 90, 110);
		Path s = dir.resolve("Quiet Rain/assets/minecraft/sounds.json");
		Files.createDirectories(s.getParent());
		Files.writeString(s, "{}");

		pack(dir, "Softline", 90, 110);
		png(dir, "Softline", "textures/item/diamond_sword.png", 32, (x, y) -> Math.abs(x - (31 - y)) <= 2 && y < 26 ? 0xFFB9E8F0
			: Math.abs(x - (31 - y)) <= 5 && y >= 22 && y <= 26 ? 0xFF9A7AE0 : x < 8 && y > 23 && Math.abs(x - (31 - y)) <= 3 ? 0xFF6A4AB0 : 0);
		png(dir, "Softline", "textures/item/potion.png", 32, (x, y) -> {
			int dx = x - 16, dy = y - 20;
			if (dx * dx + dy * dy < 81) return 0xFFB070E8;
			return y >= 4 && y < 12 && Math.abs(dx) < 3 ? 0xFFE8E0F0 : 0;
		});
		png(dir, "Softline", "textures/gui/sprites/hud/heart/full.png", 18, (x, y) -> heart(x / 2, y / 2) ? 0xFFF28FB5 : 0);
		png(dir, "Softline", "textures/gui/sprites/hud/food_full.png", 18, (x, y) -> Math.abs(x - y) < 5 && x > 2 && x < 16 ? 0xFFF0B28A : 0);

		pack(dir, "Inkwell", 90, 110);
		png(dir, "Inkwell", "textures/gui/sprites/hud/heart/full.png", 9, (x, y) -> heart(x, y) ? 0xFF303040 : 0);
		pack(dir, "Tall Grass", 90, 110);
		png(dir, "Tall Grass", "textures/block/short_grass.png", 16, (x, y) -> x % 3 == 0 ? 0xFF90C070 : 0);
		pack(dir, "Nether Plus", 120, 130);
		png(dir, "Nether Plus", "textures/block/netherrack.png", 16, (x, y) -> 0xFF702020);
	}

	/** Names of the "many packs" collection (audit #30, #40): long names, mixed formats, an icon each. */
	static final String[] MANY = {"Crisp Autumn Foliage Extended Edition", "Better Lanterns", "Vanilla Tweaks Lower Fire", "Clear Glass Connected",
		"Ores Outlined", "Soft Interface Dark Mode", "Quiet Night Ambience", "Fresh Animals", "Low On Fire", "Round Trees", "Pastel Skies",
		"Sharper Swords", "Classic Sounds Restored", "Readable Signs", "Mossy Stone Variants", "Glowing Ores", "Cozy Beds",
		"Bright Water", "Minimal Hotbar", "Retro Text Font Pack"};

	/** Twenty small packs with icons; the first eight are put in use by the test, the rest wait in the drawer. */
	static void writeMany(Path dir) throws IOException {
		for (int i = 0; i < MANY.length; i++) {
			String n = MANY[i];
			int hue = i * 37;
			pack(dir, n, i % 5 == 4 ? 70 : 90, i % 5 == 4 ? 80 : 110);
			String kind = switch (i % 4) { case 0 -> "textures/block/oak_leaves.png"; case 1 -> "textures/item/lantern.png"; case 2 -> "textures/gui/sprites/hud/heart/full.png"; default -> "textures/entity/pig/pig.png"; };
			png(dir, n, kind, 16, (x, y) -> 0xFF000000 | java.awt.Color.HSBtoRGB(hue / 360f, 0.5f, 0.4f + 0.04f * ((x + y) % 8)));
			BufferedImage icon = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++)
				icon.setRGB(x, y, 0xFF000000 | java.awt.Color.HSBtoRGB(hue / 360f, 0.55f, Math.abs(x - 32) + Math.abs(y - 32) < 22 ? 0.9f : 0.45f));
			ImageIO.write(icon, "png", dir.resolve(n).resolve("pack.png").toFile());
		}
	}

	private static boolean heart(int x, int y) {
		return y >= 1 && y <= 7 && Math.abs(x - 4) <= 4 - Math.max(0, y - 4) && !(y == 1 && x == 4);
	}

	interface Px { int at(int x, int y); }

	private static void pack(Path dir, String name, int min, int max) throws IOException {
		Path p = dir.resolve(name);
		Files.createDirectories(p);
		Files.writeString(p.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"" + name + " (Nocten test pack)\",\"min_format\":" + min + ",\"max_format\":" + max + "}}");
	}

	private static void png(Path dir, String pack, String path, int size, Px px) throws IOException {
		Path f = dir.resolve(pack).resolve("assets/minecraft").resolve(path);
		Files.createDirectories(f.getParent());
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) img.setRGB(x, y, px.at(x, y));
		ImageIO.write(img, "png", f.toFile());
	}
}
