package app.spectra.cosmetics.forge;

import app.spectra.cosmetics.fabric.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

@Mod(modid="spectra_cosmetics", name="Spectra Cosmetics", version="@VERSION@",
     acceptedMinecraftVersions="[@MINECRAFT@]", clientSideOnly=true, acceptableRemoteVersions="*")
public final class SpectraForge {
    @Mod.EventHandler public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) ForgeHooks.tick();
    }
    @SubscribeEvent public void render(RenderPlayerEvent.Pre event) {
        try {
            Object renderer;
            try { renderer = event.getClass().getMethod("getRenderer").invoke(event); }
            catch (NoSuchMethodException oldForge) { renderer = event.getClass().getField("renderer").get(event); }
            ForgeHooks.addLayer(renderer);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }
    @SubscribeEvent public void name(RenderLivingEvent.Specials.Post event) { ForgeHooks.badge(event); }
    @SubscribeEvent public void pets(RenderWorldLastEvent event) {
        float partialTick;
        try { partialTick = ((Number) event.getClass().getMethod("getPartialTicks").invoke(event)).floatValue(); }
        catch (ReflectiveOperationException oldForge) {
            try { partialTick = event.getClass().getField("partialTicks").getFloat(event); }
            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
        ForgeHooks.pets(partialTick);
    }
    @SubscribeEvent public void visibility(RenderLivingEvent.Pre event) { ForgeHooks.visibility(event); }
}
