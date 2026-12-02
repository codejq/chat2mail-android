package com.quantumbilling.chat2mail;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Forwarding rules and the forwarding log (kept on the device only). */
public final class Db extends SQLiteOpenHelper {
    public static final String PENDING = "pending", SENT = "sent", FAILED = "failed";
    public static final String CHAT_ANY = "any", CHAT_PERSONAL = "personal", CHAT_GROUP = "group";
    private static final int KEEP_LOG = 300;
    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) { super(c, "chat2mail.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rules(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, sender TEXT, grp TEXT, text TEXT, link INTEGER DEFAULT 0, chat TEXT DEFAULT 'any', email TEXT, enabled INTEGER DEFAULT 1)");
        db.execSQL("CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, app TEXT, chat TEXT, sender TEXT, grp INTEGER, body TEXT, email TEXT, status TEXT, error TEXT, attempts INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE seen(k TEXT PRIMARY KEY, time INTEGER)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) { }

    // ---- rules ----
    public static final class Rule {
        public long id; public String name = "", sender = "", grp = "", text = "", email = "", chat = CHAT_ANY;
        public boolean link, enabled = true;

        /** Every filled-in condition must match. Commas = any of these words. */
        public boolean matches(Msg m) {
            if (!enabled) return false;
            if (CHAT_GROUP.equals(chat) && !m.group) return false;
            if (CHAT_PERSONAL.equals(chat) && m.group) return false;
            if (link && !m.hasLink()) return false;
            if (!grp.trim().isEmpty() && (!m.group || !contains(m.chat, grp))) return false;
            return contains(m.sender, sender) && contains(m.text, text);
        }

        static boolean contains(String value, String patterns) {
            if (patterns == null || patterns.trim().isEmpty()) return true;
            String v = value == null ? "" : value.toLowerCase();
            for (String p : patterns.split(",")) {
                String t = p.trim().toLowerCase();
                if (!t.isEmpty() && v.contains(t)) return true;
            }
            return false;
        }
    }

    public List<Rule> rules() {
        List<Rule> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,name,sender,grp,text,link,chat,email,enabled FROM rules ORDER BY id", null)) {
            while (c.moveToNext()) {
                Rule r = new Rule();
                r.id = c.getLong(0); r.name = c.getString(1); r.sender = c.getString(2); r.grp = c.getString(3);
                r.text = c.getString(4); r.link = c.getInt(5) == 1; r.chat = c.getString(6); r.email = c.getString(7); r.enabled = c.getInt(8) == 1;
                out.add(r);
            }
        }
        return out;
    }

    public void saveRule(Rule r) {
        ContentValues v = new ContentValues();
        v.put("name", r.name); v.put("sender", r.sender); v.put("grp", r.grp); v.put("text", r.text);
        v.put("link", r.link ? 1 : 0); v.put("chat", r.chat); v.put("email", r.email); v.put("enabled", r.enabled ? 1 : 0);
        if (r.id == 0) r.id = getWritableDatabase().insert("rules", null, v);
        else getWritableDatabase().update("rules", v, "id=?", new String[]{String.valueOf(r.id)});
    }

    public void deleteRule(long id) { getWritableDatabase().delete("rules", "id=?", new String[]{String.valueOf(id)}); }

    // ---- duplicate protection: chat apps re-post the same messages ----
    public boolean firstTime(String key) {
        ContentValues v = new ContentValues();
        v.put("k", key); v.put("time", System.currentTimeMillis());
        boolean fresh = getWritableDatabase().insertWithOnConflict("seen", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1;
        if (fresh) getWritableDatabase().execSQL("DELETE FROM seen WHERE time < " + (System.currentTimeMillis() - 3L * 24 * 3600 * 1000));
        return fresh;
    }

    // ---- log ----
    public static final class Entry {
        public long id, time; public String app, chat, sender, body, email, status, error; public boolean group; public int attempts;
        public String from() { return group && chat != null && !chat.isEmpty() ? chat + " › " + sender : sender; }
    }

    public long addPending(Msg m, String email) {
        ContentValues v = new ContentValues();
        v.put("time", m.time); v.put("app", m.appLabel); v.put("chat", m.chat); v.put("sender", m.sender);
        v.put("grp", m.group ? 1 : 0); v.put("body", m.text); v.put("email", email); v.put("status", PENDING);
        long id = getWritableDatabase().insert("log", null, v);
        getWritableDatabase().execSQL("DELETE FROM log WHERE id NOT IN (SELECT id FROM log ORDER BY id DESC LIMIT " + KEEP_LOG + ")");
        return id;
    }

    public void setStatus(long id, String status, String error) {
        getWritableDatabase().execSQL("UPDATE log SET status=?, error=?, attempts=attempts+1 WHERE id=?", new Object[]{status, error, id});
    }

    public void retryFailed() { getWritableDatabase().execSQL("UPDATE log SET status='pending' WHERE status='failed'"); }

    public void clearLog() { getWritableDatabase().delete("log", null, null); }

    public List<Entry> log(String onlyStatus, int limit) {
        List<Entry> out = new ArrayList<>();
        String where = onlyStatus == null ? "" : " WHERE status='" + onlyStatus + "'";
        String order = onlyStatus == null ? " ORDER BY id DESC" : " ORDER BY id";
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,time,app,chat,sender,grp,body,email,status,error,attempts FROM log" + where + order + " LIMIT " + limit, null)) {
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.id = c.getLong(0); e.time = c.getLong(1); e.app = c.getString(2); e.chat = c.getString(3); e.sender = c.getString(4);
                e.group = c.getInt(5) == 1; e.body = c.getString(6); e.email = c.getString(7); e.status = c.getString(8);
                e.error = c.getString(9); e.attempts = c.getInt(10);
                out.add(e);
            }
        }
        return out;
    }

    public int count(String status) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM log WHERE status=?", new String[]{status})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }
}
