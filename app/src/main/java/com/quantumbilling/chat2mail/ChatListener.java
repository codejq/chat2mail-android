package com.quantumbilling.chat2mail;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import androidx.core.app.NotificationCompat;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads notifications from WhatsApp / WhatsApp Business only (all other apps are ignored)
 * and queues an email for every new message that matches the user's rules.
 * Event-driven: Android calls it when a notification arrives, nothing runs in between.
 */
public class ChatListener extends NotificationListenerService {
    static final String WHATSAPP = "com.whatsapp", BUSINESS = "com.whatsapp.w4b";

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        // Debug builds also accept "adb shell cmd notification post" (for the emulator demo).
        boolean demo = BuildConfig.DEBUG && "com.android.shell".equals(pkg);
        if (!WHATSAPP.equals(pkg) && !BUSINESS.equals(pkg) && !demo) return;
        Prefs prefs = new Prefs(this);
        if (!prefs.enabled()) return;
        if (WHATSAPP.equals(pkg) && !prefs.appWhatsApp()) return;
        if (BUSINESS.equals(pkg) && !prefs.appBusiness()) return;
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;   // "5 messages from 2 chats"
        String label = BUSINESS.equals(pkg) ? "WhatsApp Business" : "WhatsApp";

        NotificationCompat.MessagingStyle style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n);
        Db db = Db.get(this);
        boolean any = false;
        if (style != null && !style.getMessages().isEmpty()) {
            boolean group = style.isGroupConversation();
            CharSequence conv = style.getConversationTitle();
            List<NotificationCompat.MessagingStyle.Message> list = style.getMessages();
            for (NotificationCompat.MessagingStyle.Message m : list) {
                Msg msg = new Msg();
                msg.app = pkg; msg.appLabel = label; msg.group = group;
                msg.chat = conv == null ? "" : strip(conv.toString());
                msg.sender = m.getPerson() != null && m.getPerson().getName() != null ? m.getPerson().getName().toString()
                        : (group ? "" : msg.chat);
                if (!group && msg.sender.isEmpty()) msg.sender = str(n.extras, Notification.EXTRA_TITLE);
                msg.text = m.getText() == null ? "" : m.getText().toString();
                msg.time = m.getTimestamp() > 0 ? m.getTimestamp() : sbn.getPostTime();
                any |= handle(db, prefs, msg);
            }
        } else {
            Bundle x = n.extras;
            Msg msg = new Msg();
            msg.app = pkg; msg.appLabel = label;
            String title = str(x, Notification.EXTRA_TITLE);
            msg.text = str(x, Notification.EXTRA_BIG_TEXT).isEmpty() ? str(x, Notification.EXTRA_TEXT) : str(x, Notification.EXTRA_BIG_TEXT);
            // Older style: "Group name: Sender"
            int i = title.indexOf(": ");
            if (i > 0) { msg.group = true; msg.chat = title.substring(0, i); msg.sender = title.substring(i + 2); }
            else msg.sender = title;
            msg.time = sbn.getPostTime();
            if (!msg.text.isEmpty() && !msg.sender.isEmpty()) any |= handle(db, prefs, msg);
        }
        if (any) SendWorker.enqueue(this);
    }

    private static String str(Bundle b, String k) { CharSequence s = b.getCharSequence(k); return s == null ? "" : s.toString(); }

    /** WhatsApp adds " (3 messages)" to titles. */
    private static String strip(String s) { return s.replaceAll("\\s*\\(\\d+ [^)]*\\)$", "").trim(); }

    private static boolean handle(Db db, Prefs prefs, Msg m) {
        if (m.text.trim().isEmpty()) return false;
        // Only messages from the last day, each once.
        if (System.currentTimeMillis() - m.time > 24L * 3600 * 1000) return false;
        if (!db.firstTime(m.app + "|" + m.chat + "|" + m.sender + "|" + m.time + "|" + m.text.hashCode())) return false;
        Set<String> to = new LinkedHashSet<>();
        for (Db.Rule r : db.rules()) if (r.matches(m) && !r.email.trim().isEmpty()) to.add(r.email.trim());
        if (to.isEmpty() && prefs.forwardAll() && !prefs.to().isEmpty()) to.add(prefs.to());
        for (String e : to) db.addPending(m, e);
        return !to.isEmpty();
    }
}
