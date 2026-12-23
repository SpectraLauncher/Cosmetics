package app.spectra.cosmetics.core;

import java.util.Locale;

/** The part of Molang cosmetic animations need: arithmetic, conditions, math.* and a few queries. */
public final class Molang {
    /** What an expression can ask about. Angles are in degrees, as everywhere in Bedrock files. */
    public static final class Context {
        /** Seconds since the running animation started. */
        public float animTime;
        /** Seconds the wearer has existed. */
        public float lifeTime;
        /** How far the wearer has walked, and how fast it is going (0 to about 1). */
        public float distanceMoved;
        public float moveSpeed;
        public float particleAge, particleLifetime, emitterAge, emitterLifetime;
        public final float[] particleRandom = new float[4], emitterRandom = new float[4];
        public java.util.Random random = new java.util.Random(0);
    }

    @FunctionalInterface
    public interface Expr {
        float eval(Context c);
    }

    private final String src;
    private int pos;

    private Molang(String src) {
        this.src = src;
    }

    public static Expr constant(float value) {
        return c -> value;
    }

    public static Expr compile(String source) {
        Molang parser = new Molang(source.toLowerCase(Locale.ROOT));
        Expr expr = parser.ternary();
        parser.accept(";");
        parser.skipSpace();
        if (parser.pos < parser.src.length()) throw parser.error("unexpected text");
        return expr;
    }

    private Expr ternary() {
        Expr condition = or();
        if (!accept("?")) return condition;
        Expr yes = ternary();
        if (!accept(":")) return c -> truthy(condition.eval(c)) ? yes.eval(c) : 0;
        Expr no = ternary();
        return c -> truthy(condition.eval(c)) ? yes.eval(c) : no.eval(c);
    }

    private Expr or() {
        Expr left = and();
        while (accept("||")) {
            Expr a = left, b = and();
            left = c -> bool(truthy(a.eval(c)) || truthy(b.eval(c)));
        }
        return left;
    }

    private Expr and() {
        Expr left = comparison();
        while (accept("&&")) {
            Expr a = left, b = comparison();
            left = c -> bool(truthy(a.eval(c)) && truthy(b.eval(c)));
        }
        return left;
    }

    private Expr comparison() {
        Expr a = sum();
        for (String op : new String[] {"<=", ">=", "==", "!=", "<", ">"}) {
            if (!accept(op)) continue;
            Expr b = sum();
            switch (op) {
                case "<=": return c -> bool(a.eval(c) <= b.eval(c));
                case ">=": return c -> bool(a.eval(c) >= b.eval(c));
                case "==": return c -> bool(a.eval(c) == b.eval(c));
                case "!=": return c -> bool(a.eval(c) != b.eval(c));
                case "<": return c -> bool(a.eval(c) < b.eval(c));
                default: return c -> bool(a.eval(c) > b.eval(c));
            }
        }
        return a;
    }

    private Expr sum() {
        Expr left = product();
        while (true) {
            Expr a = left;
            if (accept("+")) {
                Expr b = product();
                left = c -> a.eval(c) + b.eval(c);
            } else if (accept("-")) {
                Expr b = product();
                left = c -> a.eval(c) - b.eval(c);
            } else {
                return left;
            }
        }
    }

    private Expr product() {
        Expr left = unary();
        while (true) {
            Expr a = left;
            if (accept("*")) {
                Expr b = unary();
                left = c -> a.eval(c) * b.eval(c);
            } else if (accept("/")) {
                Expr b = unary();
                left = c -> {
                    float divisor = b.eval(c);
                    return divisor == 0 ? 0 : a.eval(c) / divisor;
                };
            } else {
                return left;
            }
        }
    }

    private Expr unary() {
        if (accept("-")) {
            Expr a = unary();
            return c -> -a.eval(c);
        }
        skipSpace();
        // "!" only when it is not the start of "!="
        if (pos < src.length() && src.charAt(pos) == '!' && !src.startsWith("!=", pos)) {
            pos++;
            Expr a = unary();
            return c -> bool(!truthy(a.eval(c)));
        }
        return atom();
    }

    private Expr atom() {
        if (accept("(")) {
            Expr inner = ternary();
            expect(")");
            return inner;
        }
        skipSpace();
        int start = pos;
        while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.')) pos++;
        if (pos > start) {
            try {
                return constant(Float.parseFloat(src.substring(start, pos)));
            } catch (NumberFormatException e) {
                throw error("bad number");
            }
        }
        while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || "._".indexOf(src.charAt(pos)) >= 0)) pos++;
        if (pos == start) throw error("expected a value");
        return name(src.substring(start, pos));
    }

    private Expr name(String name) {
        if (name.startsWith("v.")) name = "variable." + name.substring(2);
        switch (name) {
            case "variable.particle_age": return c -> c.particleAge;
            case "variable.particle_lifetime": return c -> c.particleLifetime;
            case "variable.emitter_age": return c -> c.emitterAge;
            case "variable.emitter_lifetime": return c -> c.emitterLifetime;
        }
        for (int i = 0; i < 4; i++) {
            final int index = i;
            if (name.equals("variable.particle_random_" + (i + 1))) return c -> c.particleRandom[index];
            if (name.equals("variable.emitter_random_" + (i + 1))) return c -> c.emitterRandom[index];
        }
        switch (name) {
            case "true": return constant(1);
            case "false": return constant(0);
            case "math.pi": return constant((float) Math.PI);
            case "query.anim_time": case "q.anim_time": return c -> c.animTime;
            case "query.life_time": case "q.life_time": return c -> c.lifeTime;
            case "query.modified_distance_moved": case "q.modified_distance_moved": return c -> c.distanceMoved;
            case "query.modified_move_speed": case "q.modified_move_speed": return c -> c.moveSpeed;
            default:
        }
        if (!name.startsWith("math.")) throw error("unknown name " + name);
        expect("(");
        Expr a = ternary();
        switch (name) {
            case "math.sin": return end(c -> (float) Math.sin(Math.toRadians(a.eval(c))));
            case "math.cos": return end(c -> (float) Math.cos(Math.toRadians(a.eval(c))));
            case "math.abs": return end(c -> Math.abs(a.eval(c)));
            case "math.floor": return end(c -> (float) Math.floor(a.eval(c)));
            case "math.ceil": return end(c -> (float) Math.ceil(a.eval(c)));
            case "math.round": return end(c -> Math.round(a.eval(c)));
            case "math.sqrt": return end(c -> (float) Math.sqrt(Math.max(0, a.eval(c))));
            default:
        }
        expect(",");
        Expr b = ternary();
        switch (name) {
            case "math.random": return end(c -> { float from = a.eval(c); return from + (b.eval(c) - from) * c.random.nextFloat(); });
            case "math.min": return end(c -> Math.min(a.eval(c), b.eval(c)));
            case "math.max": return end(c -> Math.max(a.eval(c), b.eval(c)));
            case "math.pow": return end(c -> (float) Math.pow(a.eval(c), b.eval(c)));
            case "math.mod": return end(c -> {
                float m = b.eval(c);
                return m == 0 ? 0 : a.eval(c) % m;
            });
            default:
        }
        expect(",");
        Expr d = ternary();
        switch (name) {
            case "math.clamp": return end(c -> Math.max(b.eval(c), Math.min(d.eval(c), a.eval(c))));
            case "math.lerp": return end(c -> {
                float from = a.eval(c);
                return from + (b.eval(c) - from) * d.eval(c);
            });
            default: throw error("unknown function " + name);
        }
    }

    private Expr end(Expr expr) {
        expect(")");
        return expr;
    }

    private void skipSpace() {
        while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
    }

    private boolean accept(String token) {
        skipSpace();
        if (!src.startsWith(token, pos)) return false;
        pos += token.length();
        return true;
    }

    private void expect(String token) {
        if (!accept(token)) throw error("expected " + token);
    }

    private IllegalArgumentException error(String what) {
        return new IllegalArgumentException(what + " at " + pos + " in \"" + src + "\"");
    }

    private static boolean truthy(float value) {
        return value != 0;
    }

    private static float bool(boolean value) {
        return value ? 1 : 0;
    }
}
