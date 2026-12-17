package ua.starter;

import java.util.ArrayList;
import java.util.List;

/** Склад кітів. Усе видається командою give з компонентами 1.21.5+. */
final class Kits {

    record It(String id, int count, String ench, String potion, List<String> extra) {
        It(String id, int count, String ench, String potion) {
            this(id, count, ench, potion, List.of());
        }
    }

    /** Предмет з додатковими компонентами: пари ключ, значення (SNBT). */
    static It itx(String id, int count, String ench, String... kv) {
        return new It(id, count, ench, "", List.of(kv));
    }

    static It it(String id, int count, String ench) {
        return new It(id, count, ench, "");
    }

    static It it(String id, int count) {
        return new It(id, count, "", "");
    }

    /** Кожне зілля займає окремий слот (не стакається). */
    static List<It> pots(String item, String potion, int times) {
        List<It> l = new ArrayList<>();
        for (int i = 0; i < times; i++) l.add(new It(item, 1, "", potion));
        return l;
    }

    private static String comps(It i) {
        List<String> c = new ArrayList<>();
        if (!i.ench().isEmpty()) c.add("enchantments={" + i.ench() + "}");
        if (!i.potion().isEmpty()) c.add("potion_contents={potion:\"minecraft:" + i.potion() + "\"}");
        for (int x = 0; x + 1 < i.extra().size(); x += 2) c.add(i.extra().get(x) + "=" + i.extra().get(x + 1));
        return String.join(",", c);
    }

    /** Рядок для give: id[компоненти] кількість. */
    static String spec(It i) {
        String c = comps(i);
        return "minecraft:" + i.id() + (c.isEmpty() ? "" : "[" + c + "]") + " " + i.count();
    }

    private static String nbt(It i) {
        String c = comps(i);
        String comp = "";
        if (!i.ench().isEmpty()) comp += "enchantments:{" + i.ench() + "}";
        if (!i.potion().isEmpty()) {
            comp += (comp.isEmpty() ? "" : ",") + "potion_contents:{potion:\"minecraft:" + i.potion() + "\"}";
        }
        for (int x = 0; x + 1 < i.extra().size(); x += 2) {
            comp += (comp.isEmpty() ? "" : ",") + i.extra().get(x) + ":" + i.extra().get(x + 1);
        }
        return "{id:\"minecraft:" + i.id() + "\",count:" + i.count()
                + (comp.isEmpty() ? "" : ",components:{" + comp + "}") + "}";
    }

    static String shulker(String color, String name, List<It> items) {
        StringBuilder sb = new StringBuilder();
        for (int s = 0; s < items.size() && s < 27; s++) {
            if (s > 0) sb.append(",");
            sb.append("{slot:").append(s).append(",item:").append(nbt(items.get(s))).append("}");
        }
        return "minecraft:" + color + "_shulker_box[container=[" + sb + "],custom_name={text:\""
                + name + "\",color:\"gold\",italic:false}] 1";
    }

    // ---------- Діамантовий кіт (кожні 2:30 гри) ----------

    static List<String> diamond() {
        List<It> l = new ArrayList<>();
        String arm = "protection:3,unbreaking:3,mending:1";
        l.add(it("diamond_helmet", 1, arm));
        l.add(it("diamond_chestplate", 1, arm));
        l.add(it("diamond_leggings", 1, arm));
        l.add(it("diamond_boots", 1, arm));
        l.add(it("diamond_sword", 1, "sharpness:3,fire_aspect:1,unbreaking:3,mending:1"));
        l.add(it("diamond_pickaxe", 1, "efficiency:5,unbreaking:3,mending:1"));
        l.add(it("diamond_axe", 1));
        l.add(it("diamond_shovel", 1));
        l.add(it("golden_apple", 32));
        l.add(it("totem_of_undying", 1));
        l.add(it("cooked_beef", 64));
        List<String> out = new ArrayList<>();
        for (It i : l) out.add(spec(i));
        return out;
    }

    // ---------- Незер-кіт (кожні 5:00 гри): шалкер зі спорядженням + шалкер зі зіллями ----------

    static List<It> netherGear() {
        List<It> l = new ArrayList<>();
        l.add(it("netherite_helmet", 1, "protection:4,unbreaking:3,mending:1,respiration:3,aqua_affinity:1"));
        l.add(it("netherite_chestplate", 1, "protection:4,unbreaking:3,mending:1"));
        l.add(it("netherite_leggings", 1, "protection:4,unbreaking:3,mending:1,swift_sneak:3"));
        l.add(it("netherite_boots", 1, "protection:4,unbreaking:3,mending:1,feather_falling:4,depth_strider:3,soul_speed:3"));
        l.add(it("netherite_sword", 1, "sharpness:5,unbreaking:3,mending:1,looting:3,fire_aspect:2,sweeping_edge:3"));
        l.add(it("netherite_pickaxe", 1, "efficiency:5,unbreaking:3,mending:1,fortune:3"));
        l.add(it("netherite_pickaxe", 1, "efficiency:5,unbreaking:3,mending:1,silk_touch:1"));
        l.add(it("netherite_axe", 1, "sharpness:5,efficiency:5,unbreaking:3,mending:1"));
        l.add(it("netherite_shovel", 1, "efficiency:5,unbreaking:3,mending:1"));
        l.add(it("bow", 1, "power:5,punch:2,flame:1,unbreaking:3,mending:1"));
        l.add(it("crossbow", 1, "quick_charge:3,piercing:4,unbreaking:3,mending:1"));
        l.add(it("trident", 1, "loyalty:3,impaling:5,unbreaking:3,mending:1,channeling:1"));
        l.add(it("mace", 1, "density:5,wind_burst:3,unbreaking:3,mending:1"));
        l.add(it("elytra", 1, "unbreaking:3,mending:1"));
        l.add(it("shield", 1, "unbreaking:3,mending:1"));
        l.add(it("totem_of_undying", 1));
        l.add(it("totem_of_undying", 1));
        l.add(it("totem_of_undying", 1));
        l.add(it("enchanted_golden_apple", 16));
        l.add(it("ender_pearl", 16));
        l.add(it("firework_rocket", 64));
        l.add(it("cooked_beef", 64));
        l.add(it("water_bucket", 1));
        l.add(it("arrow", 64));
        return l;
    }

    static List<It> pvpPotions() {
        List<It> l = new ArrayList<>();
        l.addAll(pots("splash_potion", "strong_healing", 12));
        l.addAll(pots("splash_potion", "strong_swiftness", 4));
        l.addAll(pots("splash_potion", "strong_strength", 4));
        l.addAll(pots("splash_potion", "long_fire_resistance", 2));
        l.addAll(pots("splash_potion", "long_slow_falling", 2));
        return l;
    }

    static List<String> nether() {
        List<String> out = new ArrayList<>();
        out.add(shulker("black", "Nether Kit: Gear", netherGear()));
        out.add(shulker("purple", "Nether Kit: PvP Potions", pvpPotions()));
        return out;
    }

    // ---------- Товари для /ah ----------

    static List<String> shopPotions() {
        return List.of(shulker("purple", "PvP Potions", pvpPotions()));
    }

    static List<String> shopBuffs() {
        List<It> l = new ArrayList<>();
        l.addAll(pots("potion", "long_night_vision", 3));
        l.addAll(pots("potion", "long_fire_resistance", 3));
        l.addAll(pots("potion", "long_water_breathing", 3));
        l.addAll(pots("potion", "long_swiftness", 3));
        l.addAll(pots("potion", "long_strength", 3));
        l.addAll(pots("potion", "strong_regeneration", 3));
        l.addAll(pots("potion", "strong_healing", 3));
        return List.of(shulker("cyan", "Buff Potions", l));
    }

    static List<String> shopPvp() {
        List<It> l = new ArrayList<>();
        String arm = "protection:4,unbreaking:3,mending:1";
        l.add(it("diamond_helmet", 1, arm));
        l.add(it("diamond_chestplate", 1, arm));
        l.add(it("diamond_leggings", 1, arm));
        l.add(it("diamond_boots", 1, arm));
        l.add(it("diamond_sword", 1, "sharpness:5,fire_aspect:2,unbreaking:3,mending:1"));
        l.add(it("bow", 1, "power:5,unbreaking:3,mending:1"));
        l.add(it("shield", 1, "unbreaking:3,mending:1"));
        l.add(it("golden_apple", 16));
        l.add(it("ender_pearl", 16));
        l.add(it("cooked_beef", 64));
        l.add(it("arrow", 64));
        return List.of(shulker("red", "PvP Kit", l));
    }

    static List<String> shopMiner() {
        List<It> l = new ArrayList<>();
        l.add(it("diamond_pickaxe", 1, "efficiency:5,unbreaking:3,mending:1,fortune:3"));
        l.add(it("diamond_pickaxe", 1, "efficiency:5,unbreaking:3,mending:1,silk_touch:1"));
        l.add(it("diamond_axe", 1, "efficiency:5,unbreaking:3,mending:1"));
        l.add(it("diamond_shovel", 1, "efficiency:5,unbreaking:3,mending:1"));
        l.add(it("torch", 64));
        l.add(it("cooked_beef", 64));
        l.add(it("water_bucket", 1));
        l.add(it("golden_carrot", 64));
        return List.of(shulker("brown", "Miner Kit", l));
    }

    static List<String> shopFarmer() {
        List<It> l = new ArrayList<>();
        l.add(it("diamond_hoe", 1, "efficiency:5,unbreaking:3,mending:1"));
        l.add(it("bone_meal", 64));
        l.add(it("carrot", 64));
        l.add(it("potato", 64));
        l.add(it("wheat_seeds", 64));
        l.add(it("beetroot_seeds", 64));
        l.add(it("water_bucket", 1));
        l.add(it("bread", 64));
        return List.of(shulker("lime", "Farmer Kit", l));
    }

    static List<String> shopArcher() {
        List<It> l = new ArrayList<>();
        l.add(it("bow", 1, "power:5,punch:2,flame:1,unbreaking:3,mending:1"));
        l.add(it("crossbow", 1, "quick_charge:3,piercing:4,unbreaking:3,mending:1"));
        l.add(it("arrow", 64));
        l.add(it("arrow", 64));
        l.add(it("spectral_arrow", 64));
        return List.of(shulker("green", "Archer Kit", l));
    }

    static List<String> shopTraveler() {
        List<It> l = new ArrayList<>();
        l.add(it("elytra", 1, "unbreaking:3,mending:1"));
        l.add(it("firework_rocket", 64));
        l.add(it("firework_rocket", 64));
        l.add(it("diamond_boots", 1, "protection:4,unbreaking:3,mending:1,feather_falling:4"));
        l.add(it("cooked_beef", 64));
        return List.of(shulker("light_blue", "Traveler Kit", l));
    }

    static List<String> shopApples() {
        return List.of(spec(it("enchanted_golden_apple", 16)));
    }

    // ---------- Окремі предмети для /shop ----------

    static List<String> one(It i) {
        return List.of(spec(i));
    }

    static List<String> armorSet() {
        String e = "protection:4,unbreaking:3,mending:1";
        return List.of(spec(it("netherite_helmet", 1, e)), spec(it("netherite_chestplate", 1, e)),
                spec(it("netherite_leggings", 1, e)), spec(it("netherite_boots", 1, e)));
    }

    // ---------- ГІПЕР-кіт (/ah): сильніший за незер-кіт ----------

    static final String SHADOW_TOTEM = "minecraft:totem_of_undying[!death_protection,custom_data={ess_totem:1b},"
            + "custom_name={text:\"Shadow Totem\",color:\"light_purple\",italic:false},"
            + "lore=[{text:\"Either hand: invisibility, speed and +10 hearts\",color:\"gray\",italic:false},"
            + "{text:\"Saves you from death only if you have no regular totem\",color:\"gray\",italic:false}]]";

    static List<It> hyperGear() {
        String prot = "protection:7,projectile_protection:7,blast_protection:7,fire_protection:7,unbreaking:5,mending:1";
        List<It> l = new ArrayList<>();
        l.add(it("netherite_helmet", 1, prot + ",respiration:5,aqua_affinity:1"));
        l.add(it("netherite_chestplate", 1, prot));
        l.add(it("netherite_leggings", 1, prot + ",swift_sneak:5"));
        l.add(it("netherite_boots", 1, prot + ",feather_falling:7,depth_strider:5,soul_speed:5"));
        l.add(it("netherite_sword", 1, "sharpness:6,unbreaking:5,mending:1,looting:5,fire_aspect:3,sweeping_edge:5,knockback:3"));
        l.add(it("netherite_pickaxe", 1, "efficiency:7,unbreaking:5,mending:1,fortune:5"));
        l.add(it("netherite_pickaxe", 1, "efficiency:7,unbreaking:5,mending:1,silk_touch:1"));
        l.add(it("netherite_axe", 1, "sharpness:6,efficiency:7,unbreaking:5,mending:1"));
        l.add(it("netherite_shovel", 1, "efficiency:7,unbreaking:5,mending:1"));
        l.add(it("bow", 1, "power:7,punch:3,flame:1,unbreaking:5,mending:1"));
        l.add(it("crossbow", 1, "quick_charge:5,piercing:6,unbreaking:5,mending:1"));
        l.add(it("trident", 1, "loyalty:5,impaling:7,unbreaking:5,mending:1,channeling:1"));
        l.add(itx("mace", 1, "density:7,wind_burst:8,unbreaking:5,mending:1",
                "custom_data", "{ess_mace:1b}",
                "custom_name", "{text:\"Hyper Mace\",color:\"gold\",italic:false}",
                "lore", "[{text:\"Smash attack (hit while falling) launches you up, no fall damage\",color:\"gray\",italic:false}]"));
        l.add(itx("netherite_spear", 1, "sharpness:8,wind_burst:20,unbreaking:5,mending:1",
                "custom_data", "{ess_spear:1b}",
                "custom_name", "{text:\"Launch Spear\",color:\"aqua\",italic:false}",
                "lore", "[{text:\"Hit while falling: launch up, no fall damage\",color:\"gray\",italic:false},"
                        + "{text:\"Standing: double-tap Shift to launch (every 25s), spear anywhere in inventory\",color:\"gray\",italic:false},"
                        + "{text:\"On elytra: lift 20 blocks and 100 blocks/s boost\",color:\"gray\",italic:false}]"));
        l.add(itx("netherite_spear", 1, "sharpness:8,unbreaking:5,mending:1",
                "custom_data", "{ess_swap:1b}",
                "custom_name", "{text:\"Swap Spear\",color:\"green\",italic:false}",
                "lore", "[{text:\"No attack cooldown, hunger drains much slower\",color:\"gray\",italic:false}]"));
        l.add(it("elytra", 1, "unbreaking:5,mending:1"));
        l.add(it("shield", 1, "unbreaking:5,mending:1"));
        l.add(it("enchanted_golden_apple", 32));
        l.add(it("ender_pearl", 16));
        l.add(it("firework_rocket", 64));
        l.add(it("cooked_beef", 64));
        l.add(it("water_bucket", 1));
        l.add(it("arrow", 64));
        return l;
    }

    static List<String> hyper() {
        List<String> out = new ArrayList<>();
        out.add(shulker("magenta", "HYPER Kit: Gear", hyperGear()));
        List<It> hp = pvpPotions();
        for (int i = 0; i < 3; i++) hp.add(it("totem_of_undying", 1));
        out.add(shulker("purple", "HYPER Kit: PvP Potions + Totems", hp));
        out.add(SHADOW_TOTEM + " 3");
        out.add("minecraft:totem_of_undying 2");
        return out;
    }
}
