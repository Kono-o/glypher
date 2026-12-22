package dev.glypher.connect;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import dev.glypher.core.matrix.Frame;
import dev.glypher.core.model.AppPack;
import dev.glypher.core.model.AppTimer;
import dev.glypher.core.model.BlendMode;
import dev.glypher.core.model.EffectKind;
import dev.glypher.core.model.GeneratorKind;
import dev.glypher.core.model.GlyphJson;
import dev.glypher.core.model.Scene;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/** The library speaks for itself; these hold it against what Glypher really reads. */
public class ConnectTest {
    static List<String> names(Enum<?>[] all) {
        List<String> n = new ArrayList<>();
        for (Enum<?> e : all) n.add(e.name());
        return n;
    }

    @Test public void theNamesAreGlyphersNames() {
        List<String> transitions = names(dev.glypher.core.model.Transition.values());
        transitions.remove("AUTO");
        assertEquals(transitions, names(Transition.values()));
        assertEquals(names(EffectKind.values()), names(Effect.values()));
        assertEquals(names(GeneratorKind.values()), names(Particles.values()));
        assertEquals(names(BlendMode.values()), names(Blend.values()));
    }

    @Test public void valuesTravelAsPlainText() {
        assertEquals("12", Glypher.text(12));
        assertEquals("12", Glypher.text(12.0));
        assertEquals("100", Glypher.text(100.0));
        assertEquals("0.25", Glypher.text(0.25f));
        assertEquals("120000000", Glypher.text(1.2e8));
        assertEquals("", Glypher.text(null));
        assertEquals("", Glypher.text(Double.NaN));
        assertEquals("1", Glypher.text(true));
    }

    @Test public void timersAreUnderstood() {
        for (Timer t : Arrays.asList(Timer.seconds(90), Timer.between(5, 9), Timer.since(4), Timer.paused(30, 90))) assertTrue(t.toString(), AppTimer.INSTANCE.isValid(t.text));
        assertThrows(IllegalArgumentException.class, () -> Timer.between(9, 5));
        assertThrows(IllegalArgumentException.class, () -> Timer.paused(91, 90));
    }

    @Test public void picturesAreCentredAndEncodedTheSameWay() {
        byte[] px = Layer.pixels("#5", ".#");
        assertEquals((byte) 255, px[5 * 13 + 5]);
        assertEquals((byte) 125, px[5 * 13 + 6]);
        assertEquals((byte) 255, px[6 * 13 + 6]);
        for (int n = 0; n < 5; n++) assertEquals(Base64.getEncoder().encodeToString(new byte[n]), Layer.base64(new byte[n]));
        assertEquals(Base64.getEncoder().encodeToString(px), Layer.base64(px));
        assertThrows(IllegalArgumentException.class, () -> Layer.drawing("##############"));
    }

    @Test public void everyExampleIsReadAndLightsUp() {
        for (Glyph g : Examples.all()) {
            Scene s = GlyphJson.INSTANCE.decodeScene(g.toJson());
            assertEquals(g.id(), s.getId());
            assertFalse(g.id() + " has no layers", s.getLayers().isEmpty());
            boolean lit = false;
            for (int t = 0; t < 2000 && !lit; t += 50) lit = Arrays.stream(Examples.draw(s, t, 20_000 + t).toIntArray()).anyMatch(v -> v > 0);
            assertTrue(g.id() + " stays dark", lit);
            // What a pack may hold is what an app may make.
            AppPack pack = new AppPack("glypher-pack", 1, "25111p", "x", "", "", "", "", "", Collections.emptyList(), Examples.values(), Collections.singletonList(s));
            assertEquals(Collections.emptyList(), pack.problems());
        }
    }

    @Test public void mistakesAreCaughtWhereTheyAreMade() {
        assertThrows(IllegalArgumentException.class, () -> Glyph.create("My Glyph"));
        assertThrows(IllegalStateException.class, () -> Layer.text("a").set("thick", 2));
        assertThrows(IllegalStateException.class, () -> Layer.ring("1").once());
    }

    @Test public void keyframesArriveAsStudioMakesThem() {
        assertEquals(names(dev.glypher.core.model.Ease.values()), names(Ease.values()));
        Scene s = GlyphJson.INSTANCE.decodeScene(Glyph.create("slide").length(1000).add(Layer.drawing("#").key(0, -6, 0, 1).key(400, 0, 2, 0.5f, Ease.HOLD)).toJson());
        List<dev.glypher.core.model.Keyframe> keys = s.getLayers().get(0).getKeyframes();
        assertEquals(new dev.glypher.core.model.Keyframe(0, -6, 0, 1f, dev.glypher.core.model.Ease.SMOOTH), keys.get(0));
        assertEquals(new dev.glypher.core.model.Keyframe(400, 0, 2, 0.5f, dev.glypher.core.model.Ease.HOLD), keys.get(1));
        assertThrows(IllegalArgumentException.class, () -> Layer.drawing("#").key(400, 0, 0, 1).key(0, 0, 0, 1));
        // Six to the left at first, and there it lights up.
        assertTrue(Examples.draw(s, 0, 20_000).toIntArray()[6 * 13] > 0);
    }

    @Test public void aScriptBecomesPictures() {
        Scene s = GlyphJson.INSTANCE.decodeScene(Glyph.create("dot").length(1000).add(Layer.script(1000, 10, (p, t) -> p.dot(Math.round(t * 10), 6, 1))).toJson());
        dev.glypher.core.model.FramesSource f = (dev.glypher.core.model.FramesSource) s.getLayers().get(0).getSource();
        assertEquals(10, f.getFrames().size());
        assertEquals(1000, f.getFrames().stream().mapToLong(x -> x.getDurationMs()).sum());
        // Standing still costs one picture.
        Scene still = GlyphJson.INSTANCE.decodeScene(Glyph.create("still").add(Layer.script(2000, 30, (p, t) -> p.disc(6, 6, 3, 1))).toJson());
        assertEquals(1, ((dev.glypher.core.model.FramesSource) still.getLayers().get(0).getSource()).getFrames().size());
        assertThrows(IllegalArgumentException.class, () -> Layer.script(20_000, 30, (p, t) -> { }));
    }

    @Test public void theSamplePackIsSound() throws Exception {
        AppPack pack = AppPack.Companion.decode(new String(Files.readAllBytes(new File("../sample/workout/src/main/assets/app.glypher").toPath()), StandardCharsets.UTF_8));
        assertEquals(Collections.emptyList(), pack.problems());
        assertEquals(5, pack.getEvents().size());
        for (Scene s : pack.scenes("com.x")) {
            boolean lit = false;
            for (int t = 0; t < 2000 && !lit; t += 50) lit = Arrays.stream(Examples.drawInstalled(s, t, 20_000 + t).toIntArray()).anyMatch(v -> v > 0);
            assertTrue(s.getName() + " stays dark", lit);
        }
    }

    @Test public void theDemoPacksAreSound() throws Exception {
        for (String app : Arrays.asList("nosh", "tomato", "pitch")) {
            AppPack pack = AppPack.Companion.decode(new String(Files.readAllBytes(new File("../sample/demos/src/" + app + "/assets/app.glypher").toPath()), StandardCharsets.UTF_8));
            assertEquals(app, Collections.emptyList(), pack.problems());
        }
    }

    /** For the guide's pictures: GLYPHER_GUIDE=/tmp/guide ./gradlew :connect:testDebugUnitTest --rerun, then scripts/make-guide-media.py. */
    @Test public void dumpForTheGuide() throws Exception {
        String to = System.getenv("GLYPHER_GUIDE");
        if (to == null) return;
        List<String> lines = new ArrayList<>();
        for (Glyph g : Examples.all()) lines.add(film(g.id(), GlyphJson.INSTANCE.decodeScene(g.toJson()), false));
        AppPack pack = AppPack.Companion.decode(new String(Files.readAllBytes(new File("../sample/workout/src/main/assets/app.glypher").toPath()), StandardCharsets.UTF_8));
        for (Scene s : pack.scenes("com.x")) lines.add(film("reps_" + s.getId().substring(s.getId().lastIndexOf('.') + 1), s, true));
        new File(to).mkdirs();
        Files.write(new File(to, "examples").toPath(), String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
    }

    private static String film(String name, Scene s, boolean installed) {
        long length = s.getCycleMs() == null ? 8000 : s.getCycleMs() * Math.max(1, Math.round(3000f / s.getCycleMs()));
        StringBuilder b = new StringBuilder(name);
        for (int t = 0; t < length; t += 50) {
            // Timers in the guide run eight times as fast, so there is something to see.
            Frame f = installed ? Examples.drawInstalled(s, t, t * 8L) : Examples.draw(s, t, t * 8L);
            b.append('|').append(Base64.getEncoder().encodeToString(f.toByteArray()));
        }
        return b.toString();
    }
}
