package ua.starter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Дані гравців, гроші (в центах, цілі числа), квести, видача предметів. */
public final class Store {

    public static class Home {
        String dim;
        double x, y, z;
        float yaw, pitch;
    }

    public static class PD {
        String name = "";
        Map<String, Home> homes = new HashMap<>();
        long playSeconds = 0;     // ігровий час, секунди
        long startKitAt = 0;      // /start, мс
        long diamondLast = 0;     // ігровий час останнього діамант-кіта
        long nethLast = 0;        // ігровий час останнього незер-кіта
        long coins = 0;           // баланс у центах (0.01 монети)
        long totalEarned = 0;     // всього зароблено у центах
        double explore = 0;       // накопичені блоки подорожі
        long fishBase = -1, tradeBase = -1, craftBase = -1;
        Map<String, Long> quests = new HashMap<>();
    }

    public static class Data {
        Map<String, PD> players = new HashMap<>();
        // Ніки, яким дозволено /eco (регістр не важливий). Можна змінити у config/starter-essentials.json
        List<String> admins = new ArrayList<>(List.of("SashaSBRYT"));
    }

    static boolean isAdmin(CommandSourceStack src) {
        ServerPlayer p = src.getPlayer();
        if (p == null) return true;   // консоль сервера
        return Cfg.admins.contains(p.getName().getString().toLowerCase(Locale.ROOT));
    }

    /** Дані лише на час сесії. */
    static class Rt {
        long joinMs = System.currentTimeMillis();
        Deque<long[]> earn = new ArrayDeque<>();
        double lx, lz;
        String ldim = "";
        boolean haveLast = false;
        boolean notifiedD = false, notifiedN = false;
    }

    record Quest(String key, String title, long target, long reward) {}

    static final List<Quest> QUESTS = Cfg.quests;

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static Path file;
    static Data data = new Data();
    static final Map<UUID, Rt> RT = new HashMap<>();
    static long tick = 0;

    static void load() {
        file = FabricLoader.getInstance().getConfigDir().resolve("starter-essentials.json");
        try {
            if (Files.exists(file)) {
                Data d = GSON.fromJson(Files.readString(file), Data.class);
                if (d != null && d.players != null) data = d;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static void save() {
        try {
            if (file == null) return;
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(data));
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static PD pd(ServerPlayer p) {
        PD d = data.players.computeIfAbsent(p.getUUID().toString(), k -> new PD());
        d.name = p.getName().getString();
        return d;
    }

    static Rt rt(ServerPlayer p) {
        return RT.computeIfAbsent(p.getUUID(), k -> new Rt());
    }

    static String tr(ServerPlayer p, String key, Object... args) {
        return I18n.tr(p, key, args);
    }

    static MutableComponent txt(String s, ChatFormatting f) {
        return Component.literal(s).withStyle(f);
    }

    static void msg(ServerPlayer p, String s, ChatFormatting f) {
        p.sendSystemMessage(txt(s, f));
    }

    static String money(long c) {
        return String.format(Locale.ROOT, "%d.%02d", c / 100, c % 100);
    }

    static String dur(long s) {
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
    }

    // ---------- Гроші ----------

    static void earn(ServerPlayer p, long cents) {
        if (cents <= 0) return;
        PD d = pd(p);
        d.coins += cents;
        d.totalEarned += cents;
        rt(p).earn.addLast(new long[]{System.currentTimeMillis(), cents});
    }

    /** З шансом chancePct% дає випадкову суму від 0.01 до maxCents (макс. значення). */
    static void roll(ServerPlayer p, long maxCents, int chancePct) {
        if (maxCents <= 0) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (r.nextInt(100) < chancePct) {
            earn(p, 1 + r.nextLong(maxCents));
        }
    }

    static void roll(ServerPlayer p, Cfg.Reward r) {
        roll(p, r.maxCents(), r.chance());
    }

    /** Швидкість заробітку за останні 5 хв, монет/хв. */
    static String rate(ServerPlayer p) {
        Rt r = rt(p);
        long now = System.currentTimeMillis();
        while (!r.earn.isEmpty() && now - r.earn.peekFirst()[0] > 300_000L) r.earn.pollFirst();
        long sum = 0;
        for (long[] e : r.earn) sum += e[1];
        double window = Math.max(60.0, Math.min(300.0, (now - r.joinMs) / 1000.0));
        return money(Math.round(sum * 60.0 / window)) + tr(p, "unit.min");
    }

    // ---------- Завдання ----------

    static void quest(ServerPlayer p, String key, long n) {
        PD d = pd(p);
        for (Quest q : QUESTS) {
            if (!q.key().equals(key)) continue;
            long v = d.quests.getOrDefault(key, 0L) + n;
            if (v >= q.target()) {
                v -= q.target();
                earn(p, q.reward());
                msg(p, tr(p, "quest.done", tr(p, "quest." + key), q.target(), money(q.reward())),
                        ChatFormatting.GREEN);
            }
            d.quests.put(key, v);
        }
    }

    // ---------- Видача предметів через команду give ----------

    static boolean cmd(MinecraftServer s, String c) {
        try {
            s.getCommands().getDispatcher().execute(c, s.createCommandSourceStack().withSuppressedOutput());
            return true;
        } catch (CommandSyntaxException e) {
            System.err.println("[starter-essentials] command failed: " + c + " -> " + e.getMessage());
            return false;
        }
    }

    static boolean give(ServerPlayer p, List<String> specs) {
        MinecraftServer s = ((ServerLevel) p.level()).getServer();
        for (String spec : specs) {
            try {
                s.getCommands().getDispatcher().execute(
                        "give " + p.getName().getString() + " " + spec,
                        s.createCommandSourceStack().withSuppressedOutput());
            } catch (CommandSyntaxException e) {
                String why = String.valueOf(e.getMessage());
                if (why.length() > 160) why = why.substring(0, 160) + "...";
                System.err.println("[starter-essentials] give failed: " + e.getMessage());
                msg(p, tr(p, "give.fail", why), ChatFormatting.RED);
                return false;
            }
        }
        return true;
    }
}
