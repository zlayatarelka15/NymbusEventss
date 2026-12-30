package me.nymbus.devil.siege;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.util.*;

public final class IceSiege implements Listener {
    enum Phase { IDLE, TOWERS, GATE, YARD, BOSS, ESCAPE }
    private static final int HALF = 24, TOWER_DIST = 40, ARENA = 50, WALL = 13;

    final JavaPlugin plugin;
    FileConfiguration cfg;
    SiegeLoot loot;
    Phase phase = Phase.IDLE;
    Location center;
    private SiegeBoss boss;
    private CustomTntHook tntHook;
    private org.bukkit.scheduler.BukkitTask task;
    private final Map<Block, BlockData> original = new LinkedHashMap<>();
    private final Map<Location, Double> towers = new LinkedHashMap<>(); // основание -> hp
    private final List<Block> gate = new ArrayList<>(), door = new ArrayList<>(), veins = new ArrayList<>(), chests = new ArrayList<>();
    private final List<Entity> mobs = new ArrayList<>();
    private final Set<UUID> participants = new HashSet<>();
    private final Set<Chunk> tickets = new HashSet<>();
    private double gateHp;
    private int elapsed, phaseTime;
    private boolean oldPvp;

    public IceSiege(JavaPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        SiegeSchedule.start(this);
    }

    public Location entrance() { return center.clone().add(0.5, 0, HALF + 6.5); }

    public boolean isRunning() { return phase != Phase.IDLE; }

    public void start(CommandSender sender) {
        if (isRunning()) { sender.sendMessage("§cОсада уже идёт."); return; }
        File file = new File(plugin.getDataFolder(), "siege.yml");
        if (!file.exists()) plugin.saveResource("siege.yml", false);
        cfg = YamlConfiguration.loadConfiguration(file);
        if (sender instanceof Player p) center = p.getLocation().getBlock().getLocation();
        else {
            World w = Bukkit.getWorld(cfg.getString("center.world", "world"));
            if (w == null) { sender.sendMessage("§cМир не найден."); return; }
            int x = cfg.getInt("center.x"), z = cfg.getInt("center.z");
            center = new Location(w, x, w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1, z);
        }
        Map<Block, Material> plan = plan();
        for (Block b : plan.keySet())
            if (b.getState() instanceof TileState) {
                sender.sendMessage("§cНа месте арены есть чужие контейнеры/механизмы, выбери другое место.");
                gate.clear(); door.clear(); towers.clear();
                return;
            }
        plan.forEach(this::set);
        for (int x = (center.getBlockX() - ARENA) >> 4; x <= (center.getBlockX() + ARENA) >> 4; x++)
            for (int z = (center.getBlockZ() - ARENA) >> 4; z <= (center.getBlockZ() + ARENA) >> 4; z++) {
                Chunk c = center.getWorld().getChunkAt(x, z);
                if (c.addPluginChunkTicket(plugin)) tickets.add(c);
            }
        loot = new SiegeLoot(this);
        tntHook = CustomTntHook.register(this);
        oldPvp = center.getWorld().getPVP();
        center.getWorld().setPVP(true);
        gateHp = cfg.getDouble("gate-hp", 100);
        elapsed = 0;
        next(Phase.TOWERS, "&b&lЛедяная Осада! &fВзорвите 3 ледяные вышки: &e" + center.getBlockX() + " " + center.getBlockY() + " " + center.getBlockZ());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private Map<Block, Material> plan() {
        Map<Block, Material> m = new LinkedHashMap<>();
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++) {
                m.put(at(x, -1, z), Material.SNOW_BLOCK);
                boolean wall = Math.abs(x) == HALF || Math.abs(z) == HALF;
                for (int y = 0; y < WALL; y++) {
                    Block b = at(x, y, z);
                    boolean inner = z == -3 && !wall;
                    m.put(b, wall || inner ? Material.PACKED_ICE : Material.AIR);
                    if (z == HALF && Math.abs(x) <= 3 && y < 7) { gate.add(b); m.put(b, Material.DARK_OAK_PLANKS); }
                    if (inner && Math.abs(x) <= 3 && y < 7) door.add(b);
                }
            }
        SiegeCastle.build(plugin, m, center);
        gate.forEach(b -> m.put(b, Material.DARK_OAK_PLANKS));
        door.forEach(b -> m.put(b, Material.DARK_PRISMARINE));
        for (int y = 0; y < 3; y++) m.put(at(0, y, -10), Material.BLUE_ICE); // спинка трона
        for (int[] t : new int[][]{{-TOWER_DIST, 14}, {TOWER_DIST, 14}, {0, -TOWER_DIST}}) {
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++)
                    for (int y = -3; y < 10; y++) m.put(at(t[0] + x, y, t[1] + z), Material.PACKED_ICE);
            m.put(at(t[0], 10, t[1]), Material.SEA_LANTERN);
            towers.put(at(t[0], 0, t[1]).getLocation(), cfg.getDouble("tower-hp", 100));
        }
        return m;
    }

    private Block at(int x, int y, int z) { return center.clone().add(x, y, z).getBlock(); }

    private void set(Block b, Material m) {
        original.putIfAbsent(b, b.getBlockData());
        b.setType(m, false);
    }

    void next(Phase p, String message) {
        phase = p;
        phaseTime = 0;
        broadcast(message);
        center.getWorld().playSound(center, Sound.ENTITY_ENDER_DRAGON_GROWL, 4f, 1f);
    }

    private void tick() {
        if (++elapsed > cfg.getInt("max-minutes", 60) * 60 && phase != Phase.ESCAPE) {
            broadcast("&cВремя вышло, крепость растаяла.");
            stop();
            return;
        }
        phaseTime++;
        center.getWorld().getNearbyPlayers(center, 60).forEach(p -> participants.add(p.getUniqueId()));
        switch (phase) {
            case TOWERS -> towers.forEach((l, hp) -> center.getWorld().spawnParticle(Particle.SNOWFLAKE, l.clone().add(0.5, 11, 0.5), 20, 1, 1, 1, 0));
            case YARD -> {
                mobs.removeIf(e -> !e.isValid());
                if (mobs.isEmpty() || phaseTime > cfg.getInt("yard.max-seconds", 420)) {
                    mobs.forEach(Entity::remove);
                    door.forEach(b -> set(b, Material.AIR));
                    next(Phase.BOSS, "&3&lТронный зал открыт! Ледяной Страж пробудился.");
                    boss = new SiegeBoss(this, center.clone().add(0.5, 0, -7.5));
                }
            }
            case BOSS -> boss.tick();
            case ESCAPE -> {
                for (Player p : online()) p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, false, false));
                int left = cfg.getInt("escape-seconds", 300) - phaseTime;
                online().forEach(p -> p.sendActionBar(color("&cЭвакуация: &f" + left / 60 + ":" + String.format("%02d", left % 60))));
                if (left <= 0) { broadcast("&bОсада окончена."); stop(); }
            }
            default -> { }
        }
    }

    /** Урон по вышкам/воротам от взрыва; id == null — обычный TNT. */
    void blast(Location l, String id) {
        if (phase != Phase.TOWERS && phase != Phase.GATE) return;
        if (!l.getWorld().equals(center.getWorld())) return;
        double dmg = id == null ? cfg.getDouble("tnt-damage.default", 5)
                : cfg.getDouble("tnt-damage." + id, cfg.getDouble("tnt-damage.unknown", 10));
        double r = cfg.getDouble("hit-radius", 6);
        if (phase == Phase.TOWERS) {
            Location hit = towers.keySet().stream().filter(t -> flat(t, l) <= r && Math.abs(l.getY() - t.getY()) <= 14)
                    .min(Comparator.comparingDouble(t -> flat(t, l))).orElse(null);
            if (hit == null) return;
            double hp = towers.get(hit) - dmg;
            actionBar("&bВышка: &f" + (int) Math.max(0, hp) + " HP");
            if (hp > 0) { towers.put(hit, hp); return; }
            towers.remove(hit);
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++)
                    for (int y = 0; y <= 10; y++) set(hit.clone().add(x, y, z).getBlock(), Material.AIR);
            Location drop = hit.clone().add(0.5, 1, 0.5);
            loot.base("tower", drop);
            loot.roll("tower", drop, null);
            broadcast("&bВышка разрушена! Осталось: &f" + towers.size());
            if (towers.isEmpty()) next(Phase.GATE, "&e&lВзорвите южные ворота крепости!");
        } else if (flat(at(0, 0, HALF).getLocation(), l) <= r && Math.abs(l.getY() - center.getY()) <= 8) {
            gateHp -= dmg;
            actionBar("&6Ворота: &f" + (int) Math.max(0, gateHp) + " HP");
            if (gateHp <= 0) yard();
        }
    }

    private void yard() {
        gate.forEach(b -> set(b, Material.AIR));
        next(Phase.YARD, "&a&lВорота пали! Зачистите двор и добудьте ледяные жилы.");
        Random r = new Random();
        for (int i = 0; i < cfg.getInt("yard.mobs", 20); i++) {
            Location l = center.clone().add(r.nextInt(25) - 12 + 0.5, 0, r.nextInt(14) + 0.5);
            Stray s = center.getWorld().spawn(l, Stray.class);
            s.setPersistent(false);
            s.setRemoveWhenFarAway(false);
            s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET)); // чтобы не горел днём
            s.getEquipment().setHelmetDropChance(0);
            mobs.add(s);
        }
        for (int i = 0; i < cfg.getInt("yard.veins", 8); i++) {
            Block b = at(r.nextInt(25) - 12, 0, r.nextInt(14));
            set(b, Material.BLUE_ICE);
            veins.add(b);
        }
    }

    void bossKilled(Location l, Map<UUID, Double> damage) {
        boss = null;
        loot.base("boss", l);
        loot.roll("boss", l, null);
        List<Map.Entry<UUID, Double>> top = damage.entrySet().stream()
                .sorted(Map.Entry.<UUID, Double>comparingByValue().reversed()).limit(3).toList();
        broadcast("&6&l=== Топ урона по Ледяному Стражу ===");
        for (int i = 0; i < top.size(); i++) {
            UUID id = top.get(i).getKey();
            String name = Bukkit.getOfflinePlayer(id).getName();
            if (name == null) continue;
            broadcast("&e" + (i + 1) + ". &f" + name + " &7— &c" + Math.round(top.get(i).getValue()));
            for (String cmd : cfg.getStringList("rewards." + (i + 1))) console(cmd.replace("%player%", name));
            Player p = Bukkit.getPlayer(id);
            if (p != null) loot.roll("top" + (i + 1), p.getLocation(), p);
        }
        next(Phase.ESCAPE, "&d&lКазна открыта! &fУ вас 5 минут, чтобы унести добычу. Вы светитесь!");
        treasury();
    }

    private void treasury() {
        for (int x = -6; x <= 6; x += 3) {
            Block b = at(x, 0, -13);
            set(b, Material.CHEST);
            chests.add(b);
            if (b.getState() instanceof Chest chest) {
                for (ItemStack item : loot.baseItems("treasury"))
                    chest.getBlockInventory().addItem(item);
                for (ItemStack item : loot.rollItems("treasury")) chest.getBlockInventory().addItem(item);
            }
        }
        Location l = center.clone().add(0.5, 2, -10);
        loot.base("treasury", l);
        loot.roll("treasury", l, null);
    }

    public void stop() {
        if (!isRunning()) return;
        phase = Phase.IDLE;
        if (task != null) task.cancel();
        if (boss != null) boss.remove();
        if (tntHook != null) HandlerList.unregisterAll(tntHook);
        mobs.forEach(Entity::remove);
        for (Block b : chests) if (b.getState() instanceof Chest c) c.getBlockInventory().clear();
        original.forEach((b, d) -> b.setBlockData(d, false));
        tickets.forEach(c -> c.removePluginChunkTicket(plugin));
        center.getWorld().setPVP(oldPvp);
        boss = null;
        original.clear(); towers.clear(); gate.clear(); door.clear(); veins.clear();
        chests.clear(); mobs.clear(); participants.clear(); tickets.clear();
    }

    boolean inArena(Location l) {
        return isRunning() && l.getWorld().equals(center.getWorld())
                && Math.abs(l.getX() - center.getX()) <= ARENA && Math.abs(l.getZ() - center.getZ()) <= ARENA
                && l.getY() >= center.getY() - 6 && l.getY() <= center.getY() + 48;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent e) {
        if (!isRunning()) return;
        boolean custom = e.getEntity().getPersistentDataContainer().getKeys().stream()
                .anyMatch(k -> k.getNamespace().equals("customtnt"));
        if (!custom && (e.getEntity() instanceof TNTPrimed || e.getEntity() instanceof org.bukkit.entity.minecart.ExplosiveMinecart))
            blast(e.getLocation(), null);
        e.blockList().removeIf(b -> b.getType() != Material.TNT && inArena(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> inArena(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!inArena(b.getLocation()) || b.getType() == Material.TNT) return;
        e.setCancelled(true);
        if (phase.ordinal() < Phase.YARD.ordinal() || !veins.contains(b) || b.getType() != Material.BLUE_ICE) return;
        b.setType(Material.PACKED_ICE, false);
        loot.base("vein", b.getLocation().add(0.5, 1, 0.5));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isRunning() && veins.contains(b)) b.setType(Material.BLUE_ICE, false);
        }, cfg.getInt("yard.vein-regen-seconds", 30) * 20L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (inArena(e.getBlock().getLocation()) && e.getBlock().getType() != Material.TNT) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v) || !inArena(v.getLocation())) return;
        Entity d = e.getDamager();
        if (d instanceof Player || d instanceof Projectile pr && pr.getShooter() instanceof Player) e.setCancelled(false);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossSuffocate(EntityDamageEvent e) {
        if (boss != null && boss.is(e.getEntity()) && e.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION)
            e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBossDamage(EntityDamageEvent e) {
        if (boss != null && boss.is(e.getEntity())) boss.damaged(e);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBossHit(EntityDamageByEntityEvent e) {
        if (boss != null && boss.is(e.getDamager()) && e.getEntity() instanceof Player p) boss.chill(p);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (boss != null && boss.is(e.getEntity())) {
            e.getDrops().clear();
            e.setDroppedExp(cfg.getInt("boss.exp", 500));
            SiegeBoss dead = boss;
            dead.remove();
            bossKilled(e.getEntity().getLocation(), dead.damage);
        } else if (mobs.contains(e.getEntity())) e.getDrops().clear();
    }

    Collection<Player> online() {
        return participants.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    void console(String cmd) { Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd); }

    static net.kyori.adventure.text.Component color(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }

    void broadcast(String s) { Bukkit.broadcast(color(s)); }

    private void actionBar(String s) { center.getWorld().getNearbyPlayers(center, 60).forEach(p -> p.sendActionBar(color(s))); }

    private static double flat(Location a, Location b) { return Math.hypot(a.getX() + 0.5 - b.getX(), a.getZ() + 0.5 - b.getZ()); }
}
