package ua.starter;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static ua.starter.Store.*;

final class Actions {

    // ================= Кіти =================

    static int giveStart(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        PD d = pd(p);
        long now = System.currentTimeMillis();
        long left = d.startKitAt + StarterMod.START_COOLDOWN_MS - now;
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
        long period = nether ? StarterMod.NETHER_PERIOD : StarterMod.DIAMOND_PERIOD;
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
