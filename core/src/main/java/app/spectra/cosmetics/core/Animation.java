package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A Bedrock animation, as Blockbench exports it. */
public final class Animation {
    public enum Loop { ONCE, LOOP, HOLD }

    public enum Event { IDLE, TICK, JUMP, LAND, SWING, HURT, SNEAK }

    /** When an animation starts. {@code chance} is rolled every time the event happens. */
    public static final class Trigger {
        private final Event on;
        private final String animation;
        private final int priority;
        private final float chance;
        public Trigger(Event on, String animation, int priority, float chance) {
            this.on = on;
            this.animation = animation;
            this.priority = priority;
            this.chance = chance;
        }
        public Event on() { return on; }
        public String animation() { return animation; }
        public int priority() { return priority; }
        public float chance() { return chance; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Trigger)) return false;
            Trigger other = (Trigger) value;
            return java.util.Objects.equals(on, other.on) && java.util.Objects.equals(animation, other.animation) && java.util.Objects.equals(priority, other.priority) && java.util.Objects.equals(chance, other.chance);
        }
        @Override public int hashCode() { return java.util.Objects.hash(on, animation, priority, chance); }
}

    public static final class Channels {
        private final Keyframes position;
        private final Keyframes rotation;
        private final Keyframes scale;
        public Channels(Keyframes position, Keyframes rotation, Keyframes scale) {
            this.position = position;
            this.rotation = rotation;
            this.scale = scale;
        }
        public Keyframes position() { return position; }
        public Keyframes rotation() { return rotation; }
        public Keyframes scale() { return scale; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Channels)) return false;
            Channels other = (Channels) value;
            return java.util.Objects.equals(position, other.position) && java.util.Objects.equals(rotation, other.rotation) && java.util.Objects.equals(scale, other.scale);
        }
        @Override public int hashCode() { return java.util.Objects.hash(position, rotation, scale); }
}

    /** A whole animations.json. */
    public static final class Set {
        private final Map<String, Animation> animations;
        private final List<Trigger> triggers;
        public Set(Map<String, Animation> animations, List<Trigger> triggers) {
            this.animations = animations;
            this.triggers = triggers;
        }
        public Map<String, Animation> animations() { return animations; }
        public List<Trigger> triggers() { return triggers; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Set)) return false;
            Set other = (Set) value;
            return java.util.Objects.equals(animations, other.animations) && java.util.Objects.equals(triggers, other.triggers);
        }
        @Override public int hashCode() { return java.util.Objects.hash(animations, triggers); }

        public static final Set EMPTY = new Set(java.util.Collections.emptyMap(), java.util.Collections.emptyList());
    }

    public final String name;
    public final float length;
    public final Loop loop;
    public final Map<String, Channels> bones;

    private Animation(String name, float length, Loop loop, Map<String, Channels> bones) {
        this.name = name;
        this.length = length;
        this.loop = loop;
        this.bones = bones;
    }

    /**
     * Without triggers an animation starts on the event it is named after:
     * "jump", or "animation.hat.jump" as Blockbench likes to call it.
     */
    public static Set parse(JsonObject file, JsonArray triggerList) {
        Map<String, Animation> animations = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : file.getAsJsonObject("animations").entrySet()) {
            animations.put(e.getKey(), one(e.getKey(), e.getValue().getAsJsonObject()));
        }
        List<Trigger> triggers = new ArrayList<>();
        if (triggerList == null) {
            for (Event event : Event.values()) {
                String animation = find(animations, event.name().toLowerCase(Locale.ROOT));
                if (animation != null && event != Event.TICK) triggers.add(new Trigger(event, animation, event == Event.IDLE ? 0 : 5, 1));
            }
            return new Set(animations, triggers);
        }
        for (JsonElement e : triggerList) {
            JsonObject o = e.getAsJsonObject();
            String animation = find(animations, o.get("animation").getAsString());
            if (animation == null) throw new IllegalArgumentException("trigger for missing animation " + o.get("animation").getAsString());
            triggers.add(new Trigger(
                    Event.valueOf(o.get("on").getAsString().toUpperCase(Locale.ROOT)),
                    animation,
                    o.has("priority") ? o.get("priority").getAsInt() : 0,
                    o.has("chance") ? o.get("chance").getAsFloat() : 1));
        }
        return new Set(animations, triggers);
    }

    static String find(Map<String, Animation> animations, String name) {
        if (animations.containsKey(name)) return name;
        return animations.keySet().stream().filter(k -> k.endsWith("." + name)).sorted().findFirst().orElse(null);
    }

    private static Animation one(String name, JsonObject o) {
        Map<String, Channels> bones = new HashMap<>();
        float last = 0;
        if (o.has("bones")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("bones").entrySet()) {
                JsonObject b = e.getValue().getAsJsonObject();
                Channels ch = new Channels(channel(b, "position"), channel(b, "rotation"), channel(b, "scale"));
                for (Keyframes k : new Keyframes[] {ch.position, ch.rotation, ch.scale}) {
                    if (k != null) last = Math.max(last, k.lastTime());
                }
                bones.put(e.getKey(), ch);
            }
        }
        Loop loop = Loop.ONCE;
        if (o.has("loop")) {
            String l = o.get("loop").getAsString();
            loop = l.equals("true") ? Loop.LOOP : l.equals("hold_on_last_frame") ? Loop.HOLD : Loop.ONCE;
        }
        return new Animation(name, o.has("animation_length") ? o.get("animation_length").getAsFloat() : last, loop, bones);
    }

    private static Keyframes channel(JsonObject bone, String name) {
        return bone.has(name) ? Keyframes.parse(bone.get(name)) : null;
    }

    /** Where in the keyframes an animation is, {@code elapsed} seconds after it started. */
    float timeAt(float elapsed) {
        if (length <= 0) return 0;
        return loop == Loop.LOOP ? elapsed % length : Math.min(elapsed, length);
    }

    boolean over(float elapsed) {
        return loop == Loop.ONCE && elapsed >= length;
    }
}
