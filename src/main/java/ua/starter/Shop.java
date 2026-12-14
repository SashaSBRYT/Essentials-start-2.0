package ua.starter;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static ua.starter.Store.*;

/** /ah (магазин кітів у вигляді меню) і ціни для /sell. */
final class Shop {

    record Entry(String name, String desc, long priceCoins, Item icon, Supplier<List<String>> gives) {}

    static final List<Entry> SHOP = List.of(
            new Entry("PvP зілля", "Шалкер: 27 вибухових зілль", 400, Items.SPLASH_POTION, Kits::shopPotions),
            new Entry("Баф-зілля", "Шалкер: нічний зір, вогнестійкість, швидкість...", 150, Items.POTION, Kits::shopBuffs),
            new Entry("PvP кіт", "Шалкер: алмазна броня 4, меч, лук, яблука", 600, Items.DIAMOND_SWORD, Kits::shopPvp),
            new Entry("Кіт шахтаря", "Шалкер: кирки Fortune/Silk, лопата, сокира", 700, Items.DIAMOND_PICKAXE, Kits::shopMiner),
            new Entry("Кіт фермера", "Шалкер: мотика, насіння, bone meal", 300, Items.DIAMOND_HOE, Kits::shopFarmer),
            new Entry("Кіт лучника", "Шалкер: лук, арбалет, 192 стріли", 500, Items.BOW, Kits::shopArcher),
            new Entry("Кіт мандрівника", "Шалкер: елітри, ракети, черевики", 800, Items.ELYTRA, Kits::shopTraveler),
            new Entry("Зачаровані яблука", "16 зачарованих золотих яблук", 600, Items.ENCHANTED_GOLDEN_APPLE, Kits::shopApples),
            new Entry("Незер-кіт", "2 шалкери: незерит макс + PvP зілля", 4000, Items.NETHERITE_CHESTPLATE, Kits::nether));

    static int shopSlot(int i) {
        return 10 + i + (i / 7) * 2;
    }

    private static Component name(String s, ChatFormatting f) {
        return Component.literal(s).setStyle(Style.EMPTY.withItalic(false).withColor(f));
    }

    private static ItemStack named(Item item, Component n, List<Component> lore) {
        ItemStack st = new ItemStack(item);
        st.set(DataComponents.CUSTOM_NAME, n);
        if (!lore.isEmpty()) st.set(DataComponents.LORE, new ItemLore(lore));
        return st;
    }

    private static ItemStack balance(ServerPlayer p) {
        return named(Items.GOLD_INGOT, name("Баланс: " + money(pd(p).coins) + " монет", ChatFormatting.GOLD), List.of());
    }

    static void open(ServerPlayer p) {
        SimpleContainer box = new SimpleContainer(54);
        for (int i = 0; i < 54; i++) {
            box.setItem(i, named(Items.GRAY_STAINED_GLASS_PANE, name(" ", ChatFormatting.GRAY), List.of()));
        }
        for (int i = 0; i < SHOP.size(); i++) {
            Entry e = SHOP.get(i);
            List<Component> lore = new ArrayList<>();
            lore.add(name(e.desc(), ChatFormatting.GRAY));
            lore.add(name("Ціна: " + e.priceCoins() + " монет", ChatFormatting.YELLOW));
            lore.add(name("ЛКМ — купити", ChatFormatting.GREEN));
            box.setItem(shopSlot(i), named(e.icon(), name(e.name(), ChatFormatting.GOLD), lore));
        }
        box.setItem(49, balance(p));
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ShopMenu(id, inv, box),
                txt("Аукціон", ChatFormatting.GOLD)));
    }

    static void buy(ServerPlayer p, int idx) {
        Entry e = SHOP.get(idx);
        PD d = pd(p);
        long price = e.priceCoins() * 100L;
        if (d.coins < price) {
            msg(p, "Не вистачає монет. Потрібно " + e.priceCoins() + ", у тебе " + money(d.coins), ChatFormatting.RED);
            return;
        }
        d.coins -= price;
        if (!give(p, e.gives().get())) {
            d.coins += price;
            msg(p, "Помилка видачі, гроші повернено.", ChatFormatting.RED);
            return;
        }
        save();
        msg(p, "Куплено: " + e.name() + " за " + e.priceCoins() + " монет", ChatFormatting.GREEN);
    }

    static class ShopMenu extends ChestMenu {
        private final SimpleContainer box;

        ShopMenu(int id, Inventory inv, SimpleContainer box) {
            super(MenuType.GENERIC_9x6, id, inv, box, 6);
            this.box = box;
        }

        @Override
        public void clicked(int slotId, int button, ClickType type, Player player) {
            // Усі кліки скасовуються, окрім ЛКМ по товару.
            if (type == ClickType.PICKUP && button == 0 && player instanceof ServerPlayer sp) {
                for (int i = 0; i < SHOP.size(); i++) {
                    if (shopSlot(i) == slotId) {
                        buy(sp, i);
                        box.setItem(49, balance(sp));
                        break;
                    }
                }
            }
            this.broadcastChanges();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }
    }

    // ---------- Ціни для /sell (в центах) ----------

    static final Map<Item, Long> PRICES = new HashMap<>();

    private static void price(Item i, long cents) {
        PRICES.put(i, cents);
    }

    static {
        price(Items.COBBLESTONE, 5);
        price(Items.COAL, 50);
        price(Items.COPPER_INGOT, 70);
        price(Items.IRON_INGOT, 300);
        price(Items.GOLD_INGOT, 500);
        price(Items.REDSTONE, 50);
        price(Items.LAPIS_LAZULI, 60);
        price(Items.DIAMOND, 2500);
        price(Items.EMERALD, 1500);
        price(Items.QUARTZ, 100);
        price(Items.NETHERITE_SCRAP, 4000);
        price(Items.WHEAT, 50);
        price(Items.CARROT, 30);
        price(Items.POTATO, 30);
        price(Items.BEETROOT, 30);
        price(Items.MELON_SLICE, 20);
        price(Items.SUGAR_CANE, 20);
        price(Items.OAK_LOG, 30);
        price(Items.COD, 80);
        price(Items.SALMON, 100);
        price(Items.ROTTEN_FLESH, 10);
        price(Items.BONE, 30);
        price(Items.STRING, 30);
        price(Items.GUNPOWDER, 100);
        price(Items.ENDER_PEARL, 400);
    }

    static long priceOf(ItemStack s) {
        Long c = PRICES.get(s.getItem());
        return c == null ? 0L : c;
    }
}
