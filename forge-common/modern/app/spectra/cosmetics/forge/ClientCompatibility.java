package app.spectra.cosmetics.forge;

import java.lang.reflect.Method;
import java.util.function.Supplier;
import java.util.function.BiPredicate;

/** The older FML releases predate mods.toml's IGNORE_ALL_VERSION setting. */
final class ClientCompatibility {
    static void register() {
        try {
            Class<?> contextType = Class.forName("net.minecraftforge.fml.ModLoadingContext");
            Object context = contextType.getMethod("get").invoke(null);
            Supplier<String> version = () -> "IGNORESERVERONLY";
            BiPredicate<String, Boolean> accepts = (remote, server) -> true;
            try {
                Class<?> display = Class.forName("net.minecraftforge.fml.IExtensionPoint$DisplayTest");
                Object test = display.getConstructor(Supplier.class, BiPredicate.class).newInstance(version, accepts);
                contextType.getMethod("registerExtensionPoint", Class.class, Supplier.class)
                    .invoke(context, display, (Supplier<Object>) () -> test);
            } catch (ClassNotFoundException oldFml) {
                Class<?> point = Class.forName("net.minecraftforge.fml.ExtensionPoint");
                Object key = point.getField("DISPLAYTEST").get(null);
                Object pair = Class.forName("org.apache.commons.lang3.tuple.Pair")
                    .getMethod("of", Object.class, Object.class).invoke(null, version, accepts);
                for (Method method : contextType.getMethods()) {
                    if (method.getName().equals("registerExtensionPoint") && method.getParameterTypes()[0] == point) {
                        method.invoke(context, key, (Supplier<Object>) () -> pair);
                        return;
                    }
                }
                throw new IllegalStateException("FML has no display-test registration method");
            }
        } catch (NoSuchMethodException | ClassNotFoundException newerFml) {
            // New FML reads clientSideOnly/displayTest directly from mods.toml.
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not register client-only Forge compatibility", failure);
        }
    }
}
