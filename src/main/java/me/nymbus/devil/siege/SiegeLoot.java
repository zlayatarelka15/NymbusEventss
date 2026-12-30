package me.nymbus.devil.siege;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;

final class SiegeLoot {
    private final IceSiege siege;
    private final Random random = new Random();

    SiegeLoot(IceSiege siege) { this.siege = siege; }

    /** Гарантированный лут из base-loot.<source>: "MATERIAL мин макс". */
    List<ItemStack> baseItems(String source) {
        List<ItemStack> out = new ArrayList<>();
        for (String line : siege.cfg.getStringList("base-loot." + source)) {
            String[] s = line.split(" ");
            Material m = Material.matchMaterial(s[0]);
            if (m == null) continue;
            int min = Integer.parseInt(s[1]), max = Integer.parseInt(s[2]);
            int n = min + random.nextInt(max - min + 1);
            while (n > 0) {
                int part = Math.min(n, m.getMaxStackSize());
                out.add(new ItemStack(m, part));
                n -= part;
            }
        }
        return out;
    }

    void base(String source, Location l) { baseItems(source).forEach(i -> toss(l, i)); }

    /** Бросок редких категорий: предметы. */
    List<ItemStack> rollItems(String source) {
        List<ItemStack> out = new ArrayList<>();
        for (String category : List.of("sphere", "talisman", "enchant", "tnt")) {
            if (!chance(source, category)) continue;
            try {
                ItemStack item = switch (category) {
                    case "sphere" -> relic(true);
                    case "talisman" -> relic(false);
                    case "enchant" -> book();
                    default -> tnt();
                };
                if (item != null) out.add(item);
            } catch (ReflectiveOperationException ex) {
                siege.plugin.getLogger().warning("Лут " + category + ": " + ex);
            }
        }
        return out;
    }

    /** Предметы + трапки (командой). target == null — дроп на землю. */
    void roll(String source, Location l, Player target) {
        for (ItemStack item : rollItems(source)) {
            if (target == null) toss(l, item);
            else target.getInventory().addItem(item).values().forEach(rest -> toss(target.getLocation(), rest));
        }
        List<String> traps = siege.cfg.getStringList("trap-commands");
        if (traps.isEmpty() || !chance(source, "trap")) return;
        Player p = target != null ? target : l.getWorld().getPlayers().stream()
                .filter(x -> x.getLocation().distanceSquared(l) < 1600)
                .min(Comparator.comparingDouble(x -> x.getLocation().distanceSquared(l))).orElse(null);
        if (p != null) siege.console(traps.get(random.nextInt(traps.size())).replace("%player%", p.getName()));
    }

    private boolean chance(String source, String category) {
        ConfigurationSection s = siege.cfg.getConfigurationSection("chances." + source);
        return s != null && random.nextDouble() * 100 < s.getDouble(category);
    }

    private void toss(Location l, ItemStack item) {
        l.getWorld().dropItem(l, item).setVelocity(new org.bukkit.util.Vector(
                random.nextDouble() * 0.4 - 0.2, 0.35, random.nextDouble() * 0.4 - 0.2));
    }

    private static Plugin plugin(String name) {
        Plugin p = Bukkit.getPluginManager().getPlugin(name);
        return p != null && p.isEnabled() ? p : null;
    }

    private static Class<?> type(Plugin p, String name) throws ClassNotFoundException {
        return Class.forName(name, true, p.getClass().getClassLoader());
    }

    private ItemStack relic(boolean sphere) throws ReflectiveOperationException {
        Plugin p = plugin("NymbusRelics");
        if (p == null) return null;
        Class<?> relic = type(p, "me.nymbus.relics.Relic");
        List<Object> list = new ArrayList<>();
        for (Object r : relic.getEnumConstants())
            if ((boolean) relic.getMethod("isSphere").invoke(r) == sphere) list.add(r);
        if (list.isEmpty()) return null;
        return (ItemStack) p.getClass().getMethod("createItem", relic).invoke(p, list.get(random.nextInt(list.size())));
    }

    private ItemStack book() throws ReflectiveOperationException {
        Plugin p = plugin("CustomEnchants");
        if (p == null) return null;
        Class<?> enchant = type(p, "me.customenchants.Enchant"), items = type(p, "me.customenchants.Items");
        Object[] all = enchant.getEnumConstants();
        Object e = all[random.nextInt(all.length)];
        int max = enchant.getField("maxLevel").getInt(e);
        int level = max > 1 && random.nextDouble() * 100 < siege.cfg.getDouble("enchant-level-two", 15) ? 2 : 1;
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        items.getMethod("set", ItemStack.class, enchant, int.class)
                .invoke(items.getConstructor(Plugin.class).newInstance(p), book, e, level);
        return book;
    }

    private ItemStack tnt() throws ReflectiveOperationException {
        Plugin p = plugin("CustomTnt");
        if (p == null) return null;
        List<?> all = (List<?>) type(p, "com.modencore.customtnt.CustomTntManager").getMethod("getAll").invoke(null);
        if (all.isEmpty()) return null;
        Object t = all.get(random.nextInt(all.size()));
        return ((ItemStack) t.getClass().getMethod("getItemStack").invoke(t)).clone();
    }
}
