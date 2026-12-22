package su.magmaworld.magmafree;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class GuiManager {

    private final MagmaFreePlugin plugin;
    private final RewardManager rewardManager;
    private final StorageManager storage;
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();

    public GuiManager(MagmaFreePlugin plugin, RewardManager rewardManager, StorageManager storage) {
        this.plugin = plugin;
        this.rewardManager = rewardManager;
        this.storage = storage;
    }

    public void openMenu(Player player) {
        String rawTitle = plugin.getConfig().getString("settings.menu-title", "&8Бесплатные награды");
        int size = normalizeSize(plugin.getConfig().getInt("settings.menu-size", 54));

        FreeHolder holder = new FreeHolder();
        Inventory inv = Bukkit.createInventory(holder, size, color(rawTitle));
        holder.setInventory(inv);

        if (plugin.getConfig().getBoolean("settings.fill-empty-slots", true)) {
            Material fillMat = parseMaterial(plugin.getConfig().getString("settings.fill-material"), Material.BLACK_STAINED_GLASS_PANE);
            ItemStack filler = createItem(fillMat, " ", List.of());
            for (int i = 0; i < size; i++) {
                inv.setItem(i, filler);
            }
        }

        UUID uuid = player.getUniqueId();
        long playedSeconds = storage.getSeconds(uuid);
        String playedFormatted = formatMinutes(playedSeconds / 60L);

        for (Map.Entry<String, RewardEntry> entry : rewardManager.getAll().entrySet()) {
            RewardEntry reward = entry.getValue();
            if (reward.slot() < 0 || reward.slot() >= size) {
                continue;
            }

            boolean claimed = storage.hasClaimed(uuid, reward.id());
            boolean unlocked = playedSeconds >= reward.requiredSeconds();

            Material icon;
            String statusText;
            if (claimed) {
                icon = reward.iconClaimed();
                statusText = "&7Получено";
            } else if (unlocked) {
                icon = reward.iconAvailable();
                statusText = "&aНажмите, чтобы забрать";
            } else {
                icon = reward.iconLocked();
                statusText = "&cНедостаточно времени";
            }

            String requiredFormatted = formatMinutes(reward.requiredMinutes());
            List<String> lore = new ArrayList<>();
            for (String line : reward.lore()) {
                lore.add(line
                        .replace("%played%", playedFormatted)
                        .replace("%required%", requiredFormatted)
                        .replace("%status%", statusText)
                        .replace("%id%", reward.id()));
            }

            inv.setItem(reward.slot(), createItem(icon, reward.name(), lore));
        }

        int claimAllSlot = plugin.getConfig().getInt("settings.claim-all-slot", 49);
        if (claimAllSlot >= 0 && claimAllSlot < size) {
            inv.setItem(claimAllSlot, createItem(
                    Material.CHEST,
                    "&fЗабрать все доступные награды",
                    List.of(
                            "&7Ваше время: &f" + playedFormatted,
                            "&7Нажмите для выдачи"
                    )
            ));
        }

        player.openInventory(inv);
    }

    public boolean claimReward(Player player, RewardEntry reward) {
        UUID uuid = player.getUniqueId();
        if (storage.hasClaimed(uuid, reward.id())) {
            player.sendMessage(color(getMessage("already-claimed", "&cЭта награда уже получена.")
                    .replace("%reward%", reward.name())));
            return false;
        }

        long playedSeconds = storage.getSeconds(uuid);
        if (playedSeconds < reward.requiredSeconds()) {
            String played = formatMinutes(playedSeconds / 60L);
            String required = formatMinutes(reward.requiredMinutes());
            player.sendMessage(color(getMessage("not-enough-time", "&cНедостаточно времени.")
                    .replace("%played%", played)
                    .replace("%required%", required)));
            return false;
        }

        storage.markClaimed(uuid, reward.id());

        for (String cmd : reward.commands()) {
            String parsed = cmd.replace("%player%", player.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
        }

        if (reward.sound() != null) {
            player.playSound(player.getLocation(), reward.sound(), 1.0f, 1.0f);
        }

        player.sendMessage(color(getMessage("reward-claimed", "&aВы получили награду &f%reward%&a!")
                .replace("%reward%", reward.name())));
        return true;
    }

    public void claimAll(Player player) {
        UUID uuid = player.getUniqueId();
        long playedSeconds = storage.getSeconds(uuid);
        int claimedCount = 0;

        for (RewardEntry reward : rewardManager.getAll().values()) {
            if (!storage.hasClaimed(uuid, reward.id()) && playedSeconds >= reward.requiredSeconds()) {
                if (claimReward(player, reward)) {
                    claimedCount++;
                }
            }
        }

        if (claimedCount == 0) {
            player.sendMessage(color("&7Нет доступных для получения наград."));
        }
    }

    private ItemStack createItem(Material material, String name, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(color(name));
            if (!loreLines.isEmpty()) {
                List<Component> loreComponents = new ArrayList<>();
                for (String line : loreLines) {
                    loreComponents.add(color(line));
                }
                meta.lore(loreComponents);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private Component color(String text) {
        return legacy.deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    private String getMessage(String key, String fallback) {
        return plugin.getConfig().getString("messages." + key, fallback);
    }

    private String formatMinutes(long totalMinutes) {
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours > 0L) {
            return hours + "ч " + minutes + "м";
        }
        return minutes + "м";
    }

    private int normalizeSize(int size) {
        int clamped = Math.max(9, Math.min(54, size));
        return ((clamped + 8) / 9) * 9;
    }

    private Material parseMaterial(String value, Material fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        Material mat = Material.matchMaterial(value.trim().toUpperCase());
        return mat != null ? mat : fallback;
    }

    public static final class FreeHolder implements InventoryHolder {
        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
