package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The game bar's music playlist (v0.8): audio files the user
 * picked once (SAF, in Settings) and then plays from inside
 * the bar during sessions — play / pause / next / previous
 * without leaving the game.
 *
 * State is a small JSON document over the same Kv store as
 * everything else: the picked URIs + titles and the current
 * index. URIs are content:// strings from the document
 * picker; the app keeps the read permission when picking,
 * so the list survives restarts. Pure logic — the player
 * itself (MediaPlayer) is the Android side's business.
 */
public final class Playlist {

    private static final String KEY = "playlist";

    public static final class Entry {
        public final String uri;
        public final String title;

        public Entry(String uri, String title) {
            this.uri = uri == null ? "" : uri;
            this.title = title == null ? "" : title;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Entry)) return false;
            Entry e = (Entry) o;
            return uri.equals(e.uri) && title.equals(e.title);
        }

        @Override
        public int hashCode() {
            return Objects.hash(uri, title);
        }
    }

    private final List<Entry> items = new ArrayList<>();
    private int index = -1;

    public List<Entry> items() {
        return items;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int size() {
        return items.size();
    }

    /** Current position, or -1 when the list is empty. */
    public int index() {
        return items.isEmpty() ? -1 : index;
    }

    public Entry current() {
        int i = index();
        return i < 0 ? null : items.get(i);
    }

    public void add(String uri, String title) {
        items.add(new Entry(uri, title));
        if (index < 0) index = 0;
    }

    /** Removes an entry; the current index follows the same
     *  song where it can, and clamps into the list. */
    public void removeAt(int i) {
        if (i < 0 || i >= items.size()) return;
        items.remove(i);
        if (items.isEmpty()) {
            index = -1;
        } else if (i < index) {
            index--;
        } else if (index >= items.size()) {
            index = items.size() - 1;
        }
    }

    public void setIndex(int i) {
        if (items.isEmpty()) {
            index = -1;
        } else {
            index = Math.max(0, Math.min(items.size() - 1, i));
        }
    }

    /** Advances with wrap-around; returns the new index. */
    public int next() {
        if (items.isEmpty()) return -1;
        index = (index + 1) % items.size();
        return index;
    }

    /** Steps back with wrap-around; returns the new index. */
    public int prev() {
        if (items.isEmpty()) return -1;
        index = (index - 1 + items.size()) % items.size();
        return index;
    }

    public void clear() {
        items.clear();
        index = -1;
    }

    // Persistence ------------------------------------------------

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"items\":[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            Entry e = items.get(i);
            sb.append("{\"u\":").append(MiniJson.quote(e.uri))
                    .append(",\"t\":").append(MiniJson.quote(e.title))
                    .append('}');
        }
        sb.append("],\"index\":").append(items.isEmpty() ? -1 : index);
        sb.append('}');
        return sb.toString();
    }

    public static Playlist fromJson(String json) {
        Playlist p = new Playlist();
        Object root = null;
        if (json != null) {
            try {
                root = MiniJson.parse(json);
            } catch (Throwable bad) {
                root = null;
            }
        }
        if (!(root instanceof Map)) return p;
        Map<?, ?> m = (Map<?, ?>) root;
        Object raw = m.get("items");
        if (raw instanceof List) {
            for (Object o : (List<?>) raw) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> e = (Map<?, ?>) o;
                Object u = e.get("u");
                Object t = e.get("t");
                if (u instanceof String && !((String) u).isEmpty()) {
                    p.items.add(new Entry((String) u,
                            t instanceof String ? (String) t : ""));
                }
            }
        }
        Object idx = m.get("index");
        long want = idx instanceof Number ? ((Number) idx).longValue() : 0;
        if (p.items.isEmpty()) {
            p.index = -1;
        } else {
            p.index = (int) Math.max(0, Math.min(p.items.size() - 1, want));
        }
        return p;
    }

    public static Playlist load(GameStore.Kv kv) {
        return fromJson(kv == null ? null : kv.get(KEY));
    }

    public void save(GameStore.Kv kv) {
        if (kv != null) kv.put(KEY, toJson());
    }
}
