package ua.starter;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CropBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static ua.starter.Store.*;

public class StarterMod implements ModInitializer {

    static final long START_COOLDOWN_MS = 60L * 60L * 1000L;  // /start: 1 година
    static final long DIAMOND_PERIOD = 150L * 60L;            // 2:30 ігрового часу, секунди
    static final long NETHER_PERIOD = 300L * 60L;             // 5:00 ігрового часу, секунди
    static final int TP_DELAY_TICKS = 100;                    // 5 секунд

    static class Pending {
        UUID targetPlayer;               // для /tpa
        String dim;                      // для /home
        double x, y, z;
        float yaw, pitch;
        double sx, sy, sz;
        float lastHp;
        long endTick;
    }

    static final Map<UUID, Pending> PENDING = new HashMap<>();
    static List<Item> allItems;

    @Override
    public void onInitialize() {
        load();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            registerCommands(dispatcher);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tick++;
            if (tick % 5 == 0) tickTeleports(server);
            if (tick % 20 == 0) secondTick(server);
            if (tick % 1200 == 0) save();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> save());

        // Видобуток блоків і збір врожаю
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer p) || p.isCreative()) return;
            if (state.getBlock() instanceof CropBlock crop) {
                if (crop.isMaxAge(state)) {
                    roll(p, 50, 50);          // макс 0.50, шанс 50%
                    quest(p, "crop", 1);
                }
                return;
            }
            roll(p, 25, 50);                  // макс 0.25, шанс 50%
            quest(p, "mine", 1);
        });

        // Вбивства
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(source.getEntity() instanceof ServerPlayer killer)) return;
            if (entity instanceof ServerPlayer victim) {
                if (victim != killer) roll(killer, 2500, 100);   // макс 25, шанс 100%
            } else if (entity instanceof Mob) {
                roll(killer, 250, 75);                            // макс 2.5, шанс 75%
                quest(killer, "mob", 1);
            }
        });
    }

    // ================= Щосекундна логіка =================

    static void secondTick(MinecraftServer server) {
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            online.add(p.getUUID());
            PD d = pd(p);
            Rt r = rt(p);
            d.playSeconds++;
            explore(p, d, r);
            pollStats(p, d);
            if (!r.notifiedD && d.playSeconds >= d.diamondLast + DIAMOND_PERIOD) {
                r.notifiedD = true;
                msg(p, "Діамантовий кіт готовий! Напиши /kit diamond", ChatFormatting.AQUA);
            }
            if (!r.notifiedN && d.playSeconds >= d.nethLast + NETHER_PERIOD) {
                r.notifiedN = true;
                msg(p, "Незер-кіт готовий! Напиши /kit nether", ChatFormatting.LIGHT_PURPLE);
            }
            Hud.update(server, p);
        }
        RT.keySet().retainAll(online);
        Hud.INIT.retainAll(online);
    }

    /** Кожні 1000 пройдених блоків: до 10 монет, шанс 100%. */
    static void explore(ServerPlayer p, PD d, Rt r) {
        String dim = ((ServerLevel) p.level()).dimension().toString();
        if (r.haveLast && dim.equals(r.ldim)) {
            double dx = p.getX() - r.lx, dz = p.getZ() - r.lz;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < 64) d.explore += dist;   // телепорти не рахуються
        }
        r.lx = p.getX();
        r.lz = p.getZ();
        r.ldim = dim;
        r.haveLast = true;
        while (d.explore >= 1000) {
            d.explore -= 1000;
            roll(p, 1000, 100);
        }
    }

    /** Риболовля, торгівля, крафт беруться зі статистики гравця. */
    static void pollStats(ServerPlayer p, PD d) {
        long fish = p.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
        if (d.fishBase < 0) {
            d.fishBase = fish;
        } else if (fish > d.fishBase) {
            long n = fish - d.fishBase;
            d.fishBase = fish;
            for (long i = 0; i < n && i < 20; i++) {
                roll(p, 200, 100);        // макс 2, шанс 100%
                quest(p, "fish", 1);
            }
        }

        long trade = p.getStats().getValue(Stats.CUSTOM.get(Stats.TRADED_WITH_VILLAGER));
        if (d.tradeBase < 0) {
            d.tradeBase = trade;
        } else if (trade > d.tradeBase) {
            long n = trade - d.tradeBase;
            d.tradeBase = trade;
            for (long i = 0; i < n && i < 20; i++) roll(p, 500, 25);   // макс 5, шанс 25%
        }

        if (allItems == null) {
            allItems = new ArrayList<>();
            for (Item it : BuiltInRegistries.ITEM) allItems.add(it);
        }
        long crafted = 0;
        for (Item it : allItems) crafted += p.getStats().getValue(Stats.ITEM_CRAFTED.get(it));
        if (d.craftBase < 0) {
            d.craftBase = crafted;
        } else if (crafted > d.craftBase) {
            long n = crafted - d.craftBase;
            d.craftBase = crafted;
            for (long i = 0; i < n && i < 20; i++) roll(p, 100, 25);   // макс 1, шанс 25%
        }
    }

    // ================= Телепорти із затримкою 5 с =================

    static void schedule(ServerPlayer p, Pending t, CommandSourceStack src) {
        t.sx = p.getX();
        t.sy = p.getY();
        t.sz = p.getZ();
        t.lastHp = p.getHealth();
        t.endTick = tick + TP_DELAY_TICKS;
        PENDING.put(p.getUUID(), t);
        src.sendSuccess(() -> txt("Телепортація через 5 с. Не рухайся!", ChatFormatting.YELLOW), false);
    }

    static void tickTeleports(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> e = it.next();
            Pending t = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (p.distanceToSqr(t.sx, t.sy, t.sz) > 0.3 || p.getHealth() < t.lastHp) {
                it.remove();
                p.displayClientMessage(txt("Телепортацію скасовано (рух або шкода).", ChatFormatting.RED), true);
                continue;
            }
            t.lastHp = p.getHealth();
            if (tick >= t.endTick) {
                it.remove();
                perform(server, p, t);
                continue;
            }
            if (tick % 20 == 0) {
                int sec = (int) Math.ceil((t.endTick - tick) / 20.0);
                p.displayClientMessage(txt("Телепортація через " + sec + " с", ChatFormatting.YELLOW), true);
            }
        }
    }

    static void perform(MinecraftServer server, ServerPlayer p, Pending t) {
        if (t.targetPlayer != null) {
            ServerPlayer tg = server.getPlayerList().getPlayer(t.targetPlayer);
            if (tg == null) {
                msg(p, "Гравець вийшов з гри.", ChatFormatting.RED);
                return;
            }
            teleport(p, (ServerLevel) tg.level(), tg.getX(), tg.getY(), tg.getZ(), tg.getYRot(), tg.getXRot());
            msg(p, "Телепортовано до " + tg.getName().getString(), ChatFormatting.GREEN);
            return;
        }
        ServerLevel target = null;
        for (ServerLevel l : server.getAllLevels()) {
            if (l.dimension().toString().equals(t.dim)) {
                target = l;
                break;
            }
        }
        if (target == null) {
            msg(p, "Світ цього дому недоступний.", ChatFormatting.RED);
            return;
        }
        teleport(p, target, t.x, t.y, t.z, t.yaw, t.pitch);
        msg(p, "Телепортовано додому.", ChatFormatting.GREEN);
    }

    static void teleport(ServerPlayer p, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        p.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true);
    }

    // ================= Команди =================

    static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {

        dispatcher.register(Commands.literal("start").executes(ctx -> giveStart(ctx.getSource())));

        dispatcher.register(Commands.literal("kit")
                .then(Commands.literal("diamond").executes(ctx -> claimKit(ctx.getSource(), false)))
                .then(Commands.literal("nether").executes(ctx -> claimKit(ctx.getSource(), true))));

        // /tpa <нік> — лише гравці за ніком (селектори на кшталт @e не приймаються)
        dispatcher.register(Commands.literal("tpa")
                .then(Commands.argument("player", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                ctx.getSource().getServer().getPlayerList().getPlayers().stream()
                                        .map(pl -> pl.getName().getString()).toList(), b))
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            ServerPlayer me = src.getPlayerOrException();
                            String nick = StringArgumentType.getString(ctx, "player");
                            ServerPlayer target = src.getServer().getPlayerList().getPlayerByName(nick);
                            if (target == null) {
                                src.sendFailure(Component.literal("Гравця «" + nick + "» немає онлайн."));
                                return 0;
                            }
                            if (target == me) {
                                src.sendFailure(Component.literal("Не можна телепортуватися до себе."));
                                return 0;
                            }
                            Pending t = new Pending();
                            t.targetPlayer = target.getUUID();
                            schedule(me, t, src);
                            msg(target, me.getName().getString() + " телепортується до тебе.", ChatFormatting.YELLOW);
                            return 1;
                        })));

        dispatcher.register(Commands.literal("sethome")
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            String name = StringArgumentType.getString(ctx, "name");
                            Home h = new Home();
                            h.dim = ((ServerLevel) p.level()).dimension().toString();
                            h.x = p.getX();
                            h.y = p.getY();
                            h.z = p.getZ();
                            h.yaw = p.getYRot();
                            h.pitch = p.getXRot();
                            pd(p).homes.put(name, h);
                            save();
                            ctx.getSource().sendSuccess(() -> Component.literal("Дім «" + name + "» збережено."), false);
                            return 1;
                        })));

        dispatcher.register(Commands.literal("home")
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            try {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                return SharedSuggestionProvider.suggest(pd(p).homes.keySet(), b);
                            } catch (CommandSyntaxException ex) {
                                return b.buildFuture();
                            }
                        })
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            ServerPlayer p = src.getPlayerOrException();
                            String name = StringArgumentType.getString(ctx, "name");
                            Home h = pd(p).homes.get(name);
                            if (h == null) {
                                src.sendFailure(Component.literal("Дім «" + name + "» не знайдено."));
                                return 0;
                            }
                            Pending t = new Pending();
                            t.dim = h.dim;
                            t.x = h.x;
                            t.y = h.y;
                            t.z = h.z;
                            t.yaw = h.yaw;
                            t.pitch = h.pitch;
                            schedule(p, t, src);
                            return 1;
                        })));

        for (String alias : new String[]{"balance", "bal"}) {
            dispatcher.register(Commands.literal(alias).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                PD d = pd(p);
                ctx.getSource().sendSuccess(() -> Component.literal("Монети: " + money(d.coins)
                        + " | Всього зароблено: " + money(d.totalEarned)
                        + " | Заробіток: " + rate(p)), false);
                return 1;
            }));
        }

        dispatcher.register(Commands.literal("ah").executes(ctx -> {
            Shop.open(ctx.getSource().getPlayerOrException());
            return 1;
        }));

        dispatcher.register(Commands.literal("quests").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            PD d = pd(p);
            for (Quest q : QUESTS) {
                long v = d.quests.getOrDefault(q.key(), 0L);
                ctx.getSource().sendSuccess(() -> Component.literal(q.title() + ": " + v + "/" + q.target()
                        + " (нагорода " + money(q.reward()) + ")"), false);
            }
            return 1;
        }));

        dispatcher.register(Commands.literal("sell")
                .executes(ctx -> sellHand(ctx.getSource()))
                .then(Commands.literal("all").executes(ctx -> sellAll(ctx.getSource()))));

        // /eco give <нік> <сума> — лише з консолі сервера
        dispatcher.register(Commands.literal("eco")
                .requires(src -> src.getEntity() == null)
                .then(Commands.literal("give")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01))
                                        .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            ServerPlayer t = src.getServer().getPlayerList()
                                                    .getPlayerByName(StringArgumentType.getString(ctx, "player"));
                                            if (t == null) {
                                                src.sendFailure(Component.literal("Гравця немає онлайн."));
                                                return 0;
                                            }
                                            long cents = Math.round(DoubleArgumentType.getDouble(ctx, "amount") * 100.0);
                                            pd(t).coins += cents;
                                            save();
                                            src.sendSuccess(() -> Component.literal("Видано " + money(cents)), false);
                                            return 1;
                                        })))));
    }

    // ================= Кіти =================

    static int giveStart(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        PD d = pd(p);
        long now = System.currentTimeMillis();
        long left = d.startKitAt + START_COOLDOWN_MS - now;
        if (left > 0) {
            long minutes = (left + 59_999L) / 60_000L;
            src.sendFailure(Component.literal("Набір можна взяти знову через " + minutes + " хв."));
            return 0;
        }
        equip(p, EquipmentSlot.HEAD, Items.IRON_HELMET);
        equip(p, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE);
        equip(p, EquipmentSlot.LEGS, Items.IRON_LEGGINGS);
        equip(p, EquipmentSlot.FEET, Items.IRON_BOOTS);
        giveItem(p, new ItemStack(Items.IRON_SWORD));
        giveItem(p, new ItemStack(Items.DIAMOND_PICKAXE));
        giveItem(p, new ItemStack(Items.HONEY_BOTTLE, 8));
        giveItem(p, new ItemStack(Items.GOLDEN_APPLE, 2));
        giveItem(p, new ItemStack(Items.COOKED_BEEF, 24));
        giveItem(p, new ItemStack(Items.WATER_BUCKET));
        giveItem(p, new ItemStack(Items.BOW));
        giveItem(p, new ItemStack(Items.ARROW, 32));
        d.startKitAt = now;
        save();
        src.sendSuccess(() -> Component.literal("Ви отримали стартовий набір!"), false);
        return 1;
    }

    static void equip(ServerPlayer p, EquipmentSlot slot, Item item) {
        ItemStack stack = new ItemStack(item);
        if (p.getItemBySlot(slot).isEmpty()) {
            p.setItemSlot(slot, stack);
        } else {
            giveItem(p, stack);
        }
    }

    static void giveItem(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack) && !stack.isEmpty()) {
            p.drop(stack, false);
        }
    }

    static int claimKit(CommandSourceStack src, boolean nether) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        PD d = pd(p);
        Rt r = rt(p);
        long period = nether ? NETHER_PERIOD : DIAMOND_PERIOD;
        long last = nether ? d.nethLast : d.diamondLast;
        long left = last + period - d.playSeconds;
        if (left > 0) {
            src.sendFailure(Component.literal("Кіт буде доступний через " + dur(left) + " ігрового часу."));
            return 0;
        }
        List<String> gives = nether ? Kits.nether() : Kits.diamond();
        if (!give(p, gives)) {
            src.sendFailure(Component.literal("Помилка видачі кіта, дивись консоль сервера."));
            return 0;
        }
        if (nether) {
            d.nethLast = d.playSeconds;
            r.notifiedN = false;
        } else {
            d.diamondLast = d.playSeconds;
            r.notifiedD = false;
        }
        save();
        String title = nether ? "Незер-кіт (2 шалкери)" : "Діамантовий кіт";
        src.sendSuccess(() -> Component.literal("Ви отримали: " + title), false);
        return 1;
    }

    // ================= Продаж =================

    static int sellHand(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ItemStack st = p.getMainHandItem();
        long unit = Shop.priceOf(st);
        if (st.isEmpty() || unit == 0) {
            src.sendFailure(Component.literal("Цей предмет не продається."));
            return 0;
        }
        long total = unit * st.getCount();
        st.shrink(st.getCount());
        earn(p, total);
        src.sendSuccess(() -> Component.literal("Продано за " + money(total) + " монет"), false);
        return 1;
    }

    static int sellAll(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        long total = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = p.getInventory().getItem(i);
            long unit = Shop.priceOf(st);
            if (!st.isEmpty() && unit > 0) {
                total += unit * st.getCount();
                st.shrink(st.getCount());
            }
        }
        if (total == 0) {
            src.sendFailure(Component.literal("У інвентарі немає предметів на продаж."));
            return 0;
        }
        earn(p, total);
        long t = total;
        src.sendSuccess(() -> Component.literal("Продано за " + money(t) + " монет"), false);
        return 1;
    }
}
