package me.nymbus.devil.siege;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.*;
import java.time.temporal.TemporalAdjusters;

/** Еженедельный автозапуск осады. */
final class SiegeSchedule {
    static void start(IceSiege siege) {
        Bukkit.getScheduler().runTaskTimer(siege.plugin, () -> check(siege), 200L, 400L); // раз в 20 секунд
    }

    private static void check(IceSiege siege) {
        if (siege.isRunning()) return;
        if (siege.plugin instanceof me.nymbus.devil.DevilPlugin d && d.busy()) return;
        File file = new File(siege.plugin.getDataFolder(), "siege.yml");
        if (!file.exists()) siege.plugin.saveResource("siege.yml", false);
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        if (!cfg.getBoolean("schedule.enabled", true)) return;
        try {
            String zone = cfg.getString("schedule.timezone", "");
            LocalDateTime now = LocalDateTime.now(zone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(zone));
            DayOfWeek day = DayOfWeek.valueOf(cfg.getString("schedule.day", "SATURDAY").toUpperCase(java.util.Locale.ROOT));
            LocalTime time = LocalTime.parse(cfg.getString("schedule.time", "19:00"));
            LocalDateTime planned = now.toLocalDate().with(TemporalAdjusters.previousOrSame(day)).atTime(time);
            if (planned.isAfter(now)) planned = planned.minusWeeks(1);
            if (Duration.between(planned, now).toMinutes() >= cfg.getInt("schedule.window-minutes", 30)) return;
            if (Bukkit.getOnlinePlayers().size() < cfg.getInt("schedule.min-players", 1)) return;

            File stateFile = new File(siege.plugin.getDataFolder(), "schedule-state.yml");
            YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
            String key = planned.toLocalDate().toString();
            if (key.equals(state.getString("last"))) return; // на этой неделе уже был
            state.set("last", key);
            state.save(stateFile); // сохраняем до старта, чтобы рестарт не запустил второй раз
            siege.start(Bukkit.getConsoleSender());
        } catch (DateTimeException | IllegalArgumentException | IOException ex) {
            siege.plugin.getLogger().warning("Расписание осады: " + ex.getMessage());
        }
    }
}
