package me.nymbus.devil.siege;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

final class SiegeBoss {
    final Map<UUID, Double> damage = new HashMap<>();
    private final IceSiege siege;
    private final Location home;
    private final WitherSkeleton entity;
    private final BossBar bar = Bukkit.createBossBar("§b§lЛедяной Страж", BarColor.BLUE, BarStyle.SEGMENTED_10);
    private final List<Entity> guards = new ArrayList<>();
    private final double maxHp;
    private boolean enraged;
    private int seconds;

    SiegeBoss(IceSiege siege, Location home) {
        this.siege = siege;
        this.home = home;
        double hp = siege.cfg.getDouble("boss.hp", 1000);
        entity = home.getWorld().spawn(home, WitherSkeleton.class, s -> {
            s.customName(IceSiege.color("&b&lЛедяной Страж"));
            s.setCustomNameVisible(true);
            s.setPersistent(false);
            s.setRemoveWhenFarAway(false);
            s.setGlowing(true);
            attr(s, "max_health", hp);
            attr(s, "scale", siege.cfg.getDouble("boss.scale", 1.6));
            attr(s, "attack_damage", siege.cfg.getDouble("boss.damage", 14));
            attr(s, "knockback_resistance", 1);
            attr(s, "follow_range", 40);
            EntityEquipment eq = s.getEquipment();
            eq.setHelmet(item(Material.DIAMOND_HELMET, Enchantment.PROTECTION, 4));
            eq.setChestplate(item(Material.DIAMOND_CHESTPLATE, Enchantment.PROTECTION, 4));
            eq.setLeggings(item(Material.DIAMOND_LEGGINGS, Enchantment.PROTECTION, 4));
            eq.setBoots(item(Material.DIAMOND_BOOTS, Enchantment.PROTECTION, 4));
            eq.setItemInMainHand(item(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5));
        });
        // лимит max_health в spigot.yml может быть ниже заданного
        maxHp = max();
        entity.setHealth(maxHp);
    }

    private double max() {
        return entity.getAttribute(attribute("max_health")).getValue();
    }

    private static Attribute attribute(String name) {
        Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(name));
        return a != null ? a : Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic." + name)); // 1.21–1.21.1
    }

    private static void attr(LivingEntity e, String name, double value) {
        Attribute a = attribute(name);
        if (a != null && e.getAttribute(a) != null) e.getAttribute(a).setBaseValue(value);
    }

    private static ItemStack item(Material m, Enchantment e, int level) {
        ItemStack i = new ItemStack(m);
        i.addUnsafeEnchantment(e, level);
        return i;
    }

    boolean is(Entity e) { return e.getUniqueId().equals(entity.getUniqueId()); }

    void damaged(EntityDamageEvent e) {
        double dealt = Math.min(e.getFinalDamage(), entity.getHealth());
        if (e instanceof EntityDamageByEntityEvent by) {
            Entity d = by.getDamager();
            if (d instanceof Projectile pr && pr.getShooter() instanceof Player p) d = p;
            if (d instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) d = p;
            if (d instanceof Player p) damage.merge(p.getUniqueId(), dealt, Double::sum);
        }
        double left = entity.getHealth() - e.getFinalDamage();
        bar.setProgress(Math.max(0, Math.min(1, left / maxHp)));
        if (!enraged && left > 0 && left <= maxHp / 2) enrage();
    }

    private void enrage() {
        enraged = true;
        int time = siege.cfg.getInt("boss.shield-seconds", 12) * 20;
        entity.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, time, 2));
        entity.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, time * 3, 0));
        entity.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, time * 3, 0));
        for (int i = 0; i < siege.cfg.getInt("boss.guards", 4); i++) {
            WitherSkeleton g = home.getWorld().spawn(home.clone().add((i % 2 == 0 ? 3 : -3), 0, (i / 2 == 0 ? 3 : -2)), WitherSkeleton.class);
            g.customName(IceSiege.color("&3Страж трона"));
            g.setPersistent(false);
            g.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
            g.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
            g.getEquipment().setHelmetDropChance(0);
            g.getEquipment().setItemInMainHandDropChance(0);
            attr(g, "max_health", 60);
            g.setHealth(60);
            guards.add(g);
        }
        siege.broadcast("&3&lСтраж призвал охрану и покрылся ледяным щитом!");
    }

    void chill(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 1));
        p.setFreezeTicks(p.getMaxFreezeTicks() + 60);
    }

    void tick() {
        if (!entity.isValid()) return;
        seconds++;
        if (entity.getLocation().distanceSquared(home) > 144) entity.teleport(home);
        entity.getWorld().spawnParticle(Particle.SNOWFLAKE, entity.getLocation().add(0, 2, 0), 40, 0.8, 1.2, 0.8, 0.02);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().equals(home.getWorld()) && p.getLocation().distanceSquared(home) < 2500) bar.addPlayer(p);
            else bar.removePlayer(p);
        }
        bar.setProgress(Math.max(0, Math.min(1, entity.getHealth() / maxHp)));
        if (seconds % Math.max(1, siege.cfg.getInt("boss.blast-seconds", 8)) == 0) {
            entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_HURT_FREEZE, 3f, 0.6f);
            entity.getWorld().spawnParticle(Particle.SNOWFLAKE, entity.getLocation().add(0, 1, 0), 300, 4, 1, 4, 0.1);
            for (Player p : entity.getWorld().getNearbyPlayers(entity.getLocation(), 7)) {
                if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
                Vector v = p.getLocation().toVector().subtract(entity.getLocation().toVector()).setY(0);
                if (v.lengthSquared() < 0.01) v = new Vector(1, 0, 0);
                p.damage(siege.cfg.getDouble("boss.blast-damage", 8), entity);
                p.setVelocity(v.normalize().multiply(1.5).setY(0.6));
                chill(p);
            }
        }
    }

    void remove() {
        bar.removeAll();
        guards.forEach(Entity::remove);
        if (!entity.isDead()) entity.remove();
    }
}
