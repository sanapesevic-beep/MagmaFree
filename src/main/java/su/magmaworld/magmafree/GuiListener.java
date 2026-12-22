package su.magmaworld.magmafree;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class GuiListener implements Listener {

    private final GuiManager guiManager;
    private final RewardManager rewardManager;

    public GuiListener(GuiManager guiManager, RewardManager rewardManager) {
        this.guiManager = guiManager;
        this.rewardManager = rewardManager;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!event.getView().getTitle().equals(guiManager.getMenuTitle())) {
            return;
        }

        event.setCancelled(true);

        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= event.getInventory().getSize()) {
            return;
        }

        if (rawSlot == guiManager.getCooldownSlot()) {
            guiManager.claimCooldownReward(player);
            guiManager.openMenu(player);
            return;
        }

        if (rawSlot == guiManager.getClaimAllSlot()) {
            guiManager.claimAll(player);
            guiManager.openMenu(player);
            return;
        }

        for (RewardManager.RewardEntry entry : rewardManager.getAll().values()) {
            if (entry.slot() == rawSlot) {
                guiManager.claimReward(player, entry);
                guiManager.openMenu(player);
                return;
            }
        }
    }
}
