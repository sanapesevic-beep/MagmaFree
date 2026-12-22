package su.magmaworld.magmafree;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

public final class TimeTracker {

    private final MagmaFreePlugin plugin;
    private final StorageManager storage;
    private BukkitTask task;

    public TimeTracker(MagmaFreePlugin plugin, StorageManager storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                storage.addSeconds(player.getUniqueId(), 1L);
            }
        }, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
