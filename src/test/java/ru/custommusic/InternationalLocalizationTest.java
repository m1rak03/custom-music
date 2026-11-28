package ru.custommusic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Guards language parity, Minecraft String.format arguments, and essential translated UI. */
class InternationalLocalizationTest {
    private static final String[] LOCALES = {
        "en_us", "ru_ru", "ar_sa", "de_de", "es_es", "fr_fr", "hi_in", "id_id",
        "it_it", "ja_jp", "ko_kr", "nl_nl", "pl_pl", "pt_br", "sv_se",
        "th_th", "tr_tr", "uk_ua", "vi_vn", "zh_cn", "zh_tw"
    };
    private static final Pattern FORMAT = Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z%]");

    private JsonObject readLanguage(String locale) throws Exception {
        var stream = getClass().getResourceAsStream("/assets/custommusic/lang/" + locale + ".json");
        assertNotNull(stream, "Missing language " + locale);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private List<String> tokens(String message) {
        var found = new ArrayList<String>();
        var matcher = FORMAT.matcher(message);
        while (matcher.find()) found.add(matcher.group());
        return found;
    }

    @Test
    void everyLocaleHasSameKeysAndFormattingArguments() throws Exception {
        JsonObject english = readLanguage("en_us");
        assertTrue(english.size() >= 700, "Unexpected loss of translation keys");
        for (String locale : LOCALES) {
            JsonObject translated = readLanguage(locale);
            assertEquals(english.keySet(), translated.keySet(), "Language key mismatch: " + locale);
            for (String key : english.keySet()) {
                String original = english.get(key).getAsString();
                String localized = translated.get(key).getAsString();
                assertFalse(localized.isBlank(), locale + " : " + key + " is blank");
                assertEquals(tokens(original), tokens(localized),
                    "Broken format token in " + locale + " : " + key);
            }
        }
    }

    @Test
    void legacyBrowserAndRadioHaveUsableTranslations() throws Exception {
        JsonObject english = readLanguage("en_us");
        String[] essential = {
            "legacy.custommusic.m018", // Chromium initialization
            "legacy.custommusic.m019", // Mini Browser
            "legacy.custommusic.m029", // browser engine failure
            "legacy.custommusic.m035", // invalid website
            "legacy.custommusic.m064", // station search
            "legacy.custommusic.m065", // unavailable catalogue
            "legacy.custommusic.m066", // no stations
            "legacy.custommusic.m111"  // broadcast failure
        };
        for (String locale : LOCALES) {
            if (locale.equals("en_us")) continue;
            JsonObject translated = readLanguage(locale);
            for (String key : essential) {
                assertNotEquals(english.get(key).getAsString(), translated.get(key).getAsString(),
                    locale + " lacks localized legacy UI message: " + key);
            }
        }
    }

    @Test
    void basicMenusAndCountriesMustActuallyBeTranslated() throws Exception {
        JsonObject english = readLanguage("en_us");
        String[] navigation = {
            "computer.custommusic.app.files", "computer.custommusic.app.settings",
            "computer.custommusic.app.music", "files.custommusic.download",
            "files.custommusic.delete", "tvguide.custommusic.country_ru",
            "tvguide.custommusic.country_es", "radio.custommusic.choose_country"
        };
        for (String locale : LOCALES) {
            if (locale.equals("en_us")) continue;
            JsonObject translated = readLanguage(locale);
            int untranslated = 0;
            for (String key : navigation) {
                if (translated.get(key).getAsString().equals(english.get(key).getAsString())) untranslated++;
            }
            // Some terms and country names are borrowed unchanged across languages.
            assertTrue(untranslated <= 3, locale + " has too few translated navigation labels");
            assertTrue(translated.has("presentation.custommusic.desktop_title"));
        }
    }
}
