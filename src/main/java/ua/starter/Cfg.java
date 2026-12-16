package ua.starter;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Налаштування в config/essentials.properties (загальні)
 * і config/essentialsbal.properties (економіка, ціни).
 * Файли створюються автоматично при першому запуску.
 */
final class Cfg {

    record Reward(long maxCents, int chance) {}

    static String hudTitle;
    static String language = "auto";
    static Set<String> admins = new HashSet<>();
    static int tpDelayTicks;
    static long startCooldownMs, diamondSeconds, netherSeconds;
    static Reward mine, crop, mob, pvp, fish, craft, trade, explore;
    static int exploreBlocks;
    static List<Store.Quest> quests = new ArrayList<>();
    static Map<String, Long> shop = new HashMap<>();   // id -> ціна в центах
    static Map<String, Long> sell = new HashMap<>();   // id предмета -> ціна в центах

    // Значення за замовчуванням (з них же створюються файли)
    static final String[][] REWARDS = {
            {"mine", "0.25", "50"}, {"crop", "0.5", "50"}, {"mob", "2.5", "75"}, {"pvp", "25", "100"},
            {"fish", "2", "100"}, {"craft", "1", "25"}, {"trade", "5", "25"}, {"explore", "10", "100"}};
    static final String[][] QUEST_DEF = {
            {"mine", "Видобути блоків", "200", "50"}, {"mob", "Вбити мобів", "25", "40"},
            {"fish", "Зловити риби", "10", "30"}, {"crop", "Зібрати врожаю", "50", "30"}};
    static final String[][] SHOP_DEF = {
            {"potions", "400"}, {"buffs", "150"}, {"pvp", "600"}, {"miner", "700"}, {"farmer", "300"},
            {"archer", "500"}, {"traveler", "800"}, {"apples", "600"}, {"nether", "4000"}, {"hyper", "7500"},
            // /shop (PvP): ключ shop.p_<id>
            {"p_totem", "150"}, {"p_shadow", "400"}, {"p_gapple", "80"}, {"p_egapple", "300"},
            {"p_pearl", "120"}, {"p_heal", "100"}, {"p_strength", "90"}, {"p_speed", "70"},
            {"p_fire", "60"}, {"p_shield", "40"}, {"p_web", "40"}, {"p_sword", "350"}, {"p_armor", "900"}};
    static final String[][] SELL_DEF = {
            {"cobblestone", "0.05"}, {"coal", "0.5"}, {"copper_ingot", "0.7"}, {"iron_ingot", "3"},
            {"gold_ingot", "5"}, {"redstone", "0.5"}, {"lapis_lazuli", "0.6"}, {"diamond", "25"},
            {"emerald", "15"}, {"quartz", "1"}, {"netherite_scrap", "40"}, {"wheat", "0.5"},
            {"carrot", "0.3"}, {"potato", "0.3"}, {"beetroot", "0.3"}, {"melon_slice", "0.2"},
            {"sugar_cane", "0.2"}, {"oak_log", "0.3"}, {"cod", "0.8"}, {"salmon", "1"},
            {"rotten_flesh", "0.1"}, {"bone", "0.3"}, {"string", "0.3"}, {"gunpowder", "1"},
            {"ender_pearl", "4"}};

    static {
        load();
    }

    private static String generalDefault() {
        return "# Загальні налаштування Essentials\n"
                + "# Назва над боковою панеллю (HUD)\n"
                + "hud-title=ESSENTIALS\n\n"
                + "# Language: auto = per-player game language, or a fixed code (en_us, uk_ua, ru_ru, pl_pl, de_de, es_es, fr_fr, pt_br, it_it, tr_tr, zh_cn, ja_jp, ko_kr)\n"
                + "language=auto\n\n"
                + "# Ніки адмінів для /eco через кому\n"
                + "admins=SashaSBRYT\n\n"
                + "# Затримка телепорту /tpa і /home, секунди\n"
                + "tp-delay-seconds=5\n\n"
                + "# Перерва між /start, хвилини\n"
                + "start-kit-cooldown-minutes=60\n\n"
                + "# Через скільки годин ГРИ доступний діамантовий і незер-кіт (і повторно)\n"
                + "diamond-kit-hours=2.5\n"
                + "nether-kit-hours=5\n";
    }

    private static String balDefault() {
        StringBuilder sb = new StringBuilder();
        sb.append("# Економіка. Усі суми в монетах, можна з крапкою (0.25).\n");
        sb.append("# max = найбільша нагорода (випадає випадкова від 0.01 до max), chance = шанс у відсотках 0-100\n");
        for (String[] r : REWARDS) {
            sb.append("reward.").append(r[0]).append(".max=").append(r[1]).append("\n");
            sb.append("reward.").append(r[0]).append(".chance=").append(r[2]).append("\n");
        }
        sb.append("# Скільки блоків пройти для нагороди за дослідження\n");
        sb.append("reward.explore.blocks=1000\n\n");
        sb.append("# Завдання: target = скільки зробити, reward = нагорода в монетах\n");
        for (String[] q : QUEST_DEF) {
            sb.append("quest.").append(q[0]).append(".target=").append(q[2]).append("\n");
            sb.append("quest.").append(q[0]).append(".reward=").append(q[3]).append("\n");
        }
        sb.append("\n# Ціни: кіти в /ah та PvP-предмети в /shop (shop.p_*) у монетах\n");
        for (String[] s : SHOP_DEF) sb.append("shop.").append(s[0]).append("=").append(s[1]).append("\n");
        sb.append("\n# Ціни продажу /sell (монети за 1 шт.). Ключ = id предмета без minecraft:\n");
        for (String[] s : SELL_DEF) sb.append("sell.").append(s[0]).append("=").append(s[1]).append("\n");
        return sb.toString();
    }

    private static Properties read(String name, String defaults) {
        Properties p = new Properties();
        try {
            Path f = FabricLoader.getInstance().getConfigDir().resolve(name);
            if (!Files.exists(f)) Files.writeString(f, defaults, StandardCharsets.UTF_8);
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return p;
    }

    private static double num(Properties p, String k, double def) {
        try {
            return Double.parseDouble(p.getProperty(k).trim().replace(',', '.'));
        } catch (Exception e) {
            return def;
        }
    }

    private static long cents(Properties p, String k, String defCoins) {
        String v = p.getProperty(k);
        for (String s : new String[]{v, defCoins}) {
            if (s == null) continue;
            try {
                return new BigDecimal(s.trim().replace(',', '.')).movePointRight(2)
                        .setScale(0, RoundingMode.HALF_UP).longValueExact();
            } catch (Exception ignored) {
            }
        }
        return 0L;
    }

    private static Reward reward(Properties b, String[] d) {
        long max = Math.max(1L, cents(b, "reward." + d[0] + ".max", d[1]));
        int ch = (int) Math.max(0, Math.min(100, Math.round(num(b, "reward." + d[0] + ".chance", Double.parseDouble(d[2])))));
        return new Reward(max, ch);
    }

    static void load() {
        Properties g = read("essentials.properties", generalDefault());
        hudTitle = g.getProperty("hud-title", "ESSENTIALS");
        language = g.getProperty("language", "auto").trim();
        admins.clear();
        for (String a : g.getProperty("admins", "").split(",")) {
            if (!a.isBlank()) admins.add(a.trim().toLowerCase(Locale.ROOT));
        }
        tpDelayTicks = (int) Math.round(num(g, "tp-delay-seconds", 5) * 20);
        startCooldownMs = Math.round(num(g, "start-kit-cooldown-minutes", 60) * 60_000);
        diamondSeconds = Math.round(num(g, "diamond-kit-hours", 2.5) * 3600);
        netherSeconds = Math.round(num(g, "nether-kit-hours", 5) * 3600);

        Properties b = read("essentialsbal.properties", balDefault());
        Map<String, Reward> rw = new HashMap<>();
        for (String[] r : REWARDS) rw.put(r[0], reward(b, r));
        mine = rw.get("mine");
        crop = rw.get("crop");
        mob = rw.get("mob");
        pvp = rw.get("pvp");
        fish = rw.get("fish");
        craft = rw.get("craft");
        trade = rw.get("trade");
        explore = rw.get("explore");
        exploreBlocks = (int) Math.max(1, Math.round(num(b, "reward.explore.blocks", 1000)));

        quests.clear();
        for (String[] q : QUEST_DEF) {
            long target = Math.max(1, Math.round(num(b, "quest." + q[0] + ".target", Double.parseDouble(q[2]))));
            quests.add(new Store.Quest(q[0], q[1], target, cents(b, "quest." + q[0] + ".reward", q[3])));
        }

        shop.clear();
        for (String[] s : SHOP_DEF) shop.put(s[0], cents(b, "shop." + s[0], s[1]));

        sell.clear();
        for (String key : b.stringPropertyNames()) {
            if (key.startsWith("sell.")) sell.put(key.substring(5), cents(b, key, "0"));
        }
    }

    static long shop(String id) {
        Long c = shop.get(id);
        return c == null ? 0L : c;
    }
}
