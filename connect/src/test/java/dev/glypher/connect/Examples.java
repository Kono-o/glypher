package dev.glypher.connect;

import dev.glypher.core.matrix.Frame;
import dev.glypher.core.model.AppPack;
import dev.glypher.core.model.AppValue;
import dev.glypher.core.model.Scene;
import dev.glypher.core.render.Compositor;
import dev.glypher.core.render.RenderContext;

import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The guide's glyphs, exactly as printed there. ConnectTest checks each one, and draws the guide's pictures from them. */
final class Examples {
    private Examples() {}

    static List<Glyph> all() {
        return Arrays.asList(
            Glyph.create("hello").length(1600)
                .add(Layer.drawing(
                    ".##.##.",
                    "#######",
                    "#######",
                    ".#####.",
                    "..###..",
                    "...#...")
                    .enter(Transition.ZOOM, 300)
                    .effect(Effect.HEARTBEAT, 0.6f, 800)
                    .exit(Transition.STARDUST, 400)),
            Glyph.create("rest")
                .add(Layer.ring("{rest.left}"))
                .add(Layer.number("{rest.seconds}").font("4x5").y(4)),
            Glyph.create("route").length(2600)
                .add(Layer.path(1000, Arrays.asList(new int[] {2, 5}, new int[] {5, 2}, new int[] {7, 4}, new int[] {10, 3}, new int[] {10, 5}))
                    .exit(Transition.FADE, 300))
                .add(Layer.text("{km}").y(7).from(900)
                    .enter(Transition.PUSH_UP, 300)
                    .exit(Transition.FADE, 300)),
            Glyph.create("goal").length(3000)
                .add(Layer.particles(Particles.FIREWORKS).set("rockets", 2).set("count", 20)
                    .between(0, 1300).exit(Transition.FADE, 200))
                .add(Layer.text("GOAL").font("3x5").scroll(14).from(1200)),
            Glyph.create("download").length(3000)
                .add(Layer.fill("{percent}").set("wave", true).opacity(0.35f))
                .add(Layer.number("{percent}").font("4x5").y(4)),
            Glyph.create("washing").length(1200)
                .add(Layer.drawing(
                    "...#####...",
                    ".##.....##.",
                    ".#.......#.",
                    "#.........#",
                    "#.........#",
                    "#.........#",
                    "#.........#",
                    "#.........#",
                    ".#.......#.",
                    ".##.....##.",
                    "...#####..."))
                .add(Layer.particles(Particles.SPIN).set("periodMs", 1200).set("arms", 2).set("radius", 4).opacity(0.7f)),
            Glyph.create("bounce").length(1800)
                .add(Layer.drawing(
                    ".###.",
                    "#####",
                    "#####",
                    "#####",
                    ".###.")
                    .key(0, -9, -3, 1).key(450, -3, 4, 1, Ease.LINEAR).key(800, 0, -2, 1)
                    .key(1150, 3, 4, 1, Ease.LINEAR).key(1500, 6, 0, 1).key(1800, 9, 4, 0)),
            Glyph.create("solar").length(2400)
                .add(Layer.script(2400, 20, (p, t) -> {
                    p.disc(6, 6, 1, 1);
                    for (int i = 1; i <= 2; i++) {
                        double a = 2 * Math.PI * t * (3 - i) + i;
                        p.circle(6, 6, 2.6f * i, 0.12f);
                        p.spark(6 + (float) Math.cos(a) * 2.6f * i, 6 + (float) Math.sin(a) * 2.6f * i, 1);
                    }
                })),
            Glyph.create("on_air").length(1000)
                .add(Layer.drawing("###", "###", "###").effect(Effect.PULSE, 0.8f, 1000))
                .add(Layer.particles(Particles.RIPPLE).set("periodMs", 1000).opacity(0.35f)),
            Glyph.create("coffee").length(4000)
                .add(Layer.widget("CUP", "Cup", "{brew.left}")));
    }

    /** What the examples' values are while testing. */
    static List<AppValue> values() {
        return Arrays.asList(value("rest", AppValue.Kind.TIMER), value("brew", AppValue.Kind.TIMER), value("km", AppValue.Kind.TEXT), value("percent", AppValue.Kind.NUMBER));
    }

    private static AppValue value(String id, AppValue.Kind kind) { return new AppValue(id, "", kind, "", 0, 100, "", "", 1, Collections.<String>emptyList()); }

    static Frame draw(Scene s, long t, long timerMs) {
        AppPack pack = new AppPack("glypher-pack", 1, "25111p", "", "", "", "", "", "", Collections.emptyList(), values(), Collections.singletonList(s));
        return drawInstalled(pack.scenes("com.x").get(0), t, timerMs);
    }

    static Frame drawInstalled(Scene s, long t, long timerMs) {
        Map<String, String> v = new HashMap<>();
        v.put("app_live.com.x.rest", "until:0:60000");
        v.put("app_live.com.x.brew", "until:0:60000");
        v.put("app.com.x.km", "5.2");
        v.put("app.com.x.percent", "" + Math.min(100, timerMs / 220));
        v.put("app.com.x.reps", "" + (6 + timerMs / 9000));
        v.put("app.com.x.set", "3");
        return new Compositor().render(s, t, new RenderContext(v, timerMs, ZoneOffset.UTC, true, name -> null));
    }
}
