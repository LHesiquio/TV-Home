package com.bumbu.tvhome;

import android.app.Notification;
import android.app.PendingIntent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Keeps a tiny snapshot of the user's clearable notifications so the bell
 * button in the launcher can show them in its own glass panel, open them or
 * dismiss them.
 *
 * The service only exists while the user has granted "Notification access"
 * to TV Home; it does no network or disk I/O.
 */
public class TvHomeNotificationListener extends NotificationListenerService {

    static final class Entry {
        final String key;
        final String pkg;
        final String title;
        final String text;
        final long time;
        final PendingIntent content;

        Entry(String key, String pkg, String title, String text, long time, PendingIntent content) {
            this.key = key;
            this.pkg = pkg;
            this.title = title;
            this.text = text;
            this.time = time;
            this.content = content;
        }
    }

    private static final int MAX_ENTRIES = 24;
    private static final Object LOCK = new Object();
    private static final List<Entry> ENTRIES = new ArrayList<Entry>();
    private static volatile TvHomeNotificationListener instance;
    private static volatile boolean connected;

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
        connected = true;
        rebuild();
    }

    @Override
    public void onListenerDisconnected() {
        if (instance == this) instance = null;
        connected = false;
        synchronized (LOCK) {
            ENTRIES.clear();
        }
        super.onListenerDisconnected();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        rebuild();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        rebuild();
    }

    static boolean isConnected() {
        return connected;
    }

    static List<Entry> snapshot() {
        synchronized (LOCK) {
            return new ArrayList<Entry>(ENTRIES);
        }
    }

    /** Dismisses a single notification (the system removes it and calls back). */
    static void dismiss(String key) {
        TvHomeNotificationListener s = instance;
        if (s == null || key == null) return;
        try {
            s.cancelNotification(key);
        } catch (Exception ignored) {
        }
    }

    /** Dismisses every clearable notification currently in the snapshot. */
    static void dismissAll() {
        TvHomeNotificationListener s = instance;
        if (s == null) return;
        List<Entry> list = snapshot();
        for (Entry e : list) {
            try {
                s.cancelNotification(e.key);
            } catch (Exception ignored) {
            }
        }
    }

    private void rebuild() {
        List<Entry> fresh = new ArrayList<Entry>();
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    if (sbn == null || sbn.getNotification() == null) continue;
                    if (getPackageName().equals(sbn.getPackageName())) continue;
                    Notification n = sbn.getNotification();
                    int flags = n.flags;
                    // group summaries and ongoing/foreground services are noise here
                    if ((flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                    if ((flags & Notification.FLAG_ONGOING_EVENT) != 0) continue;
                    Bundle extras = n.extras;
                    if (extras == null) continue;
                    CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
                    CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
                    if (text == null || text.length() == 0) {
                        text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                    }
                    if (title == null || title.length() == 0) {
                        title = extras.getCharSequence(Notification.EXTRA_TITLE_BIG);
                    }
                    String t = title == null ? "" : title.toString().trim();
                    String b = text == null ? "" : text.toString().trim();
                    if (t.length() == 0 && b.length() == 0) continue;
                    if (t.length() == 0) t = sbn.getPackageName();
                    fresh.add(new Entry(sbn.getKey(), sbn.getPackageName(), t, b,
                            sbn.getPostTime(), n.contentIntent));
                }
            }
        } catch (Exception ignored) {
        }
        Collections.sort(fresh, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return Long.compare(b.time, a.time);
            }
        });
        if (fresh.size() > MAX_ENTRIES) {
            fresh = new ArrayList<Entry>(fresh.subList(0, MAX_ENTRIES));
        }
        synchronized (LOCK) {
            ENTRIES.clear();
            ENTRIES.addAll(fresh);
        }
    }
}
