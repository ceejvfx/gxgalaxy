package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AI Chat (Wave 4): a plain chat page that talks to an
 * OpenAI-compatible chat endpoint with THE USER'S OWN API
 * key. No key ships with the app, nothing is proxied
 * through any server of ours — the phone calls the endpoint
 * the user typed, with the key the user pasted, and both
 * live only in the app's private storage on that phone
 * (the key is also excluded from Gx Galaxy backups by
 * name — see BackupData).
 *
 * This class is the pure half: endpoint validation and
 * normalisation, the request body, and the response
 * reading. The HTTP itself is MainActivity's job.
 */
public final class AiChat {

    /** The endpoint a fresh page suggests (OpenAI's); the
     *  user can replace it with any compatible provider's. */
    public static final String DEFAULT_ENDPOINT =
            "https://api.openai.com/v1/chat/completions";
    public static final String DEFAULT_MODEL = "gpt-4o-mini";

    public static final class Msg {
        public final String role;   // "user" or "assistant"
        public final String text;

        public Msg(String role, String text) {
            this.role = role == null ? "user" : role;
            this.text = text == null ? "" : text;
        }
    }

    private AiChat() {
    }

    /**
     * Validates an endpoint the user typed: an http(s) URL
     * with a host, no spaces, short enough to be real.
     * Returns the cleaned URL, or null when it cannot be
     * one. (http is allowed — a local model server on the
     * user's own network is a legitimate endpoint; the page
     * notes that http sends the key unencrypted.)
     */
    public static String cleanEndpoint(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty() || s.length() > 300) return null;
        if (!s.startsWith("https://") && !s.startsWith("http://")) {
            return null;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c <= ' ' || c == '"' || c == '\'') return null;
        }
        int hostStart = s.indexOf("://") + 3;
        int hostEnd = s.indexOf('/', hostStart);
        String host = hostEnd < 0 ? s.substring(hostStart)
                : s.substring(hostStart, hostEnd);
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        if (host.isEmpty() || !host.contains(".")) {
            // A bare "localhost" is a real local endpoint.
            if (!host.equals("localhost")) return null;
        }
        return s;
    }

    /** A model name: a short plain token. */
    public static String cleanModel(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty() || s.length() > 80) return null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-'
                    || c == '_' || c == ':' || c == '/';
            if (!ok) return null;
        }
        return s;
    }

    /** A usable key is simply non-empty text without
     *  whitespace inside it. */
    public static boolean keyUsable(String key) {
        if (key == null) return false;
        String s = key.trim();
        if (s.length() < 8 || s.length() > 512) return false;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) <= ' ') return false;
        }
        return true;
    }

    /** The chat-completions request body for a conversation. */
    public static String requestJson(String model, List<Msg> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"model\":").append(MiniJson.quote(model));
        sb.append(",\"messages\":[");
        if (messages != null) {
            for (int i = 0; i < messages.size(); i++) {
                Msg m = messages.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"role\":").append(MiniJson.quote(m.role));
                sb.append(",\"content\":").append(MiniJson.quote(m.text));
                sb.append('}');
            }
        }
        sb.append("]}");
        return sb.toString();
    }

    /**
     * The assistant's reply text out of a chat-completions
     * response, or null when the response does not carry
     * one (an error body, a refusal shape, garbage). An
     * API error message, when present, is returned through
     * {@link #errorOf} instead — the caller checks that
     * first.
     */
    public static String replyOf(String responseJson) {
        Object root = safeParse(responseJson);
        Map<String, Object> m = MiniJson.asObject(root);
        if (m == null) return null;
        Object choices = m.get("choices");
        if (!(choices instanceof List) || ((List<?>) choices).isEmpty()) {
            return null;
        }
        Map<String, Object> first =
                MiniJson.asObject(((List<?>) choices).get(0));
        if (first == null) return null;
        Map<String, Object> message =
                MiniJson.asObject(first.get("message"));
        if (message == null) return null;
        Object content = message.get("content");
        if (!(content instanceof String)) return null;
        String text = ((String) content).trim();
        return text.isEmpty() ? null : text;
    }

    /** The API's own error message from a response body,
     *  or null when there is none. */
    public static String errorOf(String responseJson) {
        Object root = safeParse(responseJson);
        Map<String, Object> m = MiniJson.asObject(root);
        if (m == null) return null;
        Map<String, Object> err = MiniJson.asObject(m.get("error"));
        if (err == null) return null;
        Object msg = err.get("message");
        return msg instanceof String && !((String) msg).isEmpty()
                ? (String) msg : null;
    }

    private static Object safeParse(String json) {
        if (json == null) return null;
        try {
            return MiniJson.parse(json);
        } catch (Throwable bad) {
            return null;
        }
    }

    /** A conversation kept to a sane size: the newest
     *  maxMessages messages survive (the API bills by the
     *  word; a booster chat has no business sending a novel). */
    public static List<Msg> trimmed(List<Msg> messages, int maxMessages) {
        List<Msg> out = new ArrayList<>();
        if (messages == null) return out;
        int from = Math.max(0, messages.size() - Math.max(1, maxMessages));
        for (int i = from; i < messages.size(); i++) out.add(messages.get(i));
        return out;
    }
}
