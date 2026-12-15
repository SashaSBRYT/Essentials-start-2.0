package ua.starter;

import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** Переклади повідомлень. Файли: resources/kitcore_<код>.properties (UTF-8). */
final class I18n {

    static final String[] CODES = {"en_us", "uk_ua", "ru_ru", "pl_pl", "de_de", "es_es", "fr_fr",
            "pt_br", "it_it", "tr_tr", "zh_cn", "ja_jp", "ko_kr"};

    static final Map<String, Properties> LANGS = new HashMap<>();

    static {
        for (String c : CODES) {
            Properties p = load(c);
            if (p != null) LANGS.put(c, p);
        }
    }

    private static Properties load(String code) {
        try (InputStream in = I18n.class.getResourceAsStream("/kitcore_" + code + ".properties")) {
            if (in == null) return null;
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return p;
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    /** Мова гравця: з налаштувань гри (auto) або фіксована з essentials.properties. */
    static String lang(ServerPlayer p) {
        String l = Cfg.language;
        if (l == null || l.isBlank() || "auto".equalsIgnoreCase(l)) {
            try {
                l = p.clientInformation().language();
            } catch (Exception e) {
                l = "en_us";
            }
        }
        return l.toLowerCase(Locale.ROOT);
    }

    static String get(String lang, String key) {
        Properties p = LANGS.get(lang);
        if (p == null && lang.length() >= 2) {
            String pre = lang.substring(0, 2);
            for (String c : CODES) {
                if (c.startsWith(pre)) {
                    p = LANGS.get(c);
                    break;
                }
            }
        }
        String v = p == null ? null : p.getProperty(key);
        if (v == null) {
            Properties en = LANGS.get("en_us");
            v = en == null ? null : en.getProperty(key);
        }
        return v == null ? key : v;
    }

    static String tr(ServerPlayer p, String key, Object... args) {
        String s = get(lang(p), key);
        for (int i = 0; i < args.length; i++) {
            s = s.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return s;
    }
}
