package su.magmaworld.magmafree;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;

public final class GuiListener implements Listener {

    private final MagmaFreePlugin plugin;
    private final RewardManager rewardManager;
    private final GuiManager guiManager;

    public GuiListener(MagmaFreePlugin plugin, RewardManager rewardManager, GuiManager guiManager) {
        this.plugin = plugin;
        this.rewardManager = rewardManager;
        this.guiManager = guiManager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof GuiManager.FreeHolder)) {
            return;
        }

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        int rawSlot = event.getRawSlot();
        int topSize = event.getInventory().getSize();
        if (rawSlot < 0 || rawSlot >= topSize) {
            return;
        }

        int claimAllSlot = plugin.getConfig().getInt("settings.claim-all-slot", 49);
        if (rawSlot == claimAllSlot) {
            guiManager.claimAll(player);
            guiManager.openMenu(player);
            return;
        }

        for (RewardEntry reward : rewardManager.getAll().values()) {
            if (reward.slot() == rawSlot) {
                guiManager.claimReward(player, reward);
                guiManager.openMenu(player);
                return;
            }
        }
    }
}
