package app.spectra.cosmetics.core;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FollowerTest {
    private static final float[] SPOT = {-12, 5};

    /** Grass up to y 64 everywhere, plus whatever a test puts on it. */
    private static final class Flat implements Follower.World {
        final Map<String, Double> blocks = new HashMap<>();
        Flat put(int x, int y, int z, double top) { blocks.put(x + "," + y + "," + z, top); return this; }
        @Override public double top(int x, int y, int z) {
            Double top = blocks.get(x + "," + y + "," + z);
            return top != null ? top : y < 64 ? 1 : -1;
        }
    }

    private static Follower run(Follower f, Follower.World world, double px, double py, double pz, int ticks) {
        for (int i = 0; i < ticks; i++) f.tick(world, px, py, pz, 0, SPOT);
        return f;
    }

    @Test
    void appearsBesideItsOwnerOnTheGround() {
        Follower f = run(new Follower(), new Flat(), .5, 64, .5, 1);
        assertEquals(64, f.y, 1e-9);
        assertTrue(f.grounded);
        assertEquals(.5 - 12 * Follower.SCALE / 16, f.x, 1e-6);
        assertEquals(.5 - 5 * Follower.SCALE / 16, f.z, 1e-6);
    }

    @Test
    void walksAfterItsOwnerAndStopsNearThem() {
        Flat world = new Flat();
        Follower f = run(new Follower(), world, .5, 64, .5, 1);
        run(f, world, .5, 64, 8.5, 100);
        double gap = Math.hypot(.5 - f.x, 8.5 - f.z);
        assertTrue(gap < Follower.FAR && gap > 1, "gap " + gap);
        assertFalse(f.following);
        assertTrue(f.walked > 16 * 4, "walked " + f.walked);
        // Standing, it looks at its owner.
        assertEquals(Follower.heading(.5 - f.x, 8.5 - f.z), f.yaw, 1);
    }

    @Test
    void jumpsOntoABlockInTheWay() {
        Flat world = new Flat();
        for (int x = -3; x <= 3; x++) for (int z = 3; z <= 20; z++) world.put(x, 64, z, 1);
        Follower f = run(new Follower(), world, .5, 64, .5, 1);
        run(f, world, .5, 65, 12.5, 120);
        assertEquals(65, f.y, 1e-9);
        assertTrue(f.z > 3, "climbed onto the block: " + f.z);
    }

    @Test
    void comesBackWhenAWallStopsIt() {
        Flat world = new Flat();
        for (int x = -5; x <= 5; x++) for (int y = 64; y <= 66; y++) world.put(x, y, 2, 1);
        Follower f = run(new Follower(), world, .5, 64, .5, 1);
        run(f, world, .5, 64, 7.5, 80);
        assertTrue(f.z > 3, "past the wall: " + f.z);
        assertEquals(64, f.y, 1e-9);
    }

    @Test
    void fallsOffALedge() {
        Flat world = new Flat();
        for (int x = -5; x <= 5; x++) for (int z = 2; z <= 20; z++) for (int y = 61; y <= 63; y++) world.put(x, y, z, -1);
        Follower f = run(new Follower(), world, .5, 64, .5, 1);
        run(f, world, .5, 61, 8.5, 100);
        assertEquals(61, f.y, 1e-9);
        assertTrue(f.grounded);
    }

    @Test
    void walksWhileMovingAndIdlesWhenStill() {
        Model model = Model.parse(JsonParser.parseString("{\"minecraft:geometry\":[{\"description\":{\"texture_width\":16,\"texture_height\":16},"
                + "\"bones\":[{\"name\":\"pet\",\"pivot\":[-12,0,5]},{\"name\":\"leg\",\"parent\":\"pet\",\"pivot\":[-12,2,5],"
                + "\"cubes\":[{\"origin\":[-13,0,4],\"size\":[2,2,2],\"uv\":[0,0]}]}]}]}").getAsJsonObject());
        Animation.Set set = Animation.parse(JsonParser.parseString("{\"animations\":{"
                + "\"animation.x.idle\":{\"loop\":true,\"animation_length\":1,\"bones\":{\"leg\":{\"rotation\":[0,0,0]}}},"
                + "\"animation.x.walk\":{\"loop\":true,\"animation_length\":1,\"bones\":{\"leg\":{\"rotation\":[\"math.sin(query.anim_time * 360) * 30\",0,0]}}}}}").getAsJsonObject(), null);
        Animator a = new Animator(model, set, 0);
        Flat world = new Flat();
        Follower f = run(new Follower(), world, .5, 64, .5, 1);
        int leg = model.bone("leg").index * 9 + 3, root = model.bone("pet").index * 9;

        f.frame(0);
        a.update(0, 0, 0, 0, 0, f);
        assertEquals(0, a.bones()[leg], 1e-4f);
        // Its spot is moved under the point it is drawn at.
        assertEquals(12, a.bones()[root], 1e-4f);
        assertEquals(-5, a.bones()[root + 2], 1e-4f);

        float t = 0;
        for (int i = 1; i <= 10; i++) {
            run(f, world, .5, 64, 8.5, 1);
            t = i * .05f;
            f.frame(1);
            a.update(t, 0, t, 0, 0, f);
        }
        assertTrue(f.speed() > .5f);
        assertEquals((float) Math.toRadians(Math.sin(Math.toRadians(f.distance / 8 * 360)) * 30), a.bones()[leg], 1e-3f);

        for (int i = 11; i <= 120; i++) {
            run(f, world, .5, 64, 8.5, 1);
            t = i * .05f;
            f.frame(1);
            a.update(t, 0, t, 0, 0, f);
        }
        assertEquals(0, a.bones()[leg], 1e-4f);
    }
}
