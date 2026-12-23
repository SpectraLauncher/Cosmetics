package app.spectra.cosmetics.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Tests the reported Wisp + particle-slot combination through live config reloads. */
final class ParticleSwitchTest {
    private static final JsonArray checks = new JsonArray();
    private static long stopped;
    static boolean enabled() { return Boolean.getBoolean("spectra.cosmetics.selftest.particleSwitch"); }
    static boolean tick(Object game, int tick) {
        switch (tick) {
            case 1: wear(game, "stardust_trail"); break;
            case 80: check(game, "stardust_trail", "switch-1-trail"); break;
            case 81: wear(game, "stardust_aura"); break;
            case 140: check(game, "stardust_aura", "switch-2-aura"); break;
            case 141: wear(game, null); break;
            case 180: stopped = Cosmetics.particleQuads(); break;
            case 200: check(game, null, "switch-3-none"); break;
            case 201: wear(game, "stardust_trail"); break;
            case 260: check(game, "stardust_trail", "switch-4-trail"); break;
            case 261: wear(game, "stardust_aura"); break;
            case 320: check(game, "stardust_aura", "switch-5-aura"); break;
            case 321: wear(game, null); break;
            case 360: stopped = Cosmetics.particleQuads(); break;
            case 400:
                check(game, null, "switch-6-none");
                JsonObject result = new JsonObject();
                result.addProperty("nonce", System.getProperty("spectra.cosmetics.selftest.nonce"));
                result.add("checks", checks);
                try { Files.write(Platform.configDirectory(game).getParent().resolve("particle-switch-proof.json"), result.toString().getBytes(StandardCharsets.UTF_8)); }
                catch (java.io.IOException error) { throw new RuntimeException(error); }
                SelfTestResult.pass(game, Cosmetics.renderCount());
                return true;
            default: break;
        }
        return false;
    }
    private static void wear(Object game, String effect) {
        JsonArray wear = new JsonArray(); wear.add(new com.google.gson.JsonPrimitive("wisp")); if (effect != null) wear.add(new com.google.gson.JsonPrimitive(effect));
        JsonObject config = new JsonObject(); config.add("wear", wear); config.addProperty("everyone", false);
        try { Files.write(Platform.configDirectory(game).resolve("spectra-cosmetics.json"), config.toString().getBytes(StandardCharsets.UTF_8)); }
        catch (java.io.IOException error) { throw new RuntimeException(error); }
    }
    private static void check(Object game, String effect, String screenshot) {
        boolean localFound = false;
        for (Object player : Platform.players(game)) if (Platform.isLocal(player)) {
            localFound = true;
            java.util.List<Worn.Item> items = Cosmetics.wornBy(player).items();
            int emitters = 0; boolean companion = false, selected = effect == null;
            for (Worn.Item item : items) {
                if (item.cosmetic().particles() != null) ++emitters;
                if (item.cosmetic().id().equals("wisp")) {
                    companion = true;
                    if (item.cosmetic().particles() != null) throw new AssertionError("Wisp adds an implicit trail");
                }
                if (item.cosmetic().id().equals(effect)) selected = true;
            }
            if (!companion || !selected || items.size() != (effect == null ? 1 : 2) || emitters != (effect == null ? 0 : 1))
                throw new AssertionError("Wrong outfit/emitter count after selecting " + effect + ": " + emitters);
            if (effect == null && Cosmetics.particleQuads() != stopped) throw new AssertionError("Particles kept drawing after None");
            JsonObject proof = new JsonObject(); proof.addProperty("effect", effect == null ? "none" : effect);
            proof.addProperty("emitters", emitters); proof.addProperty("wisp", true); proof.addProperty("particleQuads", Cosmetics.particleQuads());
            checks.add(proof);
        }
        if (!localFound) throw new AssertionError("Local player missing");
        try {
            for (java.lang.reflect.Method method : TestPlatform.class.getDeclaredMethods()) if (method.getName().equals("shot")) {
                method.setAccessible(true); method.invoke(null, game, screenshot); return;
            }
            throw new AssertionError("Screenshot adapter missing");
        } catch (ReflectiveOperationException error) { throw new RuntimeException(error); }
    }
}
