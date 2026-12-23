package app.spectra.cosmetics.core;

import java.util.Map;

/**
 * What one cosmetic on one player is doing. Time is always given from outside
 * and everything is worked out from when the animation started, so the result
 * does not depend on the frame rate.
 */
public final class Animator {
    /** Seconds to ease from one animation into the next. */
    public static final float BLEND = 0.15f;

    private final Model model;
    private final Animation.Set set;
    private final long seed;
    private final Molang.Context context = new Molang.Context();

    private Animation current;
    private int priority = Integer.MIN_VALUE;
    private float startedAt;
    private float blendFrom = Float.NEGATIVE_INFINITY;

    private final float[] bones;
    private final float[] before;
    /** {@link #bones} moved to where a pet stands. */
    private final float[] shown;
    /** A pet's walk, played by distance walked instead of time. */
    private final Animation walk;
    private boolean walking;
    private final float[] scratch = new float[3];

    /** @param seed the same for everyone looking at this player, so chance falls the same way on every screen */
    public Animator(Model model, Animation.Set set, long seed) {
        this.model = model;
        this.set = set;
        this.seed = seed;
        this.bones = rest(new float[model.boneCount() * 9]);
        this.before = bones.clone();
        this.shown = bones.clone();
        String walkName = Animation.find(set.animations(), "walk");
        this.walk = walkName == null ? null : set.animations().get(walkName);
    }

    private static float[] rest(float[] b) {
        for (int i = 0; i < b.length; i++) b[i] = i % 9 >= 6 ? 1 : 0;
        return b;
    }

    /** @param tick the world's clock, which every client shares */
    public void fire(Animation.Event event, long tick, float now) {
        for (int i = 0; i < set.triggers().size(); i++) {
            Animation.Trigger t = set.triggers().get(i);
            if (t.on() != event || t.priority() < priority) continue;
            if (t.chance() < 1 && roll(tick, i) >= t.chance()) continue;
            if (event == Animation.Event.IDLE && current != null) continue;
            start(set.animations().get(t.animation()), t.priority(), now);
            return;
        }
    }

    private float roll(long tick, int trigger) {
        long h = seed * 0x9E3779B97F4A7C15L + tick * 0xC2B2AE3D27D4EB4FL + trigger * 0x165667B19E3779F9L;
        h ^= h >>> 32;
        h *= 0xD6E8FEB86659FD93L;
        h ^= h >>> 32;
        return (h >>> 40) / (float) (1 << 24);
    }

    private void start(Animation next, int nextPriority, float now) {
        System.arraycopy(bones, 0, before, 0, bones.length);
        blendFrom = current == null ? Float.NEGATIVE_INFINITY : now;
        current = next;
        priority = nextPriority;
        startedAt = now;
    }

    public void update(float now, long tick, float lifeTime, float distanceMoved, float moveSpeed) {
        update(now, tick, lifeTime, distanceMoved, moveSpeed, null);
    }

    /** @param follower where the pet stands, or null for anything worn on the player */
    public void update(float now, long tick, float lifeTime, float distanceMoved, float moveSpeed, Follower follower) {
        boolean moving = follower != null && walk != null && follower.speed > .5f;
        if (moving != walking) {
            System.arraycopy(bones, 0, before, 0, bones.length);
            blendFrom = now;
            walking = moving;
        }
        if (current != null && current.over(now - startedAt)) {
            System.arraycopy(bones, 0, before, 0, bones.length);
            blendFrom = now;
            current = null;
            priority = Integer.MIN_VALUE;
        }
        if (current == null) {
            float eased = blendFrom;
            fire(Animation.Event.IDLE, tick, now);
            blendFrom = eased;
        }

        rest(bones);
        context.lifeTime = lifeTime;
        context.distanceMoved = distanceMoved;
        context.moveSpeed = moveSpeed;
        // A triggered clip wins over walking, and walking over idling.
        if (current != null && (priority > 0 || !walking)) {
            float elapsed = now - startedAt;
            context.animTime = elapsed;
            pose(current, current.timeAt(elapsed));
        } else if (walking) {
            context.animTime = follower.distance / 8;
            pose(walk, walk.timeAt(context.animTime));
        }

        float t = (now - blendFrom) / BLEND;
        if (t >= 0 && t < 1) {
            t = t * t * (3 - 2 * t);
            for (int i = 0; i < bones.length; i++) bones[i] = before[i] + (bones[i] - before[i]) * t;
        }
        System.arraycopy(bones, 0, shown, 0, bones.length);
        if (follower != null) model.place(shown, follower.place);
    }

    private void pose(Animation animation, float time) {
        for (Map.Entry<String, Animation.Channels> e : animation.bones.entrySet()) {
            Model.Bone bone = model.bone(e.getKey());
            if (bone == null) continue;
            int i = bone.index * 9;
            Animation.Channels ch = e.getValue();
            if (ch.position() != null) {
                ch.position().sample(time, context, scratch);
                System.arraycopy(scratch, 0, bones, i, 3);
            }
            if (ch.rotation() != null) {
                ch.rotation().sample(time, context, scratch);
                for (int k = 0; k < 3; k++) bones[i + 3 + k] = (float) Math.toRadians(scratch[k]);
            }
            if (ch.scale() != null) {
                ch.scale().sample(time, context, scratch);
                System.arraycopy(scratch, 0, bones, i + 6, 3);
            }
        }
    }

    /** Nine numbers per bone: position, rotation (radians), scale. */
    public float[] bones() {
        return shown;
    }

    public String playing() {
        return current == null ? null : current.name;
    }
}
