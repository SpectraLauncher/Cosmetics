package app.spectra.cosmetics.core;

import java.util.Locale;

/** What a bone can hang on. A bone named after a part follows it; every other top bone follows ROOT. */
public enum Part {
    /** The player as a whole: turns with the body, does not bend or crouch. */
    ROOT(0, 0, 0),
    HEAD(0, 0, 0),
    BODY(0, 0, 0),
    RIGHT_ARM(-5, 2, 0),
    LEFT_ARM(5, 2, 0),
    RIGHT_LEG(-1.9f, 12, 0),
    LEFT_LEG(1.9f, 12, 0);

    /** Pivot of the part on a player standing still, in the game's model space (pixels, y down from the neck). */
    final float x, y, z;

    Part(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    static Part ofBone(String name) {
        String key = name.toLowerCase(Locale.ROOT).replace("_", "");
        switch (key) {
            case "head": return HEAD;
            case "body": return BODY;
            case "rightarm": case "armright": return RIGHT_ARM;
            case "leftarm": case "armleft": return LEFT_ARM;
            case "rightleg": case "legright": return RIGHT_LEG;
            case "leftleg": case "legleft": return LEFT_LEG;
            case "root": return ROOT;
            default: return null;
        }
    }
}
