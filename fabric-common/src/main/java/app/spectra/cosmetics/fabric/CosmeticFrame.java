package app.spectra.cosmetics.fabric;

import java.util.List;
import app.spectra.cosmetics.core.Particles;

/** A frame owns its animation data. Deferred rendering never reads a live entity or animator. */
public final class CosmeticFrame {
        private final List<Item> items;
        public CosmeticFrame(List<Item> items) {
            this.items = items;
        }
        public List<Item> items() { return items; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof CosmeticFrame)) return false;
            CosmeticFrame other = (CosmeticFrame) value;
            return java.util.Objects.equals(items, other.items);
        }
        @Override public int hashCode() { return java.util.Objects.hash(items); }

    public static final CosmeticFrame EMPTY = new CosmeticFrame(java.util.Collections.emptyList());
    public static final class Item {
        private final Cosmetic cosmetic;
        private final float[] bones;
        private final Particles.Frame particles;
        public Item(Cosmetic cosmetic, float[] bones, Particles.Frame particles) {
            this.cosmetic = cosmetic;
            this.bones = bones;
            this.particles = particles;
        }
        public Cosmetic cosmetic() { return cosmetic; }
        public float[] bones() { return bones; }
        public Particles.Frame particles() { return particles; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Item)) return false;
            Item other = (Item) value;
            return java.util.Objects.equals(cosmetic, other.cosmetic) && java.util.Objects.equals(bones, other.bones);
        }
        @Override public int hashCode() { return java.util.Objects.hash(cosmetic, bones); }
}

    public static CosmeticFrame capture(Object player, float partialTick, float distance, float speed) {
        if (Cosmetics.broken() || Platform.invisible(player) || Platform.spectator(player)) return EMPTY;
        Worn worn = Cosmetics.wornBy(player);
        if (worn.isEmpty()) return EMPTY;
        return new CosmeticFrame(worn.items().stream().map(item -> {
            item.update(player, partialTick, distance, speed);
            return new Item(item.cosmetic(), item.animator().bones().clone(), item.particleFrame(player, partialTick));
        }).collect(java.util.stream.Collectors.toList()));
    }
}
