package me.nymbus.devil.siege;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Замок из чертежа castle.txt: строки "x y z МАТЕРИАЛ" относительно центра. */
final class SiegeCastle {
    static void build(JavaPlugin plugin, Map<Block, Material> m, Location center) {
        InputStream in = plugin.getResource("castle.txt");
        if (in == null) throw new IllegalStateException("В jar нет castle.txt");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] s = line.split(" ");
                m.put(center.clone().add(Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2])).getBlock(),
                        Material.valueOf(s[3]));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
