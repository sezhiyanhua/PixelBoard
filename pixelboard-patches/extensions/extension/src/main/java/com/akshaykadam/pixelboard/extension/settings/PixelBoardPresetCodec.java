/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Portable preset share-code encoder/decoder (PB1:<base64url(gzip(json))>).
 * Captures Gboard and PixelBoard preferences with exact value types so users can
 * back up, migrate across PixelBoard updates, or share their keyboard setup.
 */
package com.akshaykadam.pixelboard.extension.settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class PixelBoardPresetCodec {
    public static final String PREFIX = "PB1:";
    public static final int FORMAT_VERSION = 1;

    public static final String STORE_GBOARD_DE = "gboard_de";
    public static final String STORE_PATCHES = "patches";
    public static final String STORE_WRITING = "writing";

    private static final int MAX_STRING_VALUE_LEN = 8192;
    private static final int MAX_DECOMPRESSED_BYTES = 512 * 1024;
    private static final int MAX_ENCODED_LENGTH = 1024 * 1024;

    private static final String[] ALWAYS_INCLUDE_SUBSTRINGS = {
            "enabled_input_method",
            "active_input_method",
            "current_input_method",
            "multilingual",
            "additional_keyboard_theme",
            "keyboard_theme",
            "enable_key_border",
            "enable_rounded_keys",
            "keyboard_height",
            "height_ratio",
            "keyboard_mode",
            "one_handed",
            "split_keyboard",
            "enable_jetson",
            "dictation_type",
            "enable_enhanced_voice_typing",
            "seamless_voice_typing",
            "pref_key_rambler",
            "enable_scrub_delete",
            "enable_scrub_move",
            "enable_gesture_input",
            "enable_number_row",
            "enable_vibrate_on_keypress",
            "vibration_duration_on_keypress",
            "enable_sound_on_keypress",
            "sound_volume_on_keypress",
            "enable_popup_on_keypress",
            "access_points_showing_order",
            "access_point_on_power_key",
            "access_points_count_on_bar",
            "fuzzy_pinyin",
            "chinese_",
            "pinyin_",
            "zhuyin_",
            "shuangpin"
    };

    private static final String[] EXCLUDE_SUBSTRINGS = {
            "timestamp",
            "_time_ms",
            "_last_",
            "last_check",
            "last_sync",
            "shown_count",
            "click_count",
            "tooltip",
            "onboarding",
            "promo",
            "banner",
            "migrated",
            "migration",
            "phenotype",
            "superpacks",
            "metrics",
            "crash_",
            "first_run",
            "has_shown",
            "notice_",
            "cache_",
            "download_",
            "retry_",
            "workmanager",
            "debug_audio",
            "device_id",
            "installation_id",
            "session_",
            "recent_",
            "history_",
            "learned_",
            "update_check",
            "cached_release"
    };

    private static final String[] INCLUDE_GENERAL_PREFIXES = {
            "enable_",
            "pref_",
            "show_",
            "auto_",
            "gesture_",
            "glide_",
            "scrub_",
            "vibrate",
            "vibration",
            "sound_",
            "volume_",
            "long_press",
            "popup_",
            "number_row",
            "emoji_",
            "clipboard",
            "access_point",
            "toolbar",
            "undo",
            "writing_tools",
            "correction",
            "capitalize",
            "double_space",
            "language",
            "ime_",
            "theme",
            "voice",
            "dictation",
            "rambler",
            "speech"
    };

    public static final class PresetSummary {
        public final int totalEntries;
        public final int gboardEntries;
        public final int patchEntries;
        public final int writingEntries;
        public final boolean hasLanguages;
        public final boolean hasTheme;
        public final boolean hasHeight;
        public final boolean hasExpressive;
        public final boolean hasVoice;

        PresetSummary(int gboardEntries, int patchEntries, int writingEntries,
                boolean hasLanguages, boolean hasTheme, boolean hasHeight,
                boolean hasExpressive, boolean hasVoice) {
            this.gboardEntries = gboardEntries;
            this.patchEntries = patchEntries;
            this.writingEntries = writingEntries;
            this.totalEntries = gboardEntries + patchEntries + writingEntries;
            this.hasLanguages = hasLanguages;
            this.hasTheme = hasTheme;
            this.hasHeight = hasHeight;
            this.hasExpressive = hasExpressive;
            this.hasVoice = hasVoice;
        }
    }

    public static final class PresetBundle {
        public final int version;
        public final Map<String, Map<String, Object>> stores;
        public final PresetSummary summary;

        public PresetBundle(int version, Map<String, Map<String, Object>> stores) {
            this.version = version;
            Map<String, Map<String, Object>> safe = new LinkedHashMap<String, Map<String, Object>>();
            if (stores != null) {
                for (Map.Entry<String, Map<String, Object>> e : stores.entrySet()) {
                    safe.put(e.getKey(), Collections.unmodifiableMap(
                            new LinkedHashMap<String, Object>(e.getValue())));
                }
            }
            this.stores = Collections.unmodifiableMap(safe);
            this.summary = computeSummary(this.stores);
        }
    }

    private PixelBoardPresetCodec() {
    }

    public static boolean shouldIncludeGboardKey(String key, Object value) {
        if (key == null || key.isEmpty() || value == null) {
            return false;
        }
        if (value instanceof String && ((String) value).length() > MAX_STRING_VALUE_LEN) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        if (isSensitiveKey(lower)) {
            return false;
        }
        for (String always : ALWAYS_INCLUDE_SUBSTRINGS) {
            if (lower.contains(always)) {
                return true;
            }
        }
        for (String excluded : EXCLUDE_SUBSTRINGS) {
            if (lower.contains(excluded)) {
                return false;
            }
        }
        for (String prefix : INCLUDE_GENERAL_PREFIXES) {
            if (lower.startsWith(prefix) || lower.contains("_" + prefix)) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldIncludeExtensionKey(String key, Object value) {
        if (key == null || key.isEmpty() || value == null) {
            return false;
        }
        if (value instanceof String && ((String) value).length() > MAX_STRING_VALUE_LEN) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        return !isSensitiveKey(lower)
                && !lower.contains("timestamp")
                && !lower.contains("last_check")
                && !lower.contains("cached_release")
                && !lower.contains("crash_");
    }

    private static boolean isSensitiveKey(String lower) {
        return lower.contains("token") || lower.contains("password")
                || lower.contains("credential") || lower.contains("secret")
                || lower.contains("api_key") || lower.contains("apikey")
                || lower.contains("account") || lower.contains("personal")
                || lower.contains("clipboard_content") || lower.contains("clipboard_text");
    }

    public static String encode(
            Map<String, ?> gboardDeRaw,
            Map<String, ?> patchesRaw,
            Map<String, ?> writingRaw) throws IOException {
        Map<String, Map<String, Object>> filtered = new LinkedHashMap<String, Map<String, Object>>();
        filtered.put(STORE_GBOARD_DE, filterStore(gboardDeRaw, true));
        filtered.put(STORE_PATCHES, filterStore(patchesRaw, false));
        filtered.put(STORE_WRITING, filterStore(writingRaw, false));

        try {
            JSONObject root = new JSONObject();
            root.put("v", FORMAT_VERSION);
            JSONObject storesObj = new JSONObject();
            for (Map.Entry<String, Map<String, Object>> storeEntry : filtered.entrySet()) {
                JSONObject storeJson = new JSONObject();
                for (Map.Entry<String, Object> kv : storeEntry.getValue().entrySet()) {
                    JSONArray typed = encodeTypedValue(kv.getValue());
                    if (typed != null) {
                        storeJson.put(kv.getKey(), typed);
                    }
                }
                storesObj.put(storeEntry.getKey(), storeJson);
            }
            root.put("stores", storesObj);
            byte[] jsonBytes = root.toString().getBytes(StandardCharsets.UTF_8);
            byte[] compressed = gzip(jsonBytes);
            String b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed);
            return PREFIX + b64;
        } catch (JSONException e) {
            throw new IOException("Failed to serialize preset JSON", e);
        }
    }

    public static PresetBundle decode(String rawInput) throws IllegalArgumentException {
        if (rawInput == null) {
            throw new IllegalArgumentException("Preset code is empty");
        }
        if (rawInput.length() > MAX_ENCODED_LENGTH) {
            throw new IllegalArgumentException("Preset code is too large");
        }
        String cleaned = stripWhitespace(rawInput);
        if (!cleaned.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Preset code must start with " + PREFIX);
        }
        String payload = cleaned.substring(PREFIX.length());
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("Preset code payload is empty");
        }
        byte[] compressed;
        try {
            compressed = Base64.getUrlDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid Base64 encoding in preset code", e);
        }
        byte[] jsonBytes;
        try {
            jsonBytes = gunzipLimited(compressed, MAX_DECOMPRESSED_BYTES);
        } catch (IOException e) {
            throw new IllegalArgumentException("Corrupt or truncated preset code", e);
        }
        try {
            JSONObject root = new JSONObject(new String(jsonBytes, StandardCharsets.UTF_8));
            int version = root.optInt("v", -1);
            if (version != FORMAT_VERSION) {
                throw new IllegalArgumentException("Unsupported preset version: " + version);
            }
            JSONObject storesObj = root.optJSONObject("stores");
            if (storesObj == null) {
                throw new IllegalArgumentException("Missing stores object in preset code");
            }
            Map<String, Map<String, Object>> stores = new LinkedHashMap<String, Map<String, Object>>();
            Iterator<String> storeKeys = storesObj.keys();
            while (storeKeys.hasNext()) {
                String storeName = storeKeys.next();
                if (!STORE_GBOARD_DE.equals(storeName)
                        && !STORE_PATCHES.equals(storeName)
                        && !STORE_WRITING.equals(storeName)) {
                    continue;
                }
                JSONObject storeJson = storesObj.optJSONObject(storeName);
                if (storeJson == null) {
                    continue;
                }
                Map<String, Object> entries = new LinkedHashMap<String, Object>();
                Iterator<String> keys = storeJson.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    JSONArray typed = storeJson.optJSONArray(key);
                    Object decoded = decodeTypedValue(typed);
                    if (STORE_GBOARD_DE.equals(storeName)
                            ? shouldIncludeGboardKey(key, decoded)
                            : shouldIncludeExtensionKey(key, decoded)) {
                        entries.put(key, decoded);
                    }
                }
                stores.put(storeName, entries);
            }
            return new PresetBundle(version, stores);
        } catch (JSONException e) {
            throw new IllegalArgumentException("Invalid JSON inside preset code", e);
        }
    }

    public static PresetSummary summarizeRaw(
            Map<String, ?> gboardDeRaw,
            Map<String, ?> patchesRaw,
            Map<String, ?> writingRaw) {
        Map<String, Map<String, Object>> filtered = new LinkedHashMap<String, Map<String, Object>>();
        filtered.put(STORE_GBOARD_DE, filterStore(gboardDeRaw, true));
        filtered.put(STORE_PATCHES, filterStore(patchesRaw, false));
        filtered.put(STORE_WRITING, filterStore(writingRaw, false));
        return computeSummary(filtered);
    }

    private static Map<String, Object> filterStore(Map<String, ?> raw, boolean isGboardStore) {
        Map<String, Object> out = new TreeMap<String, Object>();
        if (raw == null) {
            return out;
        }
        for (Map.Entry<String, ?> entry : raw.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (!isSupportedValue(value)) {
                continue;
            }
            boolean keep = isGboardStore
                    ? shouldIncludeGboardKey(key, value)
                    : shouldIncludeExtensionKey(key, value);
            if (keep) {
                out.put(key, value);
            }
        }
        return out;
    }

    private static boolean isSupportedValue(Object value) {
        if (value instanceof Boolean
                || value instanceof Integer
                || value instanceof Long
                || value instanceof Float
                || value instanceof String) {
            return true;
        }
        if (value instanceof Set<?>) {
            for (Object elem : (Set<?>) value) {
                if (!(elem instanceof String)) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private static JSONArray encodeTypedValue(Object value) throws JSONException {
        JSONArray arr = new JSONArray();
        if (value instanceof Boolean) {
            arr.put("b");
            arr.put(((Boolean) value).booleanValue());
            return arr;
        }
        if (value instanceof Integer) {
            arr.put("i");
            arr.put(((Integer) value).intValue());
            return arr;
        }
        if (value instanceof Long) {
            arr.put("l");
            arr.put(((Long) value).longValue());
            return arr;
        }
        if (value instanceof Float) {
            arr.put("f");
            arr.put(Float.toString(((Float) value).floatValue()));
            return arr;
        }
        if (value instanceof String) {
            arr.put("s");
            arr.put((String) value);
            return arr;
        }
        if (value instanceof Set<?>) {
            arr.put("ss");
            JSONArray setArr = new JSONArray();
            for (Object item : (Set<?>) value) {
                if (item instanceof String) {
                    setArr.put((String) item);
                }
            }
            arr.put(setArr);
            return arr;
        }
        return null;
    }

    private static Object decodeTypedValue(JSONArray arr) throws JSONException {
        if (arr == null || arr.length() < 2) {
            return null;
        }
        String type = arr.optString(0, "");
        if ("b".equals(type)) {
            return Boolean.valueOf(arr.getBoolean(1));
        }
        if ("i".equals(type)) {
            return Integer.valueOf(arr.getInt(1));
        }
        if ("l".equals(type)) {
            return Long.valueOf(arr.getLong(1));
        }
        if ("f".equals(type)) {
            return Float.valueOf(Float.parseFloat(arr.getString(1)));
        }
        if ("s".equals(type)) {
            return arr.getString(1);
        }
        if ("ss".equals(type)) {
            JSONArray setArr = arr.optJSONArray(1);
            if (setArr == null) {
                return null;
            }
            Set<String> set = new LinkedHashSet<String>();
            for (int i = 0; i < setArr.length(); i++) {
                set.add(setArr.getString(i));
            }
            return set;
        }
        return null;
    }

    private static PresetSummary computeSummary(Map<String, Map<String, Object>> stores) {
        Map<String, Object> gb = stores.get(STORE_GBOARD_DE);
        Map<String, Object> pa = stores.get(STORE_PATCHES);
        Map<String, Object> wr = stores.get(STORE_WRITING);
        int gCount = gb == null ? 0 : gb.size();
        int pCount = pa == null ? 0 : pa.size();
        int wCount = wr == null ? 0 : wr.size();

        boolean hasLanguages = hasKeyMatching(gb, "enabled_input_method", "language", "multilingual");
        boolean hasTheme = hasKeyMatching(gb, "theme", "enable_key_border", "enable_rounded_keys");
        boolean hasHeight = hasKeyMatching(gb, "height", "one_handed", "keyboard_mode");
        boolean hasExpressive = hasKeyMatching(pa, "expressive_look");
        boolean hasVoice = hasKeyMatching(gb, "jetson", "dictation", "voice")
                || hasKeyMatching(pa, "voice", "rambler");

        return new PresetSummary(
                gCount, pCount, wCount, hasLanguages, hasTheme, hasHeight, hasExpressive, hasVoice);
    }

    private static boolean hasKeyMatching(Map<String, Object> map, String... needles) {
        if (map == null || map.isEmpty()) {
            return false;
        }
        for (String key : map.keySet()) {
            String lower = key.toLowerCase(Locale.ROOT);
            for (String needle : needles) {
                if (lower.contains(needle)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String stripWhitespace(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static byte[] gzip(byte[] input) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gos = new GZIPOutputStream(baos)) {
            gos.write(input);
        }
        return baos.toByteArray();
    }

    private static byte[] gunzipLimited(byte[] input, int maxBytes) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int total = 0;
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(input))) {
            int n;
            while ((n = gis.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("Preset payload exceeds size limit");
                }
                baos.write(buf, 0, n);
            }
        }
        return baos.toByteArray();
    }
}
