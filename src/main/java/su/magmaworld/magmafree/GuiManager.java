package su.magmaworld.magmafree;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class GuiManager {

    public static final String COOLDOWN_REWARD_ID = "daily_free_12h";

    private final MagmaFreePlugin plugin;
    private final StorageManager storage;
    private final RewardManager rewards;

    public GuiManager(MagmaFreePlugin plugin, StorageManager storage, RewardManager rewards) {
        this.plugin = plugin;
        this.storage = storage;
        this.rewards = rewards;
    }

    public int getCooldownSlot() {
        return plugin.getConfig().getInt("settings.cooldown-reward.slot", 4);
    }

    public int getClaimAllSlot() {
        return plugin.getConfig().getInt("settings.claim-all-slot", 49);
    }

    public String getMenuTitle() {
        return color(plugin.getConfig().getString("settings.menu-title", "&5Халява"));
    }

    public void openMenu(Player player) {
        int size = plugin.getConfig().getInt("settings.menu-size", 54);
        Inventory inv = Bukkit.createInventory(null, size, getMenuTitle());

        if (plugin.getConfig().getBoolean("settings.fill-empty-slots", true)) {
            Material fillMat = matchMaterial(plugin.getConfig().getString("settings.fill-material"), Material.PURPLE_STAINED_GLASS_PANE);
            ItemStack filler = createItem(fillMat, " ", List.of());
            for (int i = 0; i < size; i++) {
                inv.setItem(i, filler);
            }
        }

        UUID uuid = player.getUniqueId();
        long playedSeconds = storage.getSeconds(uuid);
        long playedMinutes = playedSeconds / 60L;

        for (RewardManager.RewardEntry entry : rewards.getAll()) {
            if (entry.slot() < 0 || entry.slot() >= size) {
                continue;
            }
            boolean claimed = storage.hasClaimed(uuid, entry.id());
            boolean unlocked = playedMinutes >= entry.requiredMinutes();

            Material icon = claimed ? entry.iconClaimed() : (unlocked ? entry.iconAvailable() : entry.iconLocked());
            String status = claimed ? "&aПолучено" : (unlocked ? "&dДоступно" : "&7Закрыто");

            List<String> lore = new ArrayList<>();
            for (String line : entry.lore()) {
                lore.add(color(line
                        .replace("%played%", playedMinutes + "м")
                        .replace("%required%", entry.requiredMinutes() + "м")
                        .replace("%status%", status)));
            }
            inv.setItem(entry.slot(), createItem(icon, color(entry.name()), lore));
        }

        if (plugin.getConfig().getBoolean("settings.cooldown-reward.enabled", true)) {
            int cdSlot = getCooldownSlot();
            if (cdSlot >= 0 && cdSlot < size) {
                long rem = getRemainingCooldownMs(uuid);
                boolean ready = rem <= 0L;

                String matName = plugin.getConfig().getString(
                        ready ? "settings.cooldown-reward.icon-ready" : "settings.cooldown-reward.icon-cooldown",
                        ready ? "ENDER_CHEST" : "LIGHT_BLUE_STAINED_GLASS_PANE"
                );
                Material icon = matchMaterial(matName, ready ? Material.ENDER_CHEST : Material.LIGHT_BLUE_STAINED_GLASS_PANE);

                String name = plugin.getConfig().getString("settings.cooldown-reward.name", "&dКейс free &8| &bРаз в 12 часов");
                List<String> rawLore = plugin.getConfig().getStringList(
                        ready ? "settings.cooldown-reward.lore-ready" : "settings.cooldown-reward.lore-cooldown"
                );
                String formattedTime = formatDuration(rem);

                List<String> lore = new ArrayList<>();
                for (String line : rawLore) {
                    lore.add(color(line.replace("%time%", formattedTime)));
                }
                inv.setItem(cdSlot, createItem(icon, color(name), lore));
            }
        }

        int claimAllSlot = getClaimAllSlot();
        if (claimAllSlot >= 0 && claimAllSlot < size) {
            inv.setItem(claimAllSlot, createItem(
                    Material.CHEST,
                    color("&dЗабрать всё"),
                    List.of(color("&7Забрать доступные награды за онлайн"))
            ));
        }

        player.openInventory(inv);
    }

    public boolean claimCooldownReward(Player player) {
        if (!plugin.getConfig().getBoolean("settings.cooldown-reward.enabled", true)) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        long rem = getRemainingCooldownMs(uuid);
        if (rem > 0L) {
            String msg = plugin.getConfig().getString("messages.cooldown-active", "&cКейс free будет доступен через &f%time%&c.");
            player.sendMessage(color(msg.replace("%time%", formatDuration(rem))));
            return false;
        }

        long now = System.currentTimeMillis();
        storage.setCooldownClaimMs(uuid, COOLDOWN_REWARD_ID, now);

        String cmd = plugin.getConfig().getString("settings.cooldown-reward.command", "cases give %player% free");
        if (!cmd.isBlank()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
        }

        String soundName = plugin.getConfig().getString("settings.cooldown-reward.sound", "ENTITY_PLAYER_LEVELUP");
        Sound sound = matchSound(soundName);
        if (sound != null) {
            player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
        }

        String rewardName = plugin.getConfig().getString("settings.cooldown-reward.name", "Кейс free");
        String msg = plugin.getConfig().getString("messages.reward-claimed", "&d[MagmaFree] &fВы забрали награду &b%reward%&f!");
        player.sendMessage(color(msg.replace("%reward%", color(rewardName))));
        return true;
    }

    public boolean claimReward(Player player, RewardManager.RewardEntry entry) {
        if (COOLDOWN_REWARD_ID.equals(entry.id())) {
            return claimCooldownReward(player);
        }

        UUID uuid = player.getUniqueId();
        if (storage.hasClaimed(uuid, entry.id())) {
            player.sendMessage(color(plugin.getConfig().getString("messages.already-claimed", "&7Эта награда уже получена.")));
            return false;
        }

        long playedMinutes = storage.getSeconds(uuid) / 60L;
        if (playedMinutes < entry.requiredMinutes()) {
            String msg = plugin.getConfig().getString("messages.not-enough-time", "&cНужно больше времени: &f%played% &7/ &b%required%&c.");
            player.sendMessage(color(msg
                    .replace("%played%", playedMinutes + "м")
                    .replace("%required%", entry.requiredMinutes() + "м")));
            return false;
        }

        storage.markClaimed(uuid, entry.id());
        for (String cmd : entry.commands()) {
            if (!cmd.isBlank()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
            }
        }

        if (entry.sound() != null) {
            player.playSound(player.getLocation(), entry.sound(), 1.0f, 1.0f);
        }

        String msg = plugin.getConfig().getString("messages.reward-claimed", "&d[MagmaFree] &fВы забрали награду &b%reward%&f!");
        player.sendMessage(color(msg.replace("%reward%", color(entry.name()))));
        return true;
    }

    public void claimAll(Player player) {
        UUID uuid = player.getUniqueId();
        long playedMinutes = storage.getSeconds(uuid) / 60L;
        int claimedCount = 0;

        for (RewardManager.RewardEntry entry : rewards.getAll()) {
            if (COOLDOWN_REWARD_ID.equals(entry.id())) {
                continue;
            }
            if (storage.hasClaimed(uuid, entry.id())) {
                continue;
            }
            if (playedMinutes < entry.requiredMinutes()) {
                continue;
            }
            if (claimReward(player, entry)) {
                claimedCount++;
            }
        }

        if (claimedCount == 0) {
            player.sendMessage(color("&7Нет доступных наград для получения."));
        }
    }

    private long getRemainingCooldownMs(UUID uuid) {
        double hours = plugin.getConfig().getDouble("settings.cooldown-reward.hours", 12.0);
        long cooldownMs = (long) (hours * 3600_000L);
        long lastClaim = storage.getLastCooldownClaimMs(uuid, COOLDOWN_REWARD_ID);
        if (lastClaim <= 0L) {
            return 0L;
        }
        return Math.max(0L, cooldownMs - (System.currentTimeMillis() - lastClaim));
    }

    private String formatDuration(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0L) {
            return h + "ч " + m + "м";
        }
        if (m > 0L) {
            return m + "м " + s + "с";
        }
        return s + "с";
    }

    private Material matchMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material mat = Material.matchMaterial(name.trim().toUpperCase());
        return mat != null ? mat : fallback;
    }

    private Sound matchSound(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Sound.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s);
    }
}
