package app.spectra.cosmetics.core;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
    private static float molang(String source) {
        Molang.Context c = new Molang.Context();
        c.animTime = 0.5f;
        c.moveSpeed = 2;
        return Molang.compile(source).eval(c);
    }

    @Test
    void molang() {
        assertEquals(7, molang("1 + 2 * 3"));
        assertEquals(-3, molang("-(1 + 2)"));
        assertEquals(1, molang("math.sin(query.anim_time * 180)"), 1e-5);
        assertEquals(20, molang("Math.Sin(90) * 10 * Q.modified_move_speed"), 1e-4);
        assertEquals(5, molang("query.anim_time > 0.4 && 1 != 2 ? 5 : 6"));
        assertEquals(0, molang("!1"));
        assertEquals(3, molang("math.clamp(9, 1, 3);"));
        assertEquals(0, molang("1 / 0"));
        for (String bad : new String[] {"", "1 +", "query.nope", "math.boom(1)", "1 2", "(1"}) {
            assertThrows(IllegalArgumentException.class, () -> Molang.compile(bad), bad);
        }
    }

    private static float sample(String json, float time) {
        float[] out = new float[3];
        Keyframes.parse(JsonParser.parseString(json)).sample(time, new Molang.Context(), out);
        return out[0];
    }

    @Test
    void keyframes() {
        String line = "{\"0.0\": [0, 0, 0], \"1.0\": [10, 0, 0]}";
        assertEquals(0, sample(line, 0));
        assertEquals(2.5f, sample(line, 0.25f));
        assertEquals(10, sample(line, 5));
        assertEquals(4, sample("[4, 0, 0]", 3));
        assertEquals(2, sample("2", 3));
        String cut = "{\"0.0\": [0,0,0], \"1.0\": {\"pre\": [10,0,0], \"post\": [50,0,0]}, \"2.0\": [50,0,0]}";
        assertEquals(9.9f, sample(cut, 0.99f), 1e-4);
        assertEquals(50, sample(cut, 1));
        String smooth = "{\"0.0\": [0,0,0], \"1.0\": {\"post\": [10,0,0], \"lerp_mode\": \"catmullrom\"}, \"2.0\": [0,0,0]}";
        assertEquals(10, sample(smooth, 1), 1e-5);
        assertTrue(sample(smooth, 0.5f) > 5);
    }

    private static Model model(String bones) {
        return Model.parse(JsonParser.parseString("{\"minecraft:geometry\": [{\"description\": {\"texture_width\": 64, \"texture_height\": 64}, \"bones\": ["
                + bones + "]}]}").getAsJsonObject());
    }

    private static Animation.Set animations(String json) {
        var o = JsonParser.parseString(json).getAsJsonObject();
        return Animation.parse(o, o.getAsJsonArray("triggers"));
    }

    @Test
    void readsWhatBlockbenchWrites() {
        // Per-face UV with a turned face, a group it exports for reference, and no triggers at all.
        Model m = model("{\"name\": \"body\", \"pivot\": [0, 24, 0]},"
                + "{\"name\": \"ref_body\", \"parent\": \"body\", \"pivot\": [0, 24, 0], \"cubes\": [{\"origin\": [-4, 12, -2], \"size\": [8, 12, 4], \"uv\": [0, 0]}]},"
                + "{\"name\": \"pack\", \"parent\": \"body\", \"pivot\": [0, 18, 2], \"cubes\": [{\"origin\": [-3, 14, 2], \"size\": [6, 8, 3], \"uv\": {"
                + "\"south\": {\"uv\": [0, 0], \"uv_size\": [6, 8], \"uv_rotation\": 90}}}]}");
        assertEquals(1, m.quadCount());
        List<float[]> uv = new ArrayList<>();
        m.draw(new Pose(), new Animator(m, Animation.Set.EMPTY, 0).bones(), (x, y, z, u, v, nx, ny, nz) -> uv.add(new float[] {x * 16, y * 16, u * 64, v * 64}));
        // Seen from behind, the player's left (+x) is on the right... of the south face's first corner; a quarter turn moves the texture's corners round by one.
        assertArrayEquals(new float[] {-3, 2, 0, 0}, uv.get(0), 1e-4f);
        assertArrayEquals(new float[] {3, 2, 0, 8}, uv.get(1), 1e-4f);

        Animation.Set set = animations("{\"animations\": {"
                + "\"animation.pack.idle\": {\"loop\": true, \"animation_length\": 1, \"bones\": {\"pack\": {"
                + "\"rotation\": {\"0.0\": [0, 0, 0], \"0.5\": {\"pre\": [0, 0, 0], \"post\": [0, 30, 0]}, \"1.0\": {\"post\": [\"math.sin(query.anim_time*90)\", 0, 0], \"lerp_mode\": \"catmullrom\"}},"
                + "\"scale\": 1.2}}},"
                + "\"animation.pack.jump\": {\"loop\": \"hold_on_last_frame\", \"animation_length\": 0.5}}}");
        Animator a = new Animator(m, set, 0);
        at(a, 0.25f);
        assertEquals("animation.pack.idle", a.playing());
        assertEquals(1.2f, a.bones()[m.bone("pack").index * 9 + 6], 1e-4);
        a.fire(Animation.Event.JUMP, 0, 0.25f);
        assertEquals("animation.pack.jump", a.playing());
    }

    /** x, y, z of every vertex in blocks. */
    private static List<float[]> draw(Model model, Pose pose, float[] bones) {
        List<float[]> out = new ArrayList<>();
        model.draw(pose, bones, (x, y, z, u, v, nx, ny, nz) -> out.add(new float[] {x * 16, y * 16, z * 16, nx, ny, nz}));
        return out;
    }

    private static float[] min(List<float[]> vertices) {
        float[] m = {1e9f, 1e9f, 1e9f};
        for (float[] v : vertices) for (int i = 0; i < 3; i++) m[i] = Math.min(m[i], v[i]);
        return m;
    }

    private static final String HAT = "{\"name\": \"head\", \"pivot\": [0, 24, 0]},"
            + "{\"name\": \"hat\", \"parent\": \"head\", \"pivot\": [0, 32, 0], \"cubes\": [{\"origin\": [-4, 32, -4], \"size\": [8, 4, 8], \"uv\": [0, 0]}]}";

    @Test
    void sitsOnTheHeadAndFollowsIt() {
        Model model = model(HAT);
        Animator still = new Animator(model, Animation.Set.EMPTY, 0);
        Pose pose = new Pose();
        List<float[]> vertices = draw(model, pose, still.bones());
        assertEquals(24, vertices.size());
        // The top of a head is 8 pixels above the neck, and up is negative here.
        assertArrayEquals(new float[] {-4, -12, -4}, min(vertices), 1e-4f);

        // A nod of 90 degrees brings what was above the head in front of it (the game's way: x turns y into z).
        pose.set(Part.HEAD, 0, 4.2f, 0, (float) Math.PI / 2, 0, 0);
        float[] nodded = min(draw(model, pose, still.bones()));
        assertEquals(-12, nodded[2], 1e-3);
        assertEquals(0.2f, nodded[1], 1e-3);
    }

    @Test
    void normalsPointOutwards() {
        Model model = model(HAT);
        for (float[] v : draw(model, new Pose(), new Animator(model, Animation.Set.EMPTY, 0).bones())) {
            float fromCentre = v[0] * v[3] + (v[1] + 10) * v[4] + v[2] * v[5];
            assertTrue(fromCentre > 0);
        }
    }

    private static final String MOVES = "{\"animations\": {"
            + "\"idle\": {\"loop\": true, \"animation_length\": 2, \"bones\": {\"hat\": {\"position\": {\"0.0\": [0,0,0], \"1.0\": [0,4,0], \"2.0\": [0,0,0]}}}},"
            + "\"hop\": {\"animation_length\": 0.5, \"bones\": {\"hat\": {\"position\": [0, 10, 0]}}}},"
            + "\"triggers\": [{\"on\": \"idle\", \"animation\": \"idle\"}, {\"on\": \"jump\", \"animation\": \"hop\", \"priority\": 5}]}";

    private static void at(Animator a, float now) {
        a.update(now, (long) (now * 20), now, 0, 0);
    }

    @Test
    void playsIdleThenTheTriggeredOneAndReturns() {
        Model model = model(HAT);
        Animator a = new Animator(model, animations(MOVES), 0);
        int y = model.bone("hat").index * 9 + 1;
        at(a, 0);
        assertEquals("idle", a.playing());
        at(a, 0.5f);
        assertEquals(2, a.bones()[y], 1e-4);
        at(a, 2.5f);
        assertEquals(2, a.bones()[y], 1e-4, "loops");

        a.fire(Animation.Event.JUMP, 50, 2.5f);
        at(a, 2.5f);
        assertEquals("hop", a.playing());
        assertEquals(2, a.bones()[y], 1e-4, "starts from where it was");
        at(a, 2.5f + Animator.BLEND);
        assertEquals(10, a.bones()[y], 1e-4);
        at(a, 3.1f);
        assertEquals("idle", a.playing());
        assertEquals(10, a.bones()[y], 1e-4, "eases back, no cut");
        at(a, 3.1f + Animator.BLEND);
        assertEquals(0.6f, a.bones()[y], 1e-3);
    }

    @Test
    void lowerPriorityWaits() {
        Animator a = new Animator(model(HAT), animations(MOVES), 0);
        at(a, 0);
        a.fire(Animation.Event.JUMP, 0, 0);
        a.fire(Animation.Event.IDLE, 0, 0);
        assertEquals("hop", a.playing());
    }

    @Test
    void chanceIsTheSameOnEveryScreenAndAboutRight() {
        String json = MOVES.replace("{\"on\": \"jump\", \"animation\": \"hop\", \"priority\": 5}",
                "{\"on\": \"tick\", \"animation\": \"hop\", \"priority\": 5, \"chance\": 0.1}");
        int hits = 0;
        for (long tick = 0; tick < 4000; tick++) {
            Animator one = new Animator(model(HAT), animations(json), 42), two = new Animator(model(HAT), animations(json), 42);
            one.fire(Animation.Event.TICK, tick, 0);
            two.fire(Animation.Event.TICK, tick, 0);
            assertEquals(one.playing(), two.playing());
            if (one.playing() != null) hits++;
        }
        assertEquals(400, hits, 80);
    }

    @Test
    void badFilesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> model("{\"name\": \"a\", \"parent\": \"b\"}, {\"name\": \"b\", \"parent\": \"a\"}"));
        assertThrows(IllegalArgumentException.class, () -> model("{\"name\": \"a\"}, {\"name\": \"a\"}"));
        assertThrows(IllegalArgumentException.class, () -> animations(MOVES.replace("\"hop\", \"priority\"", "\"gone\", \"priority\"")));
        StringBuilder cubes = new StringBuilder();
        for (int i = 0; i < 401; i++) cubes.append(i == 0 ? "" : ",").append("{\"origin\": [0,0,0], \"size\": [1,1,1], \"uv\": [0,0]}");
        assertThrows(IllegalArgumentException.class, () -> model("{\"name\": \"a\", \"cubes\": [" + cubes + "]}"));
    }
}
