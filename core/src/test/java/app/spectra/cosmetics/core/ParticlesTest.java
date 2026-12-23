package app.spectra.cosmetics.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticlesTest {
    private JsonObject sample() throws Exception {
        return JsonParser.parseString(Files.readString(Path.of("../template/particles/wisp/particle.json"))).getAsJsonObject();
    }
    private List<Float> vertices(Particles.Frame frame) {
        List<Float> values = new ArrayList<>();
        frame.draw((x, y, z, u, v, color) -> { values.add(x); values.add(y); values.add(z); values.add(u); values.add(v); });
        return values;
    }
    private final float[] basis = Particles.billboard(0, 0, 0);

    @Test void snowstormSampleEmitsAtGameTickRateAndExpires() throws Exception {
        var emitter = Particles.parse(sample()).emitter(123);
        for (int i = 0; i < 20; i++) emitter.tick(true);
        assertTrue(emitter.count() >= 20 && emitter.count() <= 24);
        var frame = emitter.frame(0.5f, basis);
        assertEquals(emitter.count() * 4 * 5, vertices(frame).size());
        for (float value : vertices(frame)) assertTrue(Float.isFinite(value));
        emitter.tick(false);
        assertEquals(0, emitter.count());
    }

    @Test void deferredFrameOwnsItsPositionsAndHiddenPlayersLeaveNoParticles() throws Exception {
        var emitter = Particles.parse(sample()).emitter(4);
        for (int i = 0; i < 20; i++) emitter.tick(true);
        var frame = emitter.frame(0.75f, basis); var before = vertices(frame);
        for (int i = 0; i < 200; i++) emitter.tick(true);
        assertEquals(before, vertices(frame));
        emitter.tick(false); assertEquals(0, emitter.frame(1, basis).count());
        assertFalse(before.isEmpty());
    }

    @Test void ownerSeedsAreReproducibleAndIndependent() throws Exception {
        var definition = Particles.parse(sample());
        var a = definition.emitter(31); var b = definition.emitter(31); var other = definition.emitter(44);
        for (int i = 0; i < 35; i++) { a.tick(true); b.tick(true); other.tick(true); }
        assertEquals(vertices(a.frame(0.5f, basis)), vertices(b.frame(0.5f, basis)));
        assertNotEquals(vertices(a.frame(0.5f, basis)), vertices(other.frame(0.5f, basis)));
    }

    @Test void instantOnceCapsCostAndStopsAfterExpiration() throws Exception {
        var file = sample(); var c = file.getAsJsonObject("particle_effect").getAsJsonObject("components");
        c.remove("minecraft:emitter_rate_steady"); c.remove("minecraft:emitter_lifetime_looping");
        var instant = new JsonObject(); instant.addProperty("num_particles", 100_000); c.add("minecraft:emitter_rate_instant", instant);
        var once = new JsonObject(); once.addProperty("active_time", 0.1); c.add("minecraft:emitter_lifetime_once", once);
        var emitter = Particles.parse(file).emitter(8); emitter.tick(true);
        assertEquals(64, emitter.count());
        for (int i = 0; i < 240; i++) emitter.tick(true);
        assertEquals(0, emitter.count());
    }

    @Test void unsupportedSnowstormFeaturesFailWithAnActionableMessage() throws Exception {
        var file = sample(); var c = file.getAsJsonObject("particle_effect").getAsJsonObject("components");
        c.add("minecraft:particle_motion_collision", new JsonObject());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> Particles.parse(file)).getMessage().contains("particle_motion_collision"));
        c.remove("minecraft:particle_motion_collision");
        c.getAsJsonObject("minecraft:emitter_local_space").addProperty("position", false);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> Particles.parse(file)).getMessage().contains("local_space"));
    }

    @Test void billboardAxesStayOrthogonalWhenCameraAndWearerRotate() {
        for (float yaw : new float[]{0, 40, 90, 180}) for (float pitch : new float[]{-70, 0, 45, 80}) {
            float[] b = Particles.billboard(117, yaw, pitch);
            assertEquals(1, b[0]*b[0]+b[1]*b[1]+b[2]*b[2], 0.00001);
            assertEquals(1, b[3]*b[3]+b[4]*b[4]+b[5]*b[5], 0.00001);
            assertEquals(0, b[0]*b[3]+b[1]*b[4]+b[2]*b[5], 0.00001);
        }
        assertEquals(180, Particles.yaw(179, -179, 0.5f));
    }

    @Test void particleVariablesAndRandomExpressionsAreAvailable() {
        var context = new Molang.Context(); context.particleAge = 0.5f; context.particleLifetime = 2;
        context.particleRandom[0] = 0.3f;
        assertEquals(0.25f, Molang.compile("v.particle_age / variable.particle_lifetime").eval(context));
        assertEquals(0.3f, Molang.compile("variable.particle_random_1").eval(context));
        for (int i = 0; i < 50; i++) { float n = Molang.compile("math.random(2, 4)").eval(context); assertTrue(n >= 2 && n <= 4); }
    }

    @Test void worldTrailStaysAtItsBirthPositionWhenWearerMovesAndTurns() throws Exception {
        var file = sample(); var c = file.getAsJsonObject("particle_effect").getAsJsonObject("components");
        c.remove("minecraft:emitter_local_space");
        c.remove("minecraft:emitter_rate_steady"); c.remove("minecraft:emitter_lifetime_looping");
        var instant = new JsonObject(); instant.addProperty("num_particles", 1); c.add("minecraft:emitter_rate_instant", instant);
        c.add("minecraft:emitter_lifetime_once", new JsonObject());
        c.remove("minecraft:emitter_shape_sphere"); var point = new JsonObject();
        point.add("offset", JsonParser.parseString("[0,1,0]")); c.add("minecraft:emitter_shape_point", point);
        c.addProperty("minecraft:particle_initial_speed", 0); c.remove("minecraft:particle_motion_dynamic");
        var emitter = Particles.parse(file).emitter(1);
        // Double world anchors preserve sub-block precision near the world edge.
        emitter.tick(true, new double[]{30_000_000.125, 64, 30_000_000.25, 0});
        var zero = vertices(emitter.frame(1, basis, new double[]{30_000_000.125,64,30_000_000.25,0}));
        var moved = vertices(emitter.frame(1, basis, new double[]{30_000_003.125,64,30_000_000.25,0}));
        assertEquals(-3, center(moved, 0) - center(zero, 0), 0.00001);
        emitter.tick(true, new double[]{30_000_003.125,64,30_000_000.25,0});
        assertEquals(-3, center(vertices(emitter.frame(1, basis, new double[]{30_000_003.125,64,30_000_000.25,0})), 0), 0.00001);
        var turned = vertices(emitter.frame(1, basis, new double[]{30_000_003.125,64,30_000_000.25,90}));
        assertEquals(-3, center(turned, 2), 0.00001);
        assertEquals(0, center(turned, 0), 0.00001);
        emitter.tick(true, new double[]{30_000_100,64,30_000_000,90});
        assertEquals(0, emitter.count(), "teleports clear old effects");
    }

    private float center(List<Float> vertices, int axis) {
        float sum=0; for(int i=0;i<4;i++) sum+=vertices.get(i*5+axis); return sum/4;
    }
}
