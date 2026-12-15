package ua.starter;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import static ua.starter.Store.*;

final class Cmds {

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {

        dispatcher.register(Commands.literal("start").executes(ctx -> Actions.giveStart(ctx.getSource())));

        dispatcher.register(Commands.literal("kit")
                .then(Commands.literal("diamond").executes(ctx -> Actions.claimKit(ctx.getSource(), false)))
                .then(Commands.literal("nether").executes(ctx -> Actions.claimKit(ctx.getSource(), true))));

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
                            StarterMod.Pending t = new StarterMod.Pending();
                            t.targetPlayer = target.getUUID();
                            StarterMod.schedule(me, t, src);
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
                            StarterMod.Pending t = new StarterMod.Pending();
                            t.dim = h.dim;
                            t.x = h.x;
                            t.y = h.y;
                            t.z = h.z;
                            t.yaw = h.yaw;
                            t.pitch = h.pitch;
                            StarterMod.schedule(p, t, src);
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
                .executes(ctx -> Actions.sellHand(ctx.getSource()))
                .then(Commands.literal("all").executes(ctx -> Actions.sellAll(ctx.getSource()))));

        // /eco time <нік> <години> і /eco give <нік> <сума> — для адмінів
        dispatcher.register(Commands.literal("eco")
                .requires(src -> isAdmin(src))
                .then(Commands.literal("time")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .then(Commands.argument("hours", DoubleArgumentType.doubleArg(0.01))
                                        .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            ServerPlayer t = src.getServer().getPlayerList()
                                                    .getPlayerByName(StringArgumentType.getString(ctx, "player"));
                                            if (t == null) {
                                                src.sendFailure(Component.literal("Гравця немає онлайн."));
                                                return 0;
                                            }
                                            long secs = Math.round(DoubleArgumentType.getDouble(ctx, "hours") * 3600.0);
                                            PD d = pd(t);
                                            d.playSeconds += secs;
                                            save();
                                            src.sendSuccess(() -> Component.literal("Додано " + dur(secs)
                                                    + " ігрового часу. Тепер: " + dur(d.playSeconds)), false);
                                            return 1;
                                        }))))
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
                                                }
