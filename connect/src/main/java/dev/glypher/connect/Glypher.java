package dev.glypher.connect;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.Context;
import android.content.IntentSender;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Your app's line to Glypher, the app that runs the Glyph Matrix of the Nothing Phone (4a) Pro.
 *
 * <pre>{@code
 * Glypher glypher = Glypher.connect(context);
 * glypher.moment("set_done");
 * glypher.start("resting", Map.of("rest", Timer.seconds(90)));
 * glypher.update("reps", 12);
 * glypher.stop("resting");
 * }</pre>
 *
 * <p>Every call returns at once and is safe from any thread. On a phone without Glypher, or before the
 * user has allowed your app, calls quietly do nothing, so there is no need to check first. States that
 * are on when the user says yes appear at that moment. In a debug
 * build, look for the tag {@code Glypher} in the log: mistakes such as an unknown event are named there.
 */
public final class Glypher {
    /** Where your app stands. */
    public enum Access {
        /** Glypher isn't on this phone, or it is a version from before other apps could connect. */
        NOT_INSTALLED,
        /** Glypher found no usable {@code assets/app.glypher} in your app; its log says why. */
        NO_PACK,
        /** The user hasn't decided yet: offer them {@link #askAccess}. */
        ASK,
        /** The user switched your app off. */
        DENIED,
        ALLOWED
    }

    public interface AccessListener { void onAccess(Access access); }

    /** Told about calls Glypher refused, with a code from the guide such as {@code unknown_event}. */
    public interface ProblemListener { void onProblem(String call, String code); }

    /** What {@link Activity#onActivityResult} gets after {@link #askAccess}: RESULT_OK if allowed. */
    public static final int REQUEST_ACCESS = 0x6c79;

    private static final String TAG = "Glypher";
    private static final Uri DOOR = Uri.parse("content://dev.glypher.connect");
    private static final long GATHER_MS = 100;
    private static final long RETRY_MS = 600;

    private static volatile Glypher instance;

    private final Context context;
    private final boolean debug;
    private final Handler worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArraySet<AccessListener> listeners = new CopyOnWriteArraySet<>();
    private volatile ProblemListener problems;
    /** Values waiting to go out together. Guarded by itself. */
    private final Map<String, String> waiting = new LinkedHashMap<>();
    private final Runnable flush = this::flush;
    /** What is going on and what was last said, to say it again once the user allows the app. Worker thread only. */
    private final Set<String> going = new LinkedHashSet<>();
    private final Map<String, String> said = new LinkedHashMap<>();

    /** The same instance every time; cheap to call. */
    public static Glypher connect(Context context) {
        Glypher g = instance;
        if (g == null) synchronized (Glypher.class) {
            g = instance;
            if (g == null) instance = g = new Glypher(context.getApplicationContext() == null ? context : context.getApplicationContext());
        }
        return g;
    }

    private Glypher(Context context) {
        this.context = context;
        debug = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        HandlerThread thread = new HandlerThread("glypher");
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    // ---- telling Glypher what is going on ----------------------------------------------------------

    /** Something happened: its glyph plays and is over. */
    public Glypher moment(String event) { return moment(event, Collections.<String, Object>emptyMap()); }

    /** Something happened, with values to go with it. */
    public Glypher moment(String event, Map<String, ?> values) { return send("moment", event, values); }

    /** Something goes on from now until {@link #stop}. Starting it again just renews its time limit. */
    public Glypher start(String state) { return start(state, Collections.<String, Object>emptyMap()); }

    public Glypher start(String state, Map<String, ?> values) { return send("start", state, values); }

    /** Ends a state. Does no harm when it isn't on. */
    public Glypher stop(String state) { return send("stop", state, Collections.<String, Object>emptyMap()); }

    /** Ends all your states, for example when a workout is thrown away. */
    public Glypher stopAll() { return send("stop", null, Collections.<String, Object>emptyMap()); }

    /**
     * Changes one value: a text, a number, or a {@link Timer}. Null clears it. Call it as often as the
     * value changes; quick changes are gathered and only the last one is sent.
     */
    public Glypher update(String value, Object to) { return update(Collections.singletonMap(value, to)); }

    public Glypher update(Map<String, ?> values) {
        synchronized (waiting) {
            for (Map.Entry<String, ?> e : values.entrySet()) {
                // Last in, last out: the newest text of a value replaces an older one still waiting.
                waiting.remove(e.getKey());
                waiting.put(e.getKey(), text(e.getValue()));
            }
        }
        worker.removeCallbacks(flush);
        worker.postDelayed(flush, GATHER_MS);
        return this;
    }

    /**
     * Adds a glyph made in code, or replaces the one of your pack with the same id. Events that show
     * that id use it from then on, also after a restart. Unless the user chose another glyph, that is.
     */
    public Glypher setGlyph(Glyph glyph) {
        final String json = glyph.toJson();
        worker.post(() -> {
            Bundle b = new Bundle();
            b.putString("glyph", json);
            check("glyph " + glyph.id(), call("glyph", null, b));
        });
        return this;
    }

    // ---- access and pages ----------------------------------------------------------------------------

    /** Looks up where your app stands and tells {@code listener} on the main thread. */
    public void access(AccessListener listener) {
        worker.post(() -> { Access a = accessNow(); main.post(() -> listener.onAccess(a)); });
    }

    /** The same, right here. Talks to another app, so not on the main thread. */
    public Access accessNow() {
        Bundle b = call("hello", null, null);
        if (b == null) return Access.NOT_INSTALLED;
        switch (b.getString("reply", "")) {
            case "ok": return Access.ALLOWED;
            case "ask": return Access.ASK;
            case "denied": return Access.DENIED;
            default: return Access.NO_PACK;
        }
    }

    /** Is told, on the main thread, when the user allows your app or switches it off. */
    public void addAccessListener(AccessListener listener) { listeners.add(listener); }

    public void removeAccessListener(AccessListener listener) { listeners.remove(listener); }

    /** For your own logging and tests. Called on a background thread. */
    public void setProblemListener(ProblemListener listener) { problems = listener; }

    /**
     * Opens Glypher's "Let your app use the Glyph Matrix?" page. Do this when the user taps something
     * like "Show on the Glyph Matrix", not out of the blue.
     */
    public void askAccess(Activity activity) { page(activity, "ask", null, REQUEST_ACCESS); }

    /** Opens Studio on the glyph an event shows. What the user saves is used for it from then on. */
    public void editGlyph(Activity activity, String event) { page(activity, "edit", event, -1); }

    /** Opens Studio on an empty matrix; the result becomes the event's glyph. */
    public void createGlyph(Activity activity, String event) { page(activity, "create", event, -1); }

    /** Opens your app's page in Glypher: all its events, with their glyphs and transitions. */
    public void openSettings(Activity activity) { page(activity, "open", null, -1); }

    // ---- internals -------------------------------------------------------------------------------------

    void accessChanged() {
        worker.post(() -> {
            Access a = accessNow();
            // A workout that began before the user said yes should show now, not at the next set.
            if (a == Access.ALLOWED && !going.isEmpty()) {
                call("update", null, bundle(said));
                for (String state : going) check("start " + state, call("start", state, null));
            }
            main.post(() -> { for (AccessListener l : listeners) l.onAccess(a); });
        });
    }

    private Glypher send(String method, String event, Map<String, ?> given) {
        final Map<String, String> values = new LinkedHashMap<>(); // The caller's map may change before we get to it.
        for (Map.Entry<String, ?> e : given.entrySet()) values.put(e.getKey(), text(e.getValue()));
        final Bundle sent = bundle(values);
        worker.post(() -> {
            // Earlier updates first, so things arrive in the order they were said.
            flush();
            remember(values);
            if (method.equals("start")) going.add(event);
            else if (method.equals("stop") && event == null) going.clear();
            else if (method.equals("stop")) going.remove(event);
            check(method + (event == null ? "" : " " + event), call(method, event, sent));
        });
        return this;
    }

    private void remember(Map<String, ?> values) {
        for (Map.Entry<String, ?> e : values.entrySet()) said.put(e.getKey(), text(e.getValue()));
    }

    private void flush() {
        worker.removeCallbacks(flush);
        final Map<String, String> now;
        synchronized (waiting) {
            if (waiting.isEmpty()) return;
            now = new LinkedHashMap<>(waiting);
            waiting.clear();
        }
        remember(now);
        Bundle b = call("update", null, bundle(now));
        if (b != null && "slow_down".equals(b.getString("reply"))) {
            synchronized (waiting) {
                for (Map.Entry<String, String> e : now.entrySet()) if (!waiting.containsKey(e.getKey())) waiting.put(e.getKey(), e.getValue());
            }
            worker.postDelayed(flush, RETRY_MS);
        } else check("update " + now.keySet(), b);
    }

    private void page(Activity activity, String method, String event, int request) {
        worker.post(() -> {
            Bundle b = call(method, event, null);
            check(method + (event == null ? "" : " " + event), b);
            if (b == null) return;
            b.setClassLoader(PendingIntent.class.getClassLoader());
            @SuppressWarnings("deprecation") PendingIntent page = b.getParcelable("page");
            if (page == null) return;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing()) return;
                try {
                    Bundle options = null;
                    if (Build.VERSION.SDK_INT >= 34) {
                        options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
                    }
                    activity.startIntentSenderForResult(page.getIntentSender(), request, null, 0, 0, 0, options);
                } catch (IntentSender.SendIntentException e) {
                    Log.w(TAG, "Glypher's page didn't open", e);
                }
            });
        });
    }

    /** Null when Glypher isn't there. */
    private Bundle call(String method, String arg, Bundle extras) {
        try {
            return context.getContentResolver().call(DOOR, method, arg, extras);
        } catch (IllegalArgumentException | SecurityException e) {
            return null; // Not installed, or a version without this door.
        } catch (RuntimeException e) {
            Log.w(TAG, method + " failed", e);
            return null;
        }
    }

    private void check(String call, Bundle answer) {
        String code = answer == null ? "not_installed" : answer.getString("reply", "");
        if ("ok".equals(code)) return;
        if (debug) Log.w(TAG, call + ": " + code);
        ProblemListener l = problems;
        if (l != null) l.onProblem(call, code);
    }

    private static Bundle bundle(Map<String, ?> values) {
        Bundle inner = new Bundle();
        for (Map.Entry<String, ?> e : values.entrySet()) inner.putString(e.getKey(), text(e.getValue()));
        Bundle b = new Bundle();
        b.putBundle("values", inner);
        return b;
    }

    /** The way a value travels. */
    static String text(Object value) {
        if (value == null) return "";
        if (value instanceof Boolean) return (Boolean) value ? "1" : "0";
        if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) return "";
            return new java.math.BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
        }
        return value.toString();
    }
}
