package dev.glypher.connect;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.glypher.core.model.AppPack;
import dev.glypher.core.model.AppValue;
import dev.glypher.core.model.Scene;
import dev.glypher.core.render.Compositor;
import dev.glypher.core.render.RenderContext;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Validate the downloadable projects and render their previews with the installed value names. */
public class CookbookTest {
    @Test public void cookbookPacksRender() throws Exception {
        String output = System.getenv("GLYPHER_GUIDE");
        List<String> films = new ArrayList<>();
        for (String topic : Arrays.asList("time", "jobs", "home", "play", "sound")) {
            File file = new File("../guide/src/packs/" + topic + ".glypher");
            AppPack pack = AppPack.Companion.decode(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            assertEquals(topic, Collections.emptyList(), pack.problems());
            assertFalse(topic, pack.getEvents().isEmpty());
            assertFalse(topic, pack.getGlyphs().isEmpty());
            Map<String, String> values = new HashMap<>();
            for (AppValue value : pack.getValues()) {
                String id = "com.example." + value.getId();
                if (value.getKind() == AppValue.Kind.TIMER) {
                    values.put("app_live." + id, Arrays.asList("live", "elapsed").contains(value.getId())
                        ? "since:0" : "until:0:" + Long.parseLong(value.getSample()) * 1000);
                } else {
                    values.put("app." + id, value.getSample());
                }
            }
            for (Scene scene : pack.scenes("com.example")) {
                String name = scene.getId().substring(scene.getId().lastIndexOf('.') + 1);
                StringBuilder film = new StringBuilder("recipe_" + name);
                long length = scene.getCycleMs() != null ? scene.getCycleMs() : name.equals("breathing") ? 8000 : 3000;
                boolean lit = false;
                for (int t = 0; t < length; t += 50) {
                    values.put("app.com.example.percent", String.valueOf(t * 100 / length));
                    long clock = name.equals("brewing") ? t * 80L : name.equals("working") ? t * 500L : t;
                    byte[] frame = new Compositor().render(scene, t,
                        new RenderContext(values, clock, ZoneOffset.UTC, true, key -> null)).toByteArray();
                    for (byte pixel : frame) if (pixel != 0) lit = true;
                    if (output == null && lit) break;
                    if (output != null) film.append('|').append(Base64.getEncoder().encodeToString(frame));
                }
                assertTrue(name + " stays dark", lit);
                films.add(film.toString());
            }
        }
        if (output != null) {
            new File(output).mkdirs();
            Files.write(new File(output, "recipes").toPath(), String.join("\n", films).getBytes(StandardCharsets.UTF_8));
        }
    }
}
