package com.agy.zh;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 跨进程共享配置模型（设置页与目标进程通过 libxposed RemotePreferences 实时热同步）。
 */
public final class Prefs {
    public static final String MODULE_PKG = "io.github.pixelbrooklab.agyzhplus";
    public static final String PREFS_NAME = "agyzh_prefs";
    public static final String VERSION_NAME = "1.4.0";

    public static final String ENGINE_GOOGLE = "google";
    public static final String ENGINE_EDGE = "edge";
    public static final String ENGINE_VOLC = "volc";
    public static final String ENGINE_MYMEMORY = "mymemory";
    public static final String ENGINE_OPENAI = "openai";
    public static final String ENGINE_DEEPLX = "deeplx";
    public static final String ENGINE_DEEPL = "deepl";

    public static final String KEY_MODULE_ENABLED = "module_enabled";
    public static final String KEY_LAYOUT_HOOK = "layout_hook";
    public static final String KEY_VIEW_HOOK = "view_hook";
    public static final String KEY_AUTO_TRANSLATE = "auto_translate";
    public static final String KEY_DUMP_UNTRANSLATED = "dump_untranslated";
    public static final String KEY_ENGINE = "engine";
    public static final String KEY_API_URL = "api_url";
    public static final String KEY_API_KEY = "api_key";
    public static final String KEY_API_MODEL = "api_model";
    public static final String KEY_API_PROMPT = "api_prompt";
    public static final String KEY_MIN_LENGTH = "min_length";
    public static final String KEY_CUSTOM_DICT = "custom_dict";
    public static final String KEY_CACHE_VERSION = "cache_version";

    // Plus 气泡增强配置
    public static final String KEY_BUBBLE_KEEPALIVE = "bubble_keepalive";
    public static final String KEY_BUBBLE_KEEPALIVE_ALL_APPS = "bubble_keepalive_all_apps";
    public static final String KEY_BUBBLE_INLINE_FILES = "bubble_inline_files";
    public static final String KEY_BUBBLE_INLINE_DIFF = "bubble_inline_diff";

    public static final String DEFAULT_OPENAI_URL = "https://api.openai.com/v1/chat/completions";
    public static final String DEFAULT_OPENAI_MODEL = "gpt-4o-mini";
    public static final String DEFAULT_OPENAI_PROMPT =
            "你是专业的中文本地化翻译助手。请将输入的英文（如 AI 思考过程、软件界面或插件简介）翻译成自然、准确、简洁的简体中文。"
            + "保留代码标识符、路径、URL 和常见技术缩写（如 API、Git、MCP、SDK），不要做额外解释，仅输出最终译文。";
    public static final String DEFAULT_GOOGLE_URL = "https://translate.googleapis.com/translate_a/single";
    public static final String DEFAULT_EDGE_URL = "https://edge.microsoft.com/translate/translatetext";
    public static final String DEFAULT_VOLC_URL = "https://translate.volcengine.com/crx/translate/v1/";
    public static final String DEFAULT_MYMEMORY_URL = "https://api.mymemory.translated.net/get";
    public static final String DEFAULT_DEEPLX_URL = "http://127.0.0.1:1188/translate";
    public static final int DEFAULT_MIN_LENGTH = 12;

    public static final class Config {
        public boolean moduleEnabled = true;
        public boolean layoutHook = true;
        public boolean viewHook = true;
        public boolean autoTranslate = true;
        public boolean dumpUntranslated = false;
        public String engine = ENGINE_GOOGLE;
        public String apiUrl = "";
        public String apiKey = "";
        public String apiModel = DEFAULT_OPENAI_MODEL;
        public String apiPrompt = DEFAULT_OPENAI_PROMPT;
        public int minLength = DEFAULT_MIN_LENGTH;
        public String customDict = "";
        public long cacheVersion = 1L;

        // Plus 气泡增强配置（默认全部开启，全局通用防白屏）
        public boolean bubbleKeepAlive = true;
        public boolean bubbleKeepAliveAllApps = true;
        public boolean bubbleInlineFiles = true;
        public boolean bubbleInlineDiff = true;

        public String engineSignature() {
            return engine + "|" + apiUrl + "|" + apiModel + "|" + apiPrompt + "|" + (apiKey == null ? 0 : apiKey.hashCode());
        }
    }

    public static Config fromSharedPreferences(SharedPreferences sp) {
        Config c = new Config();
        if (sp == null) return c;
        try {
            c.moduleEnabled = sp.getBoolean(KEY_MODULE_ENABLED, true);
            c.layoutHook = sp.getBoolean(KEY_LAYOUT_HOOK, true);
            c.viewHook = sp.getBoolean(KEY_VIEW_HOOK, true);
            c.autoTranslate = sp.getBoolean(KEY_AUTO_TRANSLATE, true);
            c.dumpUntranslated = sp.getBoolean(KEY_DUMP_UNTRANSLATED, false);
            c.engine = safeStr(sp.getString(KEY_ENGINE, ENGINE_GOOGLE), ENGINE_GOOGLE);
            c.apiUrl = safeStr(sp.getString(KEY_API_URL, ""), "");
            c.apiKey = safeStr(sp.getString(KEY_API_KEY, ""), "");
            c.apiModel = safeStr(sp.getString(KEY_API_MODEL, DEFAULT_OPENAI_MODEL), DEFAULT_OPENAI_MODEL);
            c.apiPrompt = safeStr(sp.getString(KEY_API_PROMPT, DEFAULT_OPENAI_PROMPT), DEFAULT_OPENAI_PROMPT);
            int ml = sp.getInt(KEY_MIN_LENGTH, DEFAULT_MIN_LENGTH);
            if (ml < 4) ml = 4;
            if (ml > 200) ml = 200;
            c.minLength = ml;
            c.customDict = safeStr(sp.getString(KEY_CUSTOM_DICT, ""), "");
            c.cacheVersion = sp.getLong(KEY_CACHE_VERSION, 1L);

            c.bubbleKeepAlive = sp.getBoolean(KEY_BUBBLE_KEEPALIVE, true);
            c.bubbleKeepAliveAllApps = sp.getBoolean(KEY_BUBBLE_KEEPALIVE_ALL_APPS, true);
            c.bubbleInlineFiles = sp.getBoolean(KEY_BUBBLE_INLINE_FILES, true);
            c.bubbleInlineDiff = sp.getBoolean(KEY_BUBBLE_INLINE_DIFF, true);
        } catch (Throwable ignored) {}
        return c;
    }

    public static void saveToSharedPreferences(SharedPreferences sp, Config c) {
        if (sp == null || c == null) return;
        sp.edit()
                .putBoolean(KEY_MODULE_ENABLED, c.moduleEnabled)
                .putBoolean(KEY_LAYOUT_HOOK, c.layoutHook)
                .putBoolean(KEY_VIEW_HOOK, c.viewHook)
                .putBoolean(KEY_AUTO_TRANSLATE, c.autoTranslate)
                .putBoolean(KEY_DUMP_UNTRANSLATED, c.dumpUntranslated)
                .putString(KEY_ENGINE, c.engine)
                .putString(KEY_API_URL, c.apiUrl)
                .putString(KEY_API_KEY, c.apiKey)
                .putString(KEY_API_MODEL, c.apiModel)
                .putString(KEY_API_PROMPT, c.apiPrompt)
                .putInt(KEY_MIN_LENGTH, c.minLength)
                .putString(KEY_CUSTOM_DICT, c.customDict)
                .putLong(KEY_CACHE_VERSION, c.cacheVersion)
                .putBoolean(KEY_BUBBLE_KEEPALIVE, c.bubbleKeepAlive)
                .putBoolean(KEY_BUBBLE_KEEPALIVE_ALL_APPS, c.bubbleKeepAliveAllApps)
                .putBoolean(KEY_BUBBLE_INLINE_FILES, c.bubbleInlineFiles)
                .putBoolean(KEY_BUBBLE_INLINE_DIFF, c.bubbleInlineDiff)
                .apply();
    }

    public static SharedPreferences openLocalPrefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static Map<String, String> parseCustomDict(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.trim().isEmpty()) return map;
        String[] lines = raw.split("\\r?\\n");
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("//")) continue;
            int eq = t.indexOf('=');
            if (eq <= 0) continue;
            String k = t.substring(0, eq).trim();
            String v = t.substring(eq + 1).trim();
            if (!k.isEmpty() && !v.isEmpty()) {
                map.put(k, v);
            }
        }
        return map;
    }

    private static String safeStr(String s, String def) {
        return s == null ? def : s.trim();
    }
}
