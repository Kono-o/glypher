package dev.glypher.connect;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Lets Glypher find your app, and hears from it when the user allows your app or switches it off. The
 * message carries nothing: the library asks Glypher itself what changed.
 */
public final class PlugReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) { Glypher.connect(context).accessChanged(); }
}
