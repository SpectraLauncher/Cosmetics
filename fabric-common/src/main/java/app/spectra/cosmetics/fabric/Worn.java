package app.spectra.cosmetics.fabric;

import app.spectra.cosmetics.core.Animation.Event;
import app.spectra.cosmetics.core.Animator;
import app.spectra.cosmetics.core.Particles;

import java.util.List;

/** What one player wears, and what they were doing a tick ago. */
public final class Worn {
    public static final class Item {
        private final Cosmetic cosmetic;
        private final Animator animator;
        private final Particles.Emitter particles;
        private final app.spectra.cosmetics.core.Follower follower;
        private final float[] spot;
        public Item(Cosmetic cosmetic, Animator animator, long seed) {
            this.cosmetic = cosmetic;
            this.animator = animator;
            particles = cosmetic.particles() == null ? null : cosmetic.particles().emitter(seed);
            spot = cosmetic.pet ? cosmetic.model().spot() : null;
            follower = spot == null ? null : new app.spectra.cosmetics.core.Follower();
        }
        /** Poses it on its wearer for this frame. */
        public void update(Object player, float partialTick, float distance, float speed) {
            float now = (Platform.ticks(player) + partialTick) / 20;
            animator.update(now, Platform.gameTime(player), now, distance, speed);
        }
        /** Poses a pet for this frame and says where it stands: x, y, z in blocks and yaw in degrees. */
        public double[] pose(Object player, float partialTick) {
            float now = (Platform.ticks(player) + partialTick) / 20;
            double[] at = follower.frame(partialTick);
            animator.update(now, Platform.gameTime(player), now, 0, 0, follower);
            return at;
        }
        void step(Object player) {
            double[] owner = Platform.particleOrigin(player, 1);
            follower.tick((x, y, z) -> Platform.blockTop(player, x, y, z), owner[0], owner[1], owner[2], (float) owner[3], spot);
        }
        boolean pet() { return follower != null; }
        boolean placed() { return follower.placed(); }
        public Cosmetic cosmetic() { return cosmetic; }
        public Animator animator() { return animator; }
        public Particles.Frame particleFrame(Object player, float partialTick) {
            return particles == null ? Particles.Frame.EMPTY : particles.frame(partialTick, Platform.particleBasis(player, partialTick), Platform.particleOrigin(player, partialTick))
                    .recolored(cosmetic.look().shift(app.spectra.cosmetics.core.Look.Layer.PARTICLES));
        }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Item)) return false;
            Item other = (Item) value;
            return java.util.Objects.equals(cosmetic, other.cosmetic) && java.util.Objects.equals(animator, other.animator);
        }
        @Override public int hashCode() { return java.util.Objects.hash(cosmetic, animator); }
}

    static final Worn NOTHING = new Worn(null, java.util.Collections.emptyList());

    private final List<Item> all, items, pets;
    private boolean onGround = true;
    private boolean swinging;
    private boolean crouching;
    private int hurtTime;

    Worn(Object player, List<Cosmetic> cosmetics) {
        List<Item> items = cosmetics.stream().map(c -> new Item(c, new Animator(c.model(), c.animations(),
                Platform.uuid(player).getLeastSignificantBits() ^ c.id().hashCode()),
                Platform.uuid(player).getMostSignificantBits() ^ c.id().hashCode())).collect(java.util.stream.Collectors.toList());
        this.all = items;
        // A pet walks the world on its own, so it is drawn with the world and not on its owner.
        // A cape is the player's own cape, drawn by the game.
        this.items = all.stream().filter(i -> !i.pet() && !i.cosmetic().cape).collect(java.util.stream.Collectors.toList());
        this.pets = all.stream().filter(Item::pet).collect(java.util.stream.Collectors.toList());
    }

    boolean isEmpty() {
        return items.isEmpty();
    }

    /** The cape worn, or null. */
    Platform.Texture cape() {
        for (Item item : all) if (item.cosmetic().cape) return item.cosmetic().texture();
        return null;
    }

    List<Item> pets() {
        return pets;
    }

    boolean matches(List<Cosmetic> selection) {
        if (selection.size() != all.size()) return false;
        for (int i = 0; i < all.size(); i++) if (all.get(i).cosmetic() != selection.get(i)) return false;
        return true;
    }

    List<Item> items() {
        return items;
    }

    void tick(Object player) {
        if (all.isEmpty()) return;
        for (Item pet : pets) pet.step(player);
        boolean visible = !Platform.invisible(player) && !Platform.spectator(player);
        for (Item item : items) if (item.particles != null) item.particles.tick(visible, Platform.particleOrigin(player, 1));
        fire(player, Event.TICK, true);
        fire(player, Event.JUMP, onGround && !Platform.onGround(player) && Platform.verticalSpeed(player) > 0);
        fire(player, Event.LAND, !onGround && Platform.onGround(player));
        fire(player, Event.SWING, Platform.swinging(player) && !swinging);
        fire(player, Event.SNEAK, Platform.crouching(player) && !crouching);
        fire(player, Event.HURT, Platform.hurtTime(player) > hurtTime);
        onGround = Platform.onGround(player);
        swinging = Platform.swinging(player);
        crouching = Platform.crouching(player);
        hurtTime = Platform.hurtTime(player);
    }

    private void fire(Object player, Event event, boolean happened) {
        if (!happened) return;
        // A pet does not jump or swing when its owner does.
        for (Item item : event == Event.TICK ? all : items) item.animator.fire(event, Platform.gameTime(player), Platform.ticks(player) / 20f);
    }
}
