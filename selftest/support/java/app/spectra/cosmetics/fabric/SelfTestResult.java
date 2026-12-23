package app.spectra.cosmetics.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Durable proof: some Forge console configurations suppress System.out. */
final class SelfTestResult {
    static void pass(Object game, int rendered) {
        JsonObject result = new JsonObject();
        result.addProperty("nonce", System.getProperty("spectra.cosmetics.selftest.nonce", "manual"));
        result.addProperty("rendered", rendered);
        result.addProperty("reload", true);
        result.addProperty("particleQuads", Cosmetics.particleQuads());
        if (Boolean.getBoolean("spectra.cosmetics.selftest.particles") && Cosmetics.particleQuads() == 0)
            throw new AssertionError("No actual particle quads were rendered");
        try {
            java.lang.reflect.Method check = TestPlatform.class.getDeclaredMethod("assertBadgeFont", Object.class);
            check.setAccessible(true);
            check.invoke(null, game);
            result.addProperty("badgeFont", true);
        } catch (NoSuchMethodException legacy) {
            // Legacy OpenGL badges use a texture quad, not the font manager.
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Badge resource test failed", failure);
        }
        try {
            Files.write(Platform.configDirectory(game).getParent().resolve("spectra-selftest-result.json"),
                new Gson().toJson(result).getBytes(StandardCharsets.UTF_8));
        } catch (IOException failure) { throw new RuntimeException("Could not save the rendering test proof", failure); }
        System.out.println("SPECTRA_SELFTEST_PASS rendered=" + rendered + " reload=PASS");
    }
}
