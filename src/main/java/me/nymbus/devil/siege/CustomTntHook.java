package me.nymbus.devil.siege;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.Plugin;

/** Подписка на CustomTntExploadEvent без compile-зависимости от CustomTnt. */
final class CustomTntHook implements Listener {
    static CustomTntHook register(IceSiege siege) {
        Plugin tnt = Bukkit.getPluginManager().getPlugin("CustomTnt");
        if (tnt == null || !tnt.isEnabled()) return null;
        try {
            Class<? extends Event> type = Class.forName("com.modencore.events.CustomTntExploadEvent",
                    true, tnt.getClass().getClassLoader()).asSubclass(Event.class);
            CustomTntHook hook = new CustomTntHook();
            Bukkit.getPluginManager().registerEvent(type, hook, EventPriority.NORMAL, (l, event) -> {
                if (!type.isInstance(event)) return;
                try {
                    Object custom = type.getMethod("getCustomTnt").invoke(event);
                    EntityExplodeEvent explode = (EntityExplodeEvent) type.getMethod("getEvent").invoke(event);
                    NamespacedKey key = (NamespacedKey) custom.getClass().getMethod("getKey").invoke(custom);
                    siege.blast(explode.getLocation(), key.getKey());
                } catch (ReflectiveOperationException ex) {
                    siege.plugin.getLogger().warning("CustomTnt: " + ex);
                }
            }, siege.plugin);
            return hook;
        } catch (ClassNotFoundException ex) {
            siege.plugin.getLogger().warning("CustomTnt: " + ex);
            return null;
        }
    }
}
