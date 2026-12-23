package app.spectra.cosmetics.fabric;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.util.ScreenshotUtils;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.LevelGeneratorType;
final class TestPlatform {
    static boolean ready(Object raw) { return ((MinecraftClient)raw).currentScreen instanceof TitleScreen; }
    static void prepare(Object raw) { MinecraftClient g=(MinecraftClient)raw; g.options.hudHidden=true; g.options.pauseOnLostFocus=false; g.options.viewDistance=4; }
    static void createWorld(Object raw) {
        MinecraftClient g=(MinecraftClient)raw;
        g.startIntegratedServer("spectra-selftest-"+System.currentTimeMillis(),"Spectra test",
                new LevelInfo(1L,net.minecraft.world.GameMode.CREATIVE,false,false,LevelGeneratorType.FLAT).enableCommands());
    }
    static boolean inWorld(Object raw) { MinecraftClient g=(MinecraftClient)raw; return g.player!=null && g.world!=null && g.currentScreen==null; }
    static void command(Object raw,String command) { ((MinecraftClient)raw).player.sendChatMessage("/"+command); }
    static void view(Object raw,int view) { ((MinecraftClient)raw).options.perspective=view; }
    static void key(Object raw,String name,boolean pressed) {
        MinecraftClient g=(MinecraftClient)raw;
        KeyBinding key=name.equals("jump")?g.options.jumpKey:name.equals("sneak")?g.options.sneakKey:g.options.forwardKey;
        KeyBinding.setKeyPressed(key.getCode(),pressed);
    }
    static void look(Object raw,float pitch,float yaw) { MinecraftClient g=(MinecraftClient)raw;g.player.pitch=pitch;g.player.yaw+=yaw;g.player.bodyYaw=g.player.yaw; }
    static void swing(Object raw) { ((MinecraftClient)raw).player.swingHand(net.minecraft.util.Hand.MAIN_HAND); }
    static void shot(Object raw,String name) { MinecraftClient g=(MinecraftClient)raw;ScreenshotUtils.method_12154(g.runDirectory,name+".png",g.width,g.height,g.getFramebuffer()); }
    static void stop(Object raw) { ((MinecraftClient)raw).scheduleStop(); }
}
