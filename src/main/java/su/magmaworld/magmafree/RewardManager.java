package su.magmaworld.magmafree;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RewardManager {

    public record RewardEntry(
            String id,
            int slot,
            int requiredMinutes,
            String name,
            Material iconLocked,
            Material iconAvailable,
            Material iconClaimed,
            List<String> lore,
            List<String> commands,
            Sound sound
    ) {
    }

    private final MagmaFreePlugin plugin;
    private final Map<String, RewardEntry> rewards = new LinkedHashMap<>();

    public RewardManager(MagmaFreePlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        rewards.clear();

        File file = new File(plugin.getDataFolder(), "rewards.yml");
        if (!file.exists()) {
            plugin.saveResource("rewards.yml", false);
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("rewards");
        if (section == null) {
            return;
        }

        for (String id : section.getKeys(false)) {
            ConfigurationSection entrySection = section.getConfigurationSection(id);
            if (entrySection == null) {
                continue;
            }

            int slot = entrySection.getInt("slot", 0);
            int requiredMinutes = Math.max(1, entrySection.getInt("required-minutes", 15));
            String name = entrySection.getString("name", id);

            Material iconLocked = parseMaterial(entrySection.getString("icon-locked"), Material.RED_STAINED_GLASS_PANE);
            Material iconAvailable = parseMaterial(entrySection.getString("icon-available"), Material.LIME_STAINED_GLASS_PANE);
            Material iconClaimed = parseMaterial(entrySection.getString("icon-claimed"), Material.GRAY_STAINED_GLASS_PANE);

            List<String> lore = entrySection.getStringList("lore");
            List<String> commands = entrySection.getStringList("commands");
            Sound sound = parseSound(entrySection.getString("sound"), Sound.ENTITY_EXPERIENCE_ORB_PICKUP);

            rewards.put(id, new RewardEntry(
                    id,
                    slot,
                    requiredMinutes,
                    name,
                    iconLocked,
                    iconAvailable,
                    iconClaimed,
                    lore,
                    commands,
                    sound
            ));
        }
    }

    public Map<String, RewardEntry> getAll() {
        return Collections.unmodifiableMap(rewards);
    }

    public RewardEntry get(String id) {
        return rewards.get(id);
    }

    private Material parseMaterial(String value, Material fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(value.trim().toUpperCase());
        return material != null ? material : fallback;
    }

    private Sound parseSound(String value, Sound fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Sound.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
