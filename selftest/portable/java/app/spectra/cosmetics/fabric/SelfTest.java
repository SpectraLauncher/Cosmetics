package app.spectra.cosmetics.fabric;
/** Java-8 smoke driver; all game APIs live in TestPlatform. */
public final class SelfTest {
    private static int ticks=-1, startup;
    private static boolean started;
    private static byte[] previousConfig;
    private static int stoppedCount;
    public static void tick(Object game) {
        if (Boolean.getBoolean("spectra.cosmetics.selftest.multiplayer")) {
            try { Class.forName("app.spectra.cosmetics.fabric.SelfTestMultiplayer").getMethod("tick", Object.class).invoke(null, game); }
            catch (ReflectiveOperationException error) { throw new RuntimeException(error); }
            return;
        }
        if (!started) {
            if (++startup < 60 || !TestPlatform.ready(game)) return;
            started=true; TestPlatform.prepare(game); TestPlatform.createWorld(game); return;
        }
        if (!TestPlatform.inWorld(game)) return;
        if (ParticleSwitchTest.enabled()) {
            if (ticks == -1) { TestPlatform.command(game, "time set 1000"); TestPlatform.view(game, 2); }
            if (ParticleSwitchTest.tick(game, ++ticks)) TestPlatform.stop(game);
            return;
        }
        switch (++ticks) {
            case 1: TestPlatform.command(game,"time set 1000"); TestPlatform.command(game,"gamerule doDaylightCycle false"); TestPlatform.command(game,"weather clear"); TestPlatform.view(game,1); break;
            case 80: TestPlatform.shot(game,"1-back"); break;
            case 84: TestPlatform.shot(game,"2-back-later"); break;
            case 90: TestPlatform.view(game,2); break;
            case 100: TestPlatform.shot(game,"3-front"); break;
            case 101: TestPlatform.look(game,35,0); break;
            case 110: TestPlatform.shot(game,"4-looking-down"); break;
            case 111: TestPlatform.look(game,0,0); TestPlatform.view(game,1); TestPlatform.key(game,"sneak",true); break;
            case 125: TestPlatform.shot(game,"5-sneaking"); break;
            case 126: TestPlatform.key(game,"sneak",false); break;
            case 135: TestPlatform.key(game,"forward",true); break;
            case 160: TestPlatform.shot(game,"6-walking"); break;
            case 162: TestPlatform.key(game,"jump",true); break;
            case 164: TestPlatform.key(game,"jump",false); break;
            case 167: TestPlatform.shot(game,"7-jumping"); break;
            case 180: TestPlatform.key(game,"forward",false); break;
            case 200: TestPlatform.look(game,0,60); TestPlatform.swing(game); break;
            case 203: TestPlatform.shot(game,"8-swing"); break;
            case 210: TestPlatform.command(game,"time set 18000"); break;
            case 240: TestPlatform.shot(game,"9-night"); break;
            case 250:
                if (Cosmetics.renderCount() == 0) throw new AssertionError("No cosmetic geometry rendered");
                try {
                    java.nio.file.Path config=Platform.configDirectory(game).resolve("spectra-cosmetics.json");
                    previousConfig=java.nio.file.Files.readAllBytes(config);
                    java.nio.file.Files.write(config,"{\"wear\":[],\"everyone\":false}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                } catch (java.io.IOException e) { throw new RuntimeException(e); }
                break;
            case 280: stoppedCount=Cosmetics.renderCount(); break;
            case 300:
                if (Cosmetics.renderCount()!=stoppedCount) throw new AssertionError("Unequipped cosmetics kept rendering");
                try { java.nio.file.Files.write(Platform.configDirectory(game).resolve("spectra-cosmetics.json"),previousConfig); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
                break;
            case 340:
                if (Cosmetics.renderCount()<=stoppedCount) throw new AssertionError("Re-equipped cosmetics did not render");
                SelfTestResult.pass(game, Cosmetics.renderCount());
                TestPlatform.stop(game); break;
            default: break;
        }
    }
}
