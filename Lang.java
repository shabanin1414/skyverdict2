package com.skyverdict;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Свой язык мода, не зависит от языка игры. */
public class Lang {
    private static final Map<String, JsonObject> CACHE = new HashMap<>();

    public static MutableComponent t(String key) {
        String code = SkyVerdict.LANGUAGE.get().equals("en") ? "en_us" : "ru_ru";
        JsonObject words = CACHE.computeIfAbsent(code, Lang::load);
        return Component.literal(words.has(key) ? words.get(key).getAsString() : key);
    }

    private static JsonObject load(String code) {
        try (InputStream in = Lang.class.getResourceAsStream("/assets/skyverdict/lang/" + code + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return new JsonObject();
        }
    }
}
