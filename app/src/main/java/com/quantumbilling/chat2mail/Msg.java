package com.quantumbilling.chat2mail;

/** One chat message read from a notification. */
public final class Msg {
    public String app = "", appLabel = "", chat = "", sender = "", text = "";
    public boolean group;
    public long time;

    public boolean hasLink() {
        String t = text.toLowerCase();
        return t.contains("http://") || t.contains("https://") || t.contains("www.") || t.matches("(?s).*\\b[a-z0-9-]+\\.(com|net|org|io|me|ly|co|info|app|link)\\b.*");
    }

    /** "Group › Sender" for groups, otherwise the sender. */
    public String from() { return group && !chat.isEmpty() ? chat + " › " + sender : sender; }
}
