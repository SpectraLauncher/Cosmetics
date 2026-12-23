package app.spectra.cosmetics.fabric;

/** Adds a render-only badge; the account and server-formatted name stay intact. */
public final class Nameplate {
    private static int decorated;
    private Nameplate() {}
    public static Object decorate(Object player, Object name) {
        if (name == null || !Cosmetics.hasBadge(player) || !Platform.isName(player, name)) return name;
        recorded();
        return Platform.badgeName(name);
    }
    public static void recorded() { if (Boolean.getBoolean("spectra.cosmetics.selftest")) decorated++; }
    public static int decorated() { return decorated; }
}
