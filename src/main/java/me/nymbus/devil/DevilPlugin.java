/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.TextDecoration
 *  net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
 *  net.milkbowl.vault.economy.Economy
 *  org.bukkit.Bukkit
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.World
 *  org.bukkit.block.Block
 *  org.bukkit.block.data.BlockData
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.enchantments.Enchantment
 *  org.bukkit.entity.HumanEntity
 *  org.bukkit.entity.Player
 *  org.bukkit.entity.WanderingTrader
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.Listener
 *  org.bukkit.event.block.BlockBreakEvent
 *  org.bukkit.event.block.BlockExplodeEvent
 *  org.bukkit.event.entity.EntityDamageEvent
 *  org.bukkit.event.entity.EntityExplodeEvent
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.event.inventory.InventoryDragEvent
 *  org.bukkit.event.player.PlayerInteractEntityEvent
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemFlag
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.RegisteredServiceProvider
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.potion.PotionEffect
 *  org.bukkit.potion.PotionEffectType
 */
package me.nymbus.devil;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import me.nymbus.devil.siege.IceSiege;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class DevilPlugin
extends JavaPlugin
implements Listener {
    private final Map<String, Integer> stock = new HashMap<String, Integer>();
    private final Map<String, Integer> used = new HashMap<String, Integer>();
    private final List<String> slots = new ArrayList<String>();
    private WanderingTrader trader;
    private Inventory menu;
    private boolean searching;
    private int alive;
    private int idle;
    private int session;
    private int next;
    private RedStar star;
    private IceSiege siege;
    private final Map<Block, BlockData> tower = new LinkedHashMap<Block, BlockData>();

    public void onEnable() {
        this.saveDefaultConfig();
        this.siege = new IceSiege(this);
        this.star = new RedStar(this);
        this.getServer().getPluginManager().registerEvents((Listener)this.star, (Plugin)this);
        this.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)this);
        this.getServer().getScheduler().runTaskTimer((Plugin)this, this::tick, 20L, 20L);
    }

    public void onDisable() {
        if (this.siege != null) {
            this.siege.stop();
        }
        this.remove(null);
        if (this.star != null) {
            this.star.end(null);
        }
    }

    private static Component text(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    private static void msg(CommandSender to, String s) {
        to.sendMessage(DevilPlugin.text("&4[\u0414\u044c\u044f\u0432\u043e\u043b] &7" + s));
    }

    private static void santa(CommandSender to, String s) {
        to.sendMessage(DevilPlugin.text("&c&l[&f&l\u0421\u0430\u043d\u0442\u0430&c&l] &7" + s));
    }

    private void all(String s) {
        Bukkit.getOnlinePlayers().forEach(p -> DevilPlugin.msg((CommandSender)p, s));
    }

    /** Идёт другой ивент: осада по расписанию ждёт. */
    public boolean busy() {
        return this.trader != null || this.searching || this.star.active() || this.riftActive();
    }

    private void tick() {
        if (this.siege.isRunning() && this.trader == null) {
            this.idle = 0;
            return;
        }
        boolean rift = this.riftActive();
        if (this.star.active()) {
            this.next = 0;
            this.idle = 0;
        }
        if (rift) {
            this.next = 2;
            this.idle = 0;
        }
        if (this.trader == null) {
            int interval = this.getConfig().getInt("interval-minutes") * 60;
            if (rift || this.star.active() || this.searching || interval <= 0) {
                return;
            }
            if (this.idle < interval) {
                ++this.idle;
                int left = interval - this.idle;
                if (left == 300 || left == 60) {
                    Bukkit.getOnlinePlayers().forEach(p -> DevilPlugin.santa((CommandSender)p, "\u0421\u043b\u0435\u0434\u0443\u044e\u0449\u0438\u0439 \u0438\u0432\u0435\u043d\u0442 &f" + this.nextName() + " &7\u0447\u0435\u0440\u0435\u0437 " + left / 60 + " \u043c\u0438\u043d."));
                }
            }
            if (this.idle >= interval && Bukkit.getOnlinePlayers().size() >= this.getConfig().getInt("min-players")) {
                this.idle = 0;
                if (this.next == 1 && this.hasRift()) {
                    Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)"rift start");
                } else if (this.next != 0) {
                    this.star.start();
                } else {
                    this.spawn(0);
                }
            }
            return;
        }
        ++this.alive;
        if (this.alive >= this.getConfig().getInt("duration-minutes") * 60) {
            this.remove("\u0422\u043e\u0440\u0433\u043e\u0432\u0435\u0446 \u0438\u0441\u0447\u0435\u0437 \u0432 \u0442\u0443\u043c\u0430\u043d\u0435...");
        } else {
            int exact;
            int left = this.getConfig().getInt("duration-minutes") * 60 - this.alive;
            if (left == (exact = this.getConfig().getInt("exact-seconds", 180)) || this.alive % Math.max(10, this.getConfig().getInt("hint-seconds", 90)) == 0) {
                this.hint();
            }
        }
    }

    private boolean hasRift() {
        return this.getServer().getPluginManager().isPluginEnabled("RiftRain");
    }

    private boolean riftActive() {
        if (!this.hasRift()) {
            return false;
        }
        try {
            Plugin plugin = this.getServer().getPluginManager().getPlugin("RiftRain");
            Field field = plugin.getClass().getDeclaredField("phase");
            field.setAccessible(true);
            return !"IDLE".equals(String.valueOf(field.get(plugin)));
        }
        catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private String nextName() {
        if (this.next == 1 && this.hasRift()) {
            return "\u0414\u043e\u0436\u0434\u044c \u0420\u0430\u0437\u043b\u043e\u043c\u0430";
        }
        return this.next == 0 ? "\u0421\u0434\u0435\u043b\u043a\u0430 \u0441 \u0434\u044c\u044f\u0432\u043e\u043b\u043e\u043c" : "\u041a\u0440\u0430\u0441\u043d\u0430\u044f \u0417\u0432\u0435\u0437\u0434\u0430";
    }

    private void spawn(int attempt) {
        World world = Bukkit.getWorld((String)this.getConfig().getString("world", "world"));
        if (world == null || attempt >= 30) {
            this.searching = false;
            this.idle = 0;
            this.getLogger().warning("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043d\u0430\u0439\u0442\u0438 \u043c\u0435\u0441\u0442\u043e \u0434\u043b\u044f \u0442\u043e\u0440\u0433\u043e\u0432\u0446\u0430 (\u043f\u0440\u043e\u0432\u0435\u0440\u044c world \u0438 radius)");
            return;
        }
        this.searching = true;
        int current = this.session;
        int r = Math.max(1, this.getConfig().getInt("radius"));
        int x = this.getConfig().getInt("center-x") + ThreadLocalRandom.current().nextInt(-r, r + 1);
        int z = this.getConfig().getInt("center-z") + ThreadLocalRandom.current().nextInt(-r, r + 1);
        world.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> {
            if (current != this.session) {
                return;
            }
            Block ground = world.getHighestBlockAt(x, z);
            Location loc = ground.getLocation().add(0.5, 1.0, 0.5);
            boolean clear = true;
            for (int y = 1; y <= 8; ++y) {
                clear &= ground.getRelative(0, y, 0).isReplaceable();
            }
            if (!(ground.getType().isSolid() && clear && world.getWorldBorder().isInside(loc))) {
                this.spawn(attempt + 1);
                return;
            }
            chunk.addPluginChunkTicket((Plugin)this);
            this.build(ground.getRelative(0, 1, 0));
            loc.add(0.0, 1.0, 0.0);
            this.trader = (WanderingTrader)world.spawn(loc, WanderingTrader.class, t -> {
                t.setAI(false);
                t.setInvulnerable(true);
                t.setSilent(true);
                t.setPersistent(false);
                t.setRemoveWhenFarAway(false);
                t.setDespawnDelay(0);
                t.customName(DevilPlugin.text("&4&l\u0414\u044c\u044f\u0432\u043e\u043b\u044c\u0441\u043a\u0438\u0439 \u0442\u043e\u0440\u0433\u043e\u0432\u0435\u0446"));
                t.setCustomNameVisible(true);
            });
            this.searching = false;
            this.alive = 0;
            this.next = 1;
            this.buildMenu();
            this.all("&c\u0412 \u043c\u0438\u0440\u0435 \u043f\u043e\u044f\u0432\u0438\u043b\u0441\u044f \u0442\u0430\u0439\u043d\u044b\u0439 \u0442\u043e\u0440\u0433\u043e\u0432\u0435\u0446! \u0423 \u0442\u0435\u0431\u044f " + this.getConfig().getInt("duration-minutes") + " \u043c\u0438\u043d\u0443\u0442.");
            this.hint();
        });
    }

    private void build(Block base) {
        int x;
        for (x = -4; x <= 4; ++x) {
            for (int z = -4; z <= 4; ++z) {
                int d = x * x + z * z;
                if (d > 20) continue;
                String floor = d > 12 ? "gilded_blackstone" : (x == 0 || z == 0 ? "red_nether_bricks" : (Math.abs(x) == Math.abs(z) ? "crimson_planks" : "polished_blackstone_bricks"));
                this.put(base, x, 0, z, floor);
                for (int y = -1; y >= -4; --y) {
                    this.put(base, x, y, z, "blackstone");
                }
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int y;
                for (y = 1; y <= 5; ++y) {
                    this.put(base, 3 * sx, y, 3 * sz, "polished_basalt");
                }
                for (y = 5; y <= 7; ++y) {
                    this.put(base, 2 * sx, y, 2 * sz, "blackstone");
                }
                this.put(base, sx, 7, sz, "blackstone");
                this.put(base, sx, 8, sz, "crying_obsidian");
                this.put(base, 3 * sx, 6, 3 * sz, "soul_soil");
                this.put(base, 3 * sx, 7, 3 * sz, "soul_fire");
            }
        }
        this.put(base, 0, 8, 0, "shroomlight");
        this.put(base, 0, 7, 0, "chain");
        this.put(base, 0, 6, 0, "chain");
        this.put(base, 0, 5, 0, "soul_lantern[hanging=true]");
        for (int y = 9; y <= 18; ++y) {
            this.put(base, 0, y, 0, "end_rod[facing=up]");
        }
        this.put(base, 0, 1, -3, "gilded_blackstone");
        this.put(base, 0, 2, -3, "wither_skeleton_skull[rotation=0]");
        for (x = -1; x <= 1; x += 2) {
            this.put(base, x, 1, -3, "polished_blackstone");
            this.put(base, x, 2, -3, "red_candle[candles=4,lit=true]");
            this.put(base, 3 * x, 1, 0, "soul_campfire");
        }
        for (x = -1; x <= 1; ++x) {
            this.put(base, x, 0, 5, "polished_blackstone_brick_slab");
        }
    }

    private void put(Block base, int x, int y, int z, String spec) {
        Block block = base.getRelative(x, y, z);
        if (!block.isReplaceable()) {
            return;
        }
        this.tower.putIfAbsent(block, block.getBlockData());
        block.setBlockData(Bukkit.createBlockData((String)("minecraft:" + spec)), false);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (this.tower.containsKey(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(this.tower::containsKey);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(this.tower::containsKey);
    }

    private void hint() {
        boolean exact;
        Location l = this.trader.getLocation();
        String biome = l.getBlock().getBiome().getKey().getKey().replace('_', ' ');
        int left = this.getConfig().getInt("duration-minutes") * 60 - this.alive;
        boolean bl = exact = left <= this.getConfig().getInt("exact-seconds", 180);
        int round = this.alive < 180 ? 500 : (this.alive < 420 ? 200 : 100);
        String[] sides = new String[]{"\u0441\u0435\u0432\u0435\u0440 \u2191", "\u0441\u0435\u0432\u0435\u0440\u043e-\u0432\u043e\u0441\u0442\u043e\u043a \u2197", "\u0432\u043e\u0441\u0442\u043e\u043a \u2192", "\u044e\u0433\u043e-\u0432\u043e\u0441\u0442\u043e\u043a \u2198", "\u044e\u0433 \u2193", "\u044e\u0433\u043e-\u0437\u0430\u043f\u0430\u0434 \u2199", "\u0437\u0430\u043f\u0430\u0434 \u2190", "\u0441\u0435\u0432\u0435\u0440\u043e-\u0437\u0430\u043f\u0430\u0434 \u2196"};
        String coords = exact ? "&a\u0422\u043e\u0447\u043d\u044b\u0435 \u043a\u043e\u043e\u0440\u0434\u0438\u043d\u0430\u0442\u044b: &f" + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ() : "\u0420\u0430\u0439\u043e\u043d: X \u2248 &f" + Math.round(l.getX() / (double)round) * (long)round + "&7, Z \u2248 &f" + Math.round(l.getZ() / (double)round) * (long)round;
        for (Player p : Bukkit.getOnlinePlayers()) {
            DevilPlugin.msg((CommandSender)p, "&8&m          &r &4\u0422\u043e\u0440\u0433\u043e\u0432\u0435\u0446 &7\u0443\u0439\u0434\u0451\u0442 \u0447\u0435\u0440\u0435\u0437 &f" + Math.max(1, (left + 59) / 60) + " \u043c\u0438\u043d.");
            DevilPlugin.msg((CommandSender)p, "\u0411\u0438\u043e\u043c: &f" + biome + "&7, \u0432\u044b\u0441\u043e\u0442\u0430: &f" + l.getBlockY());
            if (p.getWorld().equals((Object)l.getWorld())) {
                double dx = l.getX() - p.getLocation().getX();
                double dz = l.getZ() - p.getLocation().getZ();
                int side = Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8);
                long dist = Math.max(1L, Math.round(Math.hypot(dx, dz) / 50.0)) * 50L;
                DevilPlugin.msg((CommandSender)p, "\u041e\u0442 \u0442\u0435\u0431\u044f: &f" + sides[side] + "&7, \u043e\u043a\u043e\u043b\u043e &f" + dist + " &7\u0431\u043b\u043e\u043a\u043e\u0432");
            }
            DevilPlugin.msg((CommandSender)p, coords);
        }
    }

    private void remove(String reason) {
        ++this.session;
        this.searching = false;
        this.idle = 0;
        if (this.trader == null) {
            return;
        }
        this.trader.getLocation().getChunk().removePluginChunkTicket((Plugin)this);
        this.trader.remove();
        this.trader = null;
        this.tower.forEach((block, data) -> block.setBlockData(data, false));
        this.tower.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!(p.getOpenInventory().getTopInventory().getHolder() instanceof Holder)) continue;
            p.closeInventory();
        }
        if (reason != null) {
            this.all(reason);
        }
    }

    private void buildMenu() {
        int i;
        this.stock.clear();
        this.used.clear();
        this.slots.clear();
        ConfigurationSection deals = this.getConfig().getConfigurationSection("deals");
        if (deals != null) {
            for (String id : deals.getKeys(false)) {
                if (this.slots.size() == 4) break;
                this.slots.add(id);
                this.stock.put(id, deals.getInt(id + ".stock"));
            }
        }
        Holder holder = new Holder();
        this.menu = holder.inv = Bukkit.createInventory((InventoryHolder)holder, (int)27, (Component)DevilPlugin.text("&8\u2726 &4&l\u0421\u0434\u0435\u043b\u043a\u0430 \u0441 \u0434\u044c\u044f\u0432\u043e\u043b\u043e\u043c &8\u2726"));
        for (i = 0; i < 27; ++i) {
            boolean edge;
            boolean bl = edge = i < 9 || i > 17 || i % 9 == 0 || i % 9 == 8;
            this.menu.setItem(i, this.named(edge ? (i % 2 == 0 ? Material.RED_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE) : Material.GRAY_STAINED_GLASS_PANE, " "));
        }
        this.menu.setItem(4, this.info());
        for (i = 0; i < this.slots.size(); ++i) {
            this.draw(i);
        }
    }

    private static int position(int index, int count) {
        int[][] layout = new int[][]{{13}, {11, 15}, {11, 13, 15}, {10, 12, 14, 16}};
        return layout[count - 1][index];
    }

    private ItemStack info() {
        String[] pairs;
        HashMap<String, Object> names = new HashMap<String, Object>();
        for (String pair : pairs = new String[]{"sphere=&a\u0421\u0444\u0435\u0440\u0430", "talisman=&a\u0422\u0430\u043b\u0438\u0441\u043c\u0430\u043d", "tnt=&a\u0414\u0438\u043d\u0430\u043c\u0438\u0442", "pickaxe=&a\u041a\u0438\u0440\u043a\u0430 X", "netherite_armor=&a\u041d\u0435\u0437\u0435\u0440\u0438\u0442\u043e\u0432\u0430\u044f \u0431\u0440\u043e\u043d\u044f", "diamond_armor=&a\u0410\u043b\u043c\u0430\u0437\u043d\u0430\u044f \u0431\u0440\u043e\u043d\u044f", "sword=&a\u041a\u043b\u0438\u043d\u043e\u043a", "elytra=&a\u042d\u043b\u0438\u0442\u0440\u044b", "shulker=&a\u0428\u0430\u043b\u043a\u0435\u0440", "diamonds=&a\u0410\u043b\u043c\u0430\u0437\u044b", "apples=&a\u0417\u043e\u043b\u043e\u0442\u044b\u0435 \u044f\u0431\u043b\u043e\u043a\u0438", "totem=&a\u0422\u043e\u0442\u0435\u043c", "explosion=&c\u0412\u0437\u0440\u044b\u0432", "curse=&c\u041f\u0440\u043e\u043a\u043b\u044f\u0442\u0438\u0435", "trash=&c\u041c\u0443\u0441\u043e\u0440", "levitation=&c\u041f\u043e\u043b\u0451\u0442 \u0432 \u043d\u0435\u0431\u043e", "poison=&c\u041e\u0442\u0440\u0430\u0432\u043b\u0435\u043d\u0438\u0435"}) {
            String[] kv = pair.split("=");
            names.put(kv[0], kv[1]);
        }
        List loot = this.getConfig().getStringList("loot");
        int total = 0;
        for (Object line : loot) {
            total += Integer.parseInt(((String)line).split(":")[1].trim());
        }
        ArrayList<Component> lore = new ArrayList<Component>();
        for (String line : loot) {
            String[] parts = line.split(":");
            int percent = Math.round((float)Integer.parseInt(parts[1].trim()) * 100.0f / (float)Math.max(1, total));
            lore.add(DevilPlugin.text((String)((Object)names.getOrDefault(parts[0].trim(), "&7" + parts[0])) + " &8\u2014 &f" + percent + "%"));
        }
        ItemStack book = this.named(Material.ENCHANTED_BOOK, "&6&l\u0427\u0442\u043e \u043c\u043e\u0436\u043d\u043e \u043f\u043e\u043b\u0443\u0447\u0438\u0442\u044c");
        ItemMeta meta = book.getItemMeta();
        meta.lore(lore);
        meta.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ADDITIONAL_TOOLTIP});
        book.setItemMeta(meta);
        return book;
    }

    private void draw(int slot) {
        String id = this.slots.get(slot);
        ConfigurationSection d = this.getConfig().getConfigurationSection("deals." + id);
        Material icon = Material.matchMaterial((String)d.getString("icon", "PAPER"));
        ItemStack item = new ItemStack(icon == null ? Material.PAPER : icon);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(DevilPlugin.text(d.getString("name", id)));
        meta.lore(List.of(DevilPlugin.text(" "), DevilPlugin.text("&7\u0426\u0435\u043d\u0430: &e" + d.getInt("price") + ("diamonds".equals(d.getString("currency")) ? " \u0430\u043b\u043c\u0430\u0437\u043e\u0432" : "$")), DevilPlugin.text("&7\u041e\u0441\u0442\u0430\u043b\u043e\u0441\u044c \u043d\u0430 \u0432\u0441\u0435\u0445: &f" + String.valueOf(this.stock.get(id))), DevilPlugin.text("&7\u041e\u0434\u043d\u043e\u043c\u0443 \u0438\u0433\u0440\u043e\u043a\u0443: &f\u0434\u043e " + this.getConfig().getInt("per-player", 3) + " \u0440\u0430\u0437"), DevilPlugin.text(" "), DevilPlugin.text("&8\u0414\u044c\u044f\u0432\u043e\u043b \u043d\u0435 \u0434\u0430\u0451\u0442 \u0433\u0430\u0440\u0430\u043d\u0442\u0438\u0439..."), DevilPlugin.text(this.stock.get(id) > 0 ? "&a\u25b6 \u041d\u0430\u0436\u043c\u0438, \u0447\u0442\u043e\u0431\u044b \u0440\u0438\u0441\u043a\u043d\u0443\u0442\u044c" : "&c\u2716 \u0420\u0430\u0441\u043a\u0443\u043f\u043b\u0435\u043d\u043e")));
        item.setItemMeta(meta);
        this.menu.setItem(DevilPlugin.position(slot, this.slots.size()), item);
    }

    private boolean pay(Player p, ConfigurationSection d) {
        int price = d.getInt("price");
        if ("diamonds".equals(d.getString("currency"))) {
            ItemStack diamonds = new ItemStack(Material.DIAMOND, price);
            if (!p.getInventory().containsAtLeast(new ItemStack(Material.DIAMOND), price)) {
                return false;
            }
            p.getInventory().removeItem(new ItemStack[]{diamonds});
            return true;
        }
        if (this.getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider eco = this.getServer().getServicesManager().getRegistration(Economy.class);
        return eco != null && ((Economy)eco.getProvider()).has((OfflinePlayer)p, (double)price) && ((Economy)eco.getProvider()).withdrawPlayer((OfflinePlayer)p, (double)price).transactionSuccess();
    }

    private void deal(Player p, int slot) {
        String id = this.slots.get(slot);
        ConfigurationSection d = this.getConfig().getConfigurationSection("deals." + id);
        if (d == null) {
            return;
        }
        if (this.stock.get(id) <= 0) {
            DevilPlugin.msg((CommandSender)p, "\u0412\u0441\u0451 \u0440\u0430\u0441\u043a\u0443\u043f\u043b\u0435\u043d\u043e.");
            return;
        }
        String key = String.valueOf(p.getUniqueId()) + ":" + id;
        int limit = this.getConfig().getInt("per-player", 3);
        if (this.used.getOrDefault(key, 0) >= limit) {
            DevilPlugin.msg((CommandSender)p, "\u042d\u0442\u043e\u0442 \u043a\u043e\u043d\u0442\u0440\u0430\u043a\u0442 \u0442\u044b \u0437\u0430\u043a\u043b\u044e\u0447\u0438\u043b \u0443\u0436\u0435 " + limit + " \u0440\u0430\u0437\u0430.");
            return;
        }
        if (p.getInventory().firstEmpty() == -1) {
            DevilPlugin.msg((CommandSender)p, "\u041e\u0441\u0432\u043e\u0431\u043e\u0434\u0438 \u0441\u043b\u043e\u0442 \u0432 \u0438\u043d\u0432\u0435\u043d\u0442\u0430\u0440\u0435.");
            return;
        }
        if (!this.pay(p, d)) {
            DevilPlugin.msg((CommandSender)p, "\u041d\u0435 \u0445\u0432\u0430\u0442\u0430\u0435\u0442 \u043f\u043b\u0430\u0442\u044b.");
            return;
        }
        this.used.merge(key, 1, Integer::sum);
        this.stock.merge(id, -1, Integer::sum);
        this.draw(slot);
        p.closeInventory();
        this.roll(p);
    }

    private void roll(Player p) {
        ArrayList<String[]> table = new ArrayList<String[]>();
        int total = 0;
        for (String line : this.getConfig().getStringList("loot")) {
            String[] parts = line.split(":");
            table.add(parts);
            total += Integer.parseInt(parts[1].trim());
        }
        if (total <= 0) {
            return;
        }
        int n = ThreadLocalRandom.current().nextInt(total);
        for (String[] parts : table) {
            if ((n -= Integer.parseInt(parts[1].trim())) >= 0) continue;
            this.apply(p, parts[0].trim());
            return;
        }
    }

    private void apply(Player p, String type) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String[] pieces = new String[]{"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
        String piece = pieces[random.nextInt(4)];
        switch (type) {
            case "sphere": {
                this.win(p, this.relic("CRYSTAL", "HOLIDAY", "FIRES", "BLIZZARD"), "\u0441\u0444\u0435\u0440\u0443");
                break;
            }
            case "talisman": {
                this.win(p, this.relic("SNOWFLAKE", "FIR", "GIFT", "MIDNIGHT"), "\u0442\u0430\u043b\u0438\u0441\u043c\u0430\u043d");
                break;
            }
            case "tnt": {
                this.win(p, this.customTnt(), "\u0434\u0438\u043d\u0430\u043c\u0438\u0442");
                break;
            }
            case "pickaxe": {
                ItemStack item = this.named(Material.NETHERITE_PICKAXE, "&4\u041a\u0438\u0440\u043a\u0430 \u0434\u044c\u044f\u0432\u043e\u043b\u0430");
                item.addUnsafeEnchantment(Enchantment.EFFICIENCY, 10);
                this.win(p, item, "\u043a\u0438\u0440\u043a\u0443 \u0441 \u044d\u0444\u0444\u0435\u043a\u0442\u0438\u0432\u043d\u043e\u0441\u0442\u044c\u044e X");
                break;
            }
            case "netherite_armor": {
                this.win(p, this.armor("NETHERITE_" + piece, 5), "\u0430\u0434\u0441\u043a\u0443\u044e \u043d\u0435\u0437\u0435\u0440\u0438\u0442\u043e\u0432\u0443\u044e \u0431\u0440\u043e\u043d\u044e");
                break;
            }
            case "diamond_armor": {
                this.win(p, this.armor("DIAMOND_" + piece, 4), "\u0430\u043b\u043c\u0430\u0437\u043d\u0443\u044e \u0431\u0440\u043e\u043d\u044e");
                break;
            }
            case "sword": {
                ItemStack item = this.named(Material.NETHERITE_SWORD, "&5\u041a\u043b\u0438\u043d\u043e\u043a \u0441\u0434\u0435\u043b\u043a\u0438");
                item.addUnsafeEnchantment(Enchantment.SHARPNESS, 6);
                item.addUnsafeEnchantment(Enchantment.LOOTING, 3);
                this.win(p, item, "\u043a\u043b\u0438\u043d\u043e\u043a \u0441\u0434\u0435\u043b\u043a\u0438");
                break;
            }
            case "diamonds": {
                this.win(p, new ItemStack(Material.DIAMOND, 16), "\u0430\u043b\u043c\u0430\u0437\u044b");
                break;
            }
            case "apples": {
                this.win(p, new ItemStack(Material.GOLDEN_APPLE, 6), "\u0437\u043e\u043b\u043e\u0442\u044b\u0435 \u044f\u0431\u043b\u043e\u043a\u0438");
                break;
            }
            case "elytra": {
                this.win(p, new ItemStack(Material.ELYTRA), "\u044d\u043b\u0438\u0442\u0440\u044b");
                break;
            }
            case "shulker": {
                this.win(p, new ItemStack(Material.SHULKER_BOX), "\u0448\u0430\u043b\u043a\u0435\u0440");
                break;
            }
            case "totem": {
                this.win(p, new ItemStack(Material.TOTEM_OF_UNDYING), "\u0442\u043e\u0442\u0435\u043c");
                break;
            }
            case "explosion": {
                p.getWorld().createExplosion(p.getLocation(), (float)this.getConfig().getDouble("explosion-power"), false, false);
                this.lose(p, "\u0432\u0437\u043b\u0435\u0442\u0435\u043b \u043d\u0430 \u0432\u043e\u0437\u0434\u0443\u0445");
                break;
            }
            case "curse": {
                this.curse(p);
                this.lose(p, "\u043f\u043e\u043b\u0443\u0447\u0438\u043b \u043f\u0440\u043e\u043a\u043b\u044f\u0442\u0438\u0435 \u0434\u044c\u044f\u0432\u043e\u043b\u0430");
                break;
            }
            case "trash": {
                Material[] junk = new Material[]{Material.DIRT, Material.ROTTEN_FLESH, Material.POISONOUS_POTATO, Material.DEAD_BUSH};
                p.getInventory().addItem(new ItemStack[]{this.named(junk[random.nextInt(junk.length)], "&8\u041f\u043e\u0434\u0430\u0440\u043e\u043a \u0434\u044c\u044f\u0432\u043e\u043b\u0430")});
                this.lose(p, "\u043a\u0443\u043f\u0438\u043b \u043c\u0443\u0441\u043e\u0440");
                break;
            }
            case "levitation": {
                p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 100, 3));
                this.lose(p, "\u0443\u043b\u0435\u0442\u0435\u043b \u0432 \u043d\u0435\u0431\u043e");
                break;
            }
            case "poison": {
                p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 300, 1));
                p.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 600, 2));
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 200, 0));
                this.lose(p, "\u0431\u044b\u043b \u043e\u0442\u0440\u0430\u0432\u043b\u0435\u043d");
                break;
            }
            default: {
                this.getLogger().warning("\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u044b\u0439 \u0442\u0438\u043f \u043b\u0443\u0442\u0430: " + type);
            }
        }
    }

    private void win(Player p, ItemStack item, String what) {
        p.getInventory().addItem(new ItemStack[]{item});
        this.all("&a" + p.getName() + " \u0432\u044b\u0431\u0438\u043b \u0443 \u0434\u044c\u044f\u0432\u043e\u043b\u0430 " + what + "!");
    }

    private void lose(Player p, String what) {
        this.all("&c" + p.getName() + " " + what + " \u043f\u043e\u0441\u043b\u0435 \u0441\u0434\u0435\u043b\u043a\u0438!");
    }

    private ItemStack named(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(DevilPlugin.text(name));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack armor(String material, int protection) {
        ItemStack item = this.named(Material.valueOf((String)material), "&4\u0411\u0440\u043e\u043d\u044f \u0434\u044c\u044f\u0432\u043e\u043b\u0430");
        item.addUnsafeEnchantment(Enchantment.PROTECTION, protection);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    ItemStack relic(String ... ids) {
        try {
            Plugin plugin = this.getServer().getPluginManager().getPlugin("NymbusRelics");
            Class<?> type = Class.forName("me.nymbus.relics.Relic", true, plugin.getClass().getClassLoader());
            Object relic = type.getField(ids[ThreadLocalRandom.current().nextInt(ids.length)]).get(null);
            Method method = plugin.getClass().getDeclaredMethod("createItem", type);
            method.setAccessible(true);
            return (ItemStack)method.invoke((Object)plugin, relic);
        }
        catch (Exception e) {
            this.getLogger().warning("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0432\u044b\u0434\u0430\u0442\u044c \u043f\u0440\u0435\u0434\u043c\u0435\u0442 \u0438\u0437 NymbusRelics: " + String.valueOf(e));
            return new ItemStack(Material.DIAMOND, 32);
        }
    }

    private ItemStack customTnt() {
        try {
            Plugin plugin = this.getServer().getPluginManager().getPlugin("CustomTnt");
            Class<?> manager = Class.forName("com.modencore.customtnt.CustomTntManager", true, plugin.getClass().getClassLoader());
            ArrayList<Object> all = new ArrayList<Object>((List)manager.getMethod("getAll", new Class[0]).invoke(null, new Object[0]));
            all.sort(Comparator.comparingInt(t -> DevilPlugin.number(t, "getPower") + DevilPlugin.number(t, "getRadius")));
            int n = all.size();
            int total = 0;
            for (int i = 1; i <= n; ++i) {
                total += i * i;
            }
            int roll = ThreadLocalRandom.current().nextInt(total);
            for (int i = 0; i < n; ++i) {
                if ((roll -= (n - i) * (n - i)) >= 0) continue;
                Object tnt = all.get(i);
                return ((ItemStack)tnt.getClass().getMethod("getItemStack", new Class[0]).invoke(tnt, new Object[0])).clone();
            }
        }
        catch (Exception e) {
            this.getLogger().warning("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0432\u044b\u0434\u0430\u0442\u044c \u0434\u0438\u043d\u0430\u043c\u0438\u0442: " + String.valueOf(e));
        }
        return new ItemStack(Material.TNT, 8);
    }

    private static int number(Object tnt, String getter) {
        try {
            return (Integer)tnt.getClass().getMethod(getter, new Class[0]).invoke(tnt, new Object[0]);
        }
        catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    private void curse(Player p) {
        ItemStack item = new ItemStack(Material.CARVED_PUMPKIN);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(DevilPlugin.text("&4\u041f\u0440\u043e\u043a\u043b\u044f\u0442\u0430\u044f \u043c\u0430\u0441\u043a\u0430"));
        meta.addEnchant(Enchantment.BINDING_CURSE, 1, true);
        meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        item.setItemMeta(meta);
        if (p.getInventory().getHelmet() == null) {
            p.getInventory().setHelmet(item);
        } else {
            p.getInventory().addItem(new ItemStack[]{item});
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 1200, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 1200, 0));
        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 300, 0));
    }

    @EventHandler
    public void onTalk(PlayerInteractEntityEvent e) {
        if (this.trader == null || !e.getRightClicked().equals((Object)this.trader)) {
            return;
        }
        e.setCancelled(true);
        e.getPlayer().openInventory(this.menu);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (this.trader != null && e.getEntity().equals((Object)this.trader)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        HumanEntity humanEntity;
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder)) {
            return;
        }
        e.setCancelled(true);
        if (this.trader == null || !((humanEntity = e.getWhoClicked()) instanceof Player)) {
            return;
        }
        Player p = (Player)humanEntity;
        for (int i = 0; i < this.slots.size(); ++i) {
            if (e.getRawSlot() != DevilPlugin.position(i, this.slots.size())) continue;
            this.deal(p, i);
            return;
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }

    private void status(CommandSender s) {
        int interval = this.getConfig().getInt("interval-minutes") * 60;
        if (this.siege.isRunning()) {
            DevilPlugin.santa(s, "Сейчас идёт &fЛедяная Осада&7.");
        } else if (this.riftActive()) {
            DevilPlugin.santa(s, "\u0421\u0435\u0439\u0447\u0430\u0441 \u0438\u0434\u0451\u0442 &f\u0414\u043e\u0436\u0434\u044c \u0420\u0430\u0437\u043b\u043e\u043c\u0430&7. \u0421\u043b\u0435\u0434\u0443\u044e\u0449\u0438\u0439: &f\u041a\u0440\u0430\u0441\u043d\u0430\u044f \u0417\u0432\u0435\u0437\u0434\u0430");
        } else if (this.star.active()) {
            DevilPlugin.santa(s, "\u0421\u0435\u0439\u0447\u0430\u0441 \u0438\u0434\u0451\u0442 &f\u041a\u0440\u0430\u0441\u043d\u0430\u044f \u0417\u0432\u0435\u0437\u0434\u0430&7. \u0421\u043b\u0435\u0434\u0443\u044e\u0449\u0438\u0439: &f\u0421\u0434\u0435\u043b\u043a\u0430 \u0441 \u0434\u044c\u044f\u0432\u043e\u043b\u043e\u043c");
        } else if (this.trader != null) {
            DevilPlugin.santa(s, "\u0421\u0435\u0439\u0447\u0430\u0441 \u0438\u0434\u0451\u0442 &f\u0421\u0434\u0435\u043b\u043a\u0430 \u0441 \u0434\u044c\u044f\u0432\u043e\u043b\u043e\u043c&7. \u0421\u043b\u0435\u0434\u0443\u044e\u0449\u0438\u0439: &f" + this.nextName());
        } else if (interval <= 0) {
            DevilPlugin.santa(s, "\u0410\u0432\u0442\u043e\u0438\u0432\u0435\u043d\u0442\u044b \u0432\u044b\u043a\u043b\u044e\u0447\u0435\u043d\u044b.");
        } else if (this.idle >= interval) {
            DevilPlugin.santa(s, "\u0421\u043b\u0435\u0434\u0443\u044e\u0449\u0438\u0439: &f" + this.nextName() + "&7, \u0436\u0434\u0451\u043c \u0438\u0433\u0440\u043e\u043a\u043e\u0432.");
        } else {
            DevilPlugin.santa(s, "\u0421\u043b\u0435\u0434\u0443\u044e\u0449\u0438\u0439: &f" + this.nextName() + " &7\u0447\u0435\u0440\u0435\u0437 &f" + (interval - this.idle + 59) / 60 + " \u043c\u0438\u043d.");
        }
    }

    public boolean onCommand(CommandSender s, Command c, String label, String[] args) {
        if (args.length == 0) {
            this.status(s);
            return true;
        }
        if (!s.hasPermission("nymbusevent.admin")) {
            DevilPlugin.santa(s, "\u042d\u0442\u0430 \u043a\u043e\u043c\u0430\u043d\u0434\u0430 \u0442\u043e\u043b\u044c\u043a\u043e \u0434\u043b\u044f \u0430\u0434\u043c\u0438\u043d\u043e\u0432.");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "start": {
                String name;
                String string = name = args.length > 1 ? args[1].toLowerCase() : "";
                if (this.busy() || this.siege.isRunning()) {
                    DevilPlugin.santa(s, "\u0421\u043d\u0430\u0447\u0430\u043b\u0430 \u0434\u043e\u0436\u0434\u0438\u0441\u044c \u043a\u043e\u043d\u0446\u0430 \u0438\u0432\u0435\u043d\u0442\u0430 \u0438\u043b\u0438 \u043d\u0430\u043f\u0438\u0448\u0438 /event stop.");
                    break;
                }
                if (name.equals("siege")) {
                    this.siege.start(s);
                    break;
                }
                if (name.equals("devil")) {
                    this.spawn(0);
                    break;
                }
                if (name.equals("star")) {
                    this.star.start();
                    break;
                }
                if (name.equals("rift") && this.hasRift()) {
                    Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)"rift start");
                    break;
                }
                DevilPlugin.santa(s, "/event start <devil|rift|star|siege>");
                break;
            }
            case "stop": {
                this.siege.stop();
                this.remove("\u0422\u043e\u0440\u0433\u043e\u0432\u0435\u0446 \u0438\u0441\u0447\u0435\u0437.");
                this.star.end("\u0418\u0432\u0435\u043d\u0442 \u043e\u0441\u0442\u0430\u043d\u043e\u0432\u043b\u0435\u043d.");
                if (!this.riftActive()) break;
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)"rift stop");
                break;
            }
            case "tp": {
                if (s instanceof Player) {
                    Player p = (Player)s;
                    if (this.siege.isRunning()) {
                        p.teleport(this.siege.entrance());
                        break;
                    }
                    if (this.trader != null) {
                        p.teleport(this.trader.getLocation());
                        break;
                    }
                }
                DevilPlugin.santa(s, "\u0422\u0435\u043b\u0435\u043f\u043e\u0440\u0442 \u0435\u0441\u0442\u044c \u0442\u043e\u043b\u044c\u043a\u043e \u043a \u0442\u043e\u0440\u0433\u043e\u0432\u0446\u0443, \u043a\u043e\u0433\u0434\u0430 \u0438\u0434\u0451\u0442 \u0435\u0433\u043e \u0438\u0432\u0435\u043d\u0442.");
                break;
            }
            case "reload": {
                this.reloadConfig();
                this.siege.stop();
                this.remove(null);
                this.star.end(null);
                DevilPlugin.santa(s, "\u041a\u043e\u043d\u0444\u0438\u0433 \u043f\u0435\u0440\u0435\u0437\u0430\u0433\u0440\u0443\u0436\u0435\u043d.");
                break;
            }
            default: {
                DevilPlugin.santa(s, "/event [start|stop|tp|reload]");
            }
        }
        return true;
    }

    private static final class Holder
    implements InventoryHolder {
        Inventory inv;

        private Holder() {
        }

        public Inventory getInventory() {
            return this.inv;
        }
    }
}

