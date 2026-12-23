package app.spectra.cosmetics.fabric;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/** Forge 1.8/1.12 have native events but do not include Mixin. */
public final class ForgeHooks {
    private static final Map<Object, Boolean> ATTACHED = new WeakHashMap<>();
    public static void tick() {
        Cosmetics.tick(MinecraftClient.getInstance());
        try { capes(); } catch (ReflectiveOperationException | RuntimeException failure) { Cosmetics.fail("showing capes", failure); }
    }

    /** What a player's own cape was before a Spectra cape stood in for it. */
    private static final Map<Object, Object> OWN_CAPE = new WeakHashMap<>();
    private static Method listEntry;

    /**
     * Without Mixin, a Spectra cape is put in the player's skin textures, where the game
     * finds their cape: it sways and becomes the elytra like their own. 1.12 keeps them in
     * a map, 1.8 in fields (skin, then cape). Found by type, as Forge renames them.
     */
    private static void capes() throws ReflectiveOperationException {
        MinecraftClient game = MinecraftClient.getInstance();
        if (game.world == null) return;
        for (Object player : Platform.players(game)) {
            if (!(player instanceof net.minecraft.client.network.AbstractClientPlayerEntity)) continue;
            if (listEntry == null) {
                for (Method method : net.minecraft.client.network.AbstractClientPlayerEntity.class.getDeclaredMethods())
                    if (method.getReturnType() == net.minecraft.client.network.PlayerListEntry.class && method.getParameterTypes().length == 0) listEntry = method;
                if (listEntry == null) throw new NoSuchMethodException("player list entry");
                listEntry.setAccessible(true);
            }
            Object entry = listEntry.invoke(player);
            if (entry == null) continue;
            Object cape = Cosmetics.cape(player), current = ownCape(entry, null, false);
            if (cape != null && current != cape) {
                if (!OWN_CAPE.containsKey(entry)) OWN_CAPE.put(entry, current);
                ownCape(entry, cape, true);
            } else if (cape == null && OWN_CAPE.containsKey(entry)) ownCape(entry, OWN_CAPE.remove(entry), true);
        }
    }

    @SuppressWarnings("unchecked")
    private static Object ownCape(Object entry, Object cape, boolean set) throws ReflectiveOperationException {
        java.lang.reflect.Field capeField = null;
        int identifiers = 0;
        for (java.lang.reflect.Field field : entry.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            if (field.getType() == Map.class) {
                Map<Object, Object> textures = (Map<Object, Object>) field.get(entry);
                Object key = com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.CAPE;
                if (!set) return textures.get(key);
                if (cape == null) textures.remove(key); else textures.put(key, cape);
                return cape;
            }
            if (field.getType() == net.minecraft.util.Identifier.class && ++identifiers == 2) capeField = field;
        }
        if (capeField == null) throw new NoSuchFieldException("cape texture");
        if (!set) return capeField.get(entry);
        capeField.set(entry, cape);
        return cape;
    }
    public static void pets(float partialTick) { CosmeticLayer.drawPets(partialTick); }
    public static void visibility(Object event) {
        try {
            Object player = eventValue(event, "getEntity", "entity");
            Object renderer = eventValue(event, "getRenderer", "renderer");
            if (renderer instanceof PlayerEntityRenderer && PlayerVisibility.hidesHead(player)) {
                PlayerEntityRenderer parent = (PlayerEntityRenderer) renderer;
                parent.getModel().head.visible = false;
                parent.getModel().hat.visible = false;
            }
        } catch (ReflectiveOperationException error) { Cosmetics.fail("applying player visibility", error); }
    }
    public static void badge(Object event) {
        try {
            Object player = eventValue(event, "getEntity", "entity");
            if (!Cosmetics.hasBadge(player)) return;
            Object renderer = eventValue(event, "getRenderer", "renderer");
            Method visibility = null;
            for (Method method : net.minecraft.client.render.entity.LivingEntityRenderer.class.getDeclaredMethods()) {
                if (method.getReturnType() == boolean.class && method.getParameterTypes().length == 1
                    && method.getParameterTypes()[0] == net.minecraft.entity.Entity.class) { visibility = method; break; }
            }
            if (visibility == null) return;
            visibility.setAccessible(true);
            if (!((Boolean) visibility.invoke(renderer, player))) return;
            net.minecraft.client.network.AbstractClientPlayerEntity entity = (net.minecraft.client.network.AbstractClientPlayerEntity) player;
            LegacyBadge.draw(player, entity.getName().asFormattedString(),
                ((Number) eventValue(event, "getX", "x")).doubleValue(),
                ((Number) eventValue(event, "getY", "y")).doubleValue(),
                ((Number) eventValue(event, "getZ", "z")).doubleValue(), entity.isSneaking() ? 32 : 64);
        } catch (ReflectiveOperationException error) { Cosmetics.fail("reading the Forge nameplate event", error); }
    }
    private static Object eventValue(Object event, String getter, String field) throws ReflectiveOperationException {
        try { return event.getClass().getMethod(getter).invoke(event); }
        catch (NoSuchMethodException oldForge) { return event.getClass().getField(field).get(event); }
    }
    public static void addLayer(Object renderer) {
        if (!(renderer instanceof PlayerEntityRenderer) || ATTACHED.containsKey(renderer)) return;
        try {
            CosmeticLayer layer = new CosmeticLayer((PlayerEntityRenderer) renderer);
            for (Class<?> type = renderer.getClass(); type != null; type = type.getSuperclass()) {
                for (Method method : type.getDeclaredMethods()) {
                    if (method.getReturnType() == boolean.class && method.getParameterTypes().length == 1
                        && method.getParameterTypes()[0] == FeatureRenderer.class) {
                        method.setAccessible(true);
                        // 1.8.9 also has removeFeature with the same signature.
                        // Removing this fresh instance returns false; adding it returns true.
                        if (Boolean.TRUE.equals(method.invoke(renderer, layer))) {
                            ATTACHED.put(renderer, true);
                            return;
                        }
                    }
                }
            }
            throw new NoSuchMethodException("Player renderer has no layer registration method");
        } catch (ReflectiveOperationException failure) { Cosmetics.fail("adding the Forge player layer", failure); }
    }
}
