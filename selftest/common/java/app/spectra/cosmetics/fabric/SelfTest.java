package app.spectra.cosmetics.fabric;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.InteractionHand;

/**
 * Development only (gradlew runClient -Pselftest): makes a flat world, looks at
 * the player from a few sides while they do things, saves screenshots, quits.
 * Not part of the jar.
 */
public final class SelfTest {
    private static int ticks = -1;
    private static boolean started;
    private static byte[] previousConfig;
    private static int stoppedCount;

    private SelfTest() {}

    public static void tick(Object instance) {
        if (Boolean.getBoolean("spectra.cosmetics.selftest.multiplayer")) {
            try {
                Class.forName("app.spectra.cosmetics.fabric.SelfTestMultiplayer")
                    .getMethod("tick", Object.class).invoke(null, instance);
            } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
            return;
        }
        Minecraft game = (Minecraft) instance;
        if (!started && !TestPlatform.ready(game)) return;
        if (!started && TestPlatform.screen(game) != null && !(TestPlatform.screen(game) instanceof TitleScreen)) {
            TestPlatform.showTitle(game);
            return;
        }
        if (!started && TestPlatform.screen(game) instanceof TitleScreen) {
            started = true;
            TestPlatform.hideGui(game);
            game.options.pauseOnLostFocus = false;
            TestPlatform.createWorld(game);
            return;
        }
        if (game.player == null || game.level == null || TestPlatform.screen(game) != null) return;
        var p = game.player;
        if (ParticleSwitchTest.enabled()) {
            if (ticks == -1) { TestPlatform.command(game, "time set 1000"); game.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
            if (ParticleSwitchTest.tick(game, ++ticks)) game.stop();
            return;
        }
        switch (++ticks) {
            case 1 -> {
                TestPlatform.command(game, "time set 1000");
                game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 80 -> shot(game, "1-back");
            case 84 -> shot(game, "2-back-later");
            case 90 -> game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 100 -> shot(game, "3-front");
            case 101 -> p.setXRot(35);
            case 110 -> shot(game, "4-looking-down");
            case 111 -> {
                p.setXRot(0);
                game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                game.options.keyShift.setDown(true);
            }
            case 125 -> shot(game, "5-sneaking");
            case 126 -> game.options.keyShift.setDown(false);
            case 135 -> game.options.keyUp.setDown(true);
            case 160 -> shot(game, "6-walking");
            case 162 -> game.options.keyJump.setDown(true);
            case 164 -> game.options.keyJump.setDown(false);
            case 167 -> shot(game, "7-jumping");
            case 180 -> game.options.keyUp.setDown(false);
            // A pet walks after its owner and can be seen in first person.
            case 181 -> {
                game.options.setCameraType(CameraType.FIRST_PERSON);
                p.setYRot(p.getYRot() + 180);
                p.setXRot(30);
            }
            case 195 -> shot(game, "7b-first-person-back");
            case 196 -> {
                p.setXRot(0);
                p.setYRot(p.getYRot() - 180);
                game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 200 -> {
                p.setYRot(p.getYRot() + 60);
                p.setYBodyRot(p.getYRot());
                swing(p);
            }
            case 203 -> shot(game, "8-swing");
            // A cape turns into the elytra.
            case 204 -> p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ELYTRA));
            case 207 -> shot(game, "8b-elytra");
            case 208 -> p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.item.ItemStack.EMPTY);
            case 210 -> TestPlatform.command(game, "time set 18000");
            case 240 -> shot(game, "9-night");
            case 250 -> {
                if (Cosmetics.renderCount() == 0) throw new AssertionError("No cosmetic geometry rendered");
                try {
                    java.nio.file.Path config=Platform.configDirectory(game).resolve("spectra-cosmetics.json");
                    previousConfig=java.nio.file.Files.readAllBytes(config);
                    java.nio.file.Files.write(config,"{\"wear\":[],\"everyone\":false}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                } catch (java.io.IOException e) { throw new RuntimeException(e); }
            }
            case 280 -> stoppedCount=Cosmetics.renderCount();
            case 300 -> {
                if (Cosmetics.renderCount()!=stoppedCount) throw new AssertionError("Unequipped cosmetics kept rendering");
                try { java.nio.file.Files.write(Platform.configDirectory(game).resolve("spectra-cosmetics.json"),previousConfig); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
            }
            case 340 -> {
                if (Cosmetics.renderCount()<=stoppedCount) throw new AssertionError("Re-equipped cosmetics did not render");
                SelfTestResult.pass(game, Cosmetics.renderCount());
                game.stop();
            }
            default -> {}
        }
    }

    /** 26.3 swings with an animation: the default one, found by reflection so older games still compile. */
    private static void swing(Object player) {
        try {
            for (java.lang.reflect.Method method : player.getClass().getMethods()) {
                if (!method.getName().equals("swing")) continue;
                Class<?>[] types = method.getParameterTypes();
                if (types.length == 1 && types[0] == InteractionHand.class) { method.invoke(player, InteractionHand.MAIN_HAND); return; }
                if (types.length == 3 && types[0] == InteractionHand.class && types[2] == boolean.class) {
                    method.invoke(player, InteractionHand.MAIN_HAND, types[1].getField("DEFAULT").get(null), false);
                    return;
                }
            }
            throw new NoSuchMethodException("swing");
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void shot(Minecraft game, String name) {
        TestPlatform.shot(game, name);
    }
}
