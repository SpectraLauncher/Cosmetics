package app.spectra.cosmetics.fabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.Screenshot;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
final class TestPlatform {
    static boolean ready(Object raw) { Minecraft g=(Minecraft)raw; return g.screen instanceof TitleScreen && g.getOverlay()==null; }
    static void prepare(Object raw) { Minecraft g=(Minecraft)raw;g.options.hideGui=true;g.options.pauseOnLostFocus=false;g.options.renderDistance=4; }
    static void createWorld(Object raw) {
        Minecraft g=(Minecraft)raw;
        RegistryAccess.RegistryHolder registries=RegistryAccess.builtin();
        net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes=registries.registryOrThrow(Registry.BIOME_REGISTRY);
        net.minecraft.core.Registry<DimensionType> dimensions=registries.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY);
        net.minecraft.core.Registry<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> noise=registries.registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY);
        WorldGenSettings settings=new WorldGenSettings(1,false,false,WorldGenSettings.withOverworld(dimensions,
            DimensionType.defaultDimensions(dimensions,biomes,noise,1),new FlatLevelSource(FlatLevelGeneratorSettings.getDefault(biomes))));
        g.createLevel("spectra-selftest-"+System.currentTimeMillis(),new LevelSettings("Spectra test",GameType.CREATIVE,false,
            Difficulty.PEACEFUL,true,new GameRules(),DataPackConfig.DEFAULT),registries,settings);
    }
    static boolean inWorld(Object raw) { Minecraft g=(Minecraft)raw;return g.player!=null&&g.level!=null&&g.screen==null; }
    static void command(Object raw,String command) { ((Minecraft)raw).player.chat("/"+command); }
    static void view(Object raw,int view) { ((Minecraft)raw).options.setCameraType(view==1?CameraType.THIRD_PERSON_BACK:CameraType.THIRD_PERSON_FRONT); }
    static void key(Object raw,String name,boolean pressed) { Minecraft g=(Minecraft)raw;KeyMapping key=name.equals("jump")?g.options.keyJump:name.equals("sneak")?g.options.keyShift:g.options.keyUp;key.setDown(pressed); }
    static void look(Object raw,float pitch,float yaw) { Minecraft g=(Minecraft)raw;g.player.setXRot(pitch);g.player.setYRot(g.player.getYRot()+yaw);g.player.yBodyRot=g.player.getYRot(); }
    static void swing(Object raw) { ((Minecraft)raw).player.swing(InteractionHand.MAIN_HAND); }
    static void shot(Object raw,String name) { Minecraft g=(Minecraft)raw;Screenshot.grab(g.gameDirectory,name+".png",g.getWindow().getWidth(),g.getWindow().getHeight(),g.getMainRenderTarget(),message->{}); }
    static void stop(Object raw) { ((Minecraft)raw).stop(); }

    static void assertBadgeFont(Object raw) {
        Minecraft game = (Minecraft) raw;
        net.minecraft.network.chat.Component name = game.player.getDisplayName();
        int extra = game.font.width((net.minecraft.network.chat.Component) Platform.badgeName(name)) - game.font.width(name);
        int missing = game.font.width("\ue000 ");
        if (extra <= missing) throw new AssertionError("Badge font missing: " + extra + " <= " + missing);
    }
}
