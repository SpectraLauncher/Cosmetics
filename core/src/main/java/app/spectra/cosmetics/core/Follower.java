package app.spectra.cosmetics.core;

/**
 * A pet that walks the world like a tame mob: it keeps a few blocks from its owner,
 * walks after them when they leave, steps onto slabs, jumps onto blocks, falls,
 * and comes back to them when it gets lost. Steps once a game tick, in blocks;
 * {@link #frame} smooths it out between ticks.
 */
public final class Follower {
    /** The blocks around the pet, as the game's collision shapes see them. */
    public interface World {
        /** Height of the top of what stops a mob in this block, 0 to 1.5, or -1 when nothing does. */
        double top(int x, int y, int z);
    }

    /** The game draws the player model at 15/16 size. */
    static final float SCALE = .9375f;
    static final double GRAVITY = .08, JUMP = .42, STEP = .6, CLIMB = 1.3, REACH = .3;
    /** It sets off when its owner is further than FAR and stops within NEAR. */
    static final double NEAR = 2.2, FAR = 3.5, LOST = 14;

    double x, y, z, lastX, lastY, lastZ, vy;
    /** The way it faces, in degrees as the game counts yaw. */
    float yaw, lastYaw;
    /** Model pixels walked, which drive the walk animation. */
    float walked, lastWalked;
    boolean grounded, following;
    int stuck;
    private boolean placed;

    /**
     * Filled in by {@link #frame}: model pixels walked and per second, and the turn that
     * faces its bones along {@link #yaw} when drawn as a mob facing yaw 180 would be.
     */
    float distance, speed;
    final float[] place = new float[4];

    /**
     * One game tick.
     * @param px owner's feet, in blocks
     * @param ownerYaw owner's body yaw in degrees
     * @param spot where the pet rests beside its owner, x and z in the owner's model pixels
     */
    public void tick(World world, double px, double py, double pz, float ownerYaw, float[] spot) {
        lastX = x; lastY = y; lastZ = z; lastYaw = yaw; lastWalked = walked;
        double dx = px - x, dz = pz - z, gap = Math.hypot(dx, dz);
        if (!placed || gap > LOST || Math.abs(py - y) > 8 || stuck > 40) {
            arrive(world, px, py, pz, ownerYaw, spot);
            return;
        }
        if (gap > FAR) following = true;
        else if (gap < NEAR) following = false;

        double movedX = 0, movedZ = 0;
        if (following) {
            // Faster the further behind it is, so it keeps up with a sprinting owner.
            double pace = Math.min(.45, .16 + (gap - NEAR) * .06);
            double sx = dx / gap * pace, sz = dz / gap * pace;
            double beforeX = x, beforeZ = z;
            walk(world, sx, sz);
            movedX = x - beforeX;
            movedZ = z - beforeZ;
            stuck = Math.hypot(movedX, movedZ) < .01 ? stuck + 1 : 0;
        } else stuck = 0;
        fall(world);

        double moved = Math.hypot(movedX, movedZ);
        walked += (float) (moved * 16 / SCALE);
        float facing = moved > .01 ? heading(movedX, movedZ) : following ? yaw : heading(dx, dz);
        yaw += Math.max(-20, Math.min(20, wrap(facing - yaw)));
    }

    private void arrive(World world, double px, double py, double pz, float ownerYaw, float[] spot) {
        double r = Math.toRadians(ownerYaw);
        double c = Math.cos(r), s = Math.sin(r), k = SCALE / 16;
        x = px + k * (c * spot[0] + s * spot[1]);
        z = pz + k * (s * spot[0] - c * spot[1]);
        double ground = ground(world, x, py + .5, z);
        y = ground > py - 3 ? ground : py;
        vy = 0; grounded = true; following = false; stuck = 0;
        yaw = ownerYaw;
        lastX = x; lastY = y; lastZ = z; lastYaw = yaw; lastWalked = walked;
        placed = true;
    }

    /** Moves sideways unless a wall is in the way; a low step it climbs, a block it jumps at. */
    private void walk(World world, double sx, double sz) {
        double len = Math.hypot(sx, sz);
        double nx = x + sx, nz = z + sz;
        // What the front of the pet would bump into.
        double ex = nx + sx / len * REACH, ez = nz + sz / len * REACH;
        double wall = obstacle(world, ex, ez, y);
        double rise = wall - y;
        if (rise <= 1e-3) { x = nx; z = nz; return; }
        if (grounded && rise <= STEP && clear(world, ex, ez, wall)) { x = nx; z = nz; y = wall; return; }
        if (grounded && rise <= CLIMB && clear(world, ex, ez, wall)) { vy = JUMP; grounded = false; }
    }

    private void fall(World world) {
        if (grounded) {
            double ground = ground(world, x, y + 1e-3, z);
            if (ground >= y - 1e-3) { y = Math.max(y, ground); return; }
            grounded = false;
        }
        double next = y + vy;
        if (vy > 0 && world.top(floor(x), floor(next + .6), floor(z)) >= 0) vy = 0;
        double ground = ground(world, x, y + 1e-3, z);
        if (vy <= 0 && next <= ground) {
            y = ground; vy = 0; grounded = true;
        } else {
            y = next;
            vy = (vy - GRAVITY) * .98;
        }
    }

    /** The highest top of anything at or below {@code fromY}, looking four blocks down. */
    static double ground(World world, double x, double fromY, double z) {
        int bx = floor(x), bz = floor(z);
        for (int cy = floor(fromY); cy >= floor(fromY) - 4; cy--) {
            double top = world.top(bx, cy, bz);
            if (top >= 0 && cy + top <= fromY) return cy + top;
            // A fence reaches into the block above it.
            double below = world.top(bx, cy - 1, bz);
            if (below > 1 && cy - 1 + below <= fromY) return cy - 1 + below;
        }
        return Double.NEGATIVE_INFINITY;
    }

    /** The highest top of anything the pet's body would stand in at this spot, or below its feet. */
    static double obstacle(World world, double x, double z, double feet) {
        int bx = floor(x), bz = floor(z);
        double highest = Double.NEGATIVE_INFINITY;
        for (int cy = floor(feet) - 1; cy <= floor(feet + .9); cy++) {
            double top = world.top(bx, cy, bz);
            if (top >= 0 && cy + top > feet + 1e-3) highest = Math.max(highest, cy + top);
        }
        return highest;
    }

    /** Room for the pet to stand on top of {@code floor}. */
    private static boolean clear(World world, double x, double z, double floor) {
        int above = floor(floor + .5);
        return world.top(floor(x), above, floor(z)) < 0 || above + world.top(floor(x), above, floor(z)) <= floor + 1e-3;
    }

    /**
     * Where to draw it between two ticks: x, y, z in blocks and yaw in degrees.
     * Also sets what its animation needs.
     */
    public double[] frame(float partial) {
        distance = lastWalked + (walked - lastWalked) * partial;
        speed = (walked - lastWalked) * 20;
        float facing = lastYaw + wrap(yaw - lastYaw) * partial;
        place[3] = (float) Math.toRadians(facing - 180);
        return new double[] {lastX + (x - lastX) * partial, lastY + (y - lastY) * partial, lastZ + (z - lastZ) * partial, facing};
    }

    public float speed() { return speed; }

    /** False until its first tick puts it beside its owner. */
    public boolean placed() { return placed; }

    /** The game's yaw for walking along (dx, dz). */
    static float heading(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    static float wrap(float degrees) {
        degrees %= 360;
        return degrees >= 180 ? degrees - 360 : degrees < -180 ? degrees + 360 : degrees;
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }
}
