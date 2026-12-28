package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.PrismMix;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * A pack as Prism lets the game see it: the same pack, with client assets of some kinds hidden (so a lower pack, the
 * one chosen in Prism, supplies them). Read-only view; nothing on disk changes.
 */
final class FilteredPack implements PackResources {
	private final PackResources inner;
	private final Set<PrismMix.Kind> hidden;

	FilteredPack(PackResources inner, Set<PrismMix.Kind> hidden) { this.inner = inner; this.hidden = hidden; }

	private boolean hides(PackType type, String path) {
		if (type != PackType.CLIENT_RESOURCES) return false;
		PrismMix.Kind k = PrismMix.Kind.of(path);
		return k != null && hidden.contains(k);
	}

	@Override public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
		return hides(type, id.getPath()) ? null : inner.getResource(type, id);
	}

	@Override public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
		inner.listResources(type, namespace, directory, (id, supplier) -> { if (!hides(type, id.getPath())) output.accept(id, supplier); });
	}

	@Override public Set<String> getNamespaces(PackType type) { return inner.getNamespaces(type); }
	@Override public PackLocationInfo location() { return inner.location(); }
	@Override public IoSupplier<InputStream> getRootResource(String... path) { return inner.getRootResource(path); }
	@Override public <T> T getMetadataSection(MetadataSectionType<T> type) throws IOException { return inner.getMetadataSection(type); }
	@Override public void close() { inner.close(); }
}
