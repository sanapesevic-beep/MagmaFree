package su.magmaworld.magmafree;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class MagmaFreePlugin extends JavaPlugin {

    private static MagmaFreePlugin instance;

    private RewardManager rewardManager;
    private StorageManager storageManager;
    private TimeTracker timeTracker;
    private GuiManager guiManager;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.rewardManager = new RewardManager(this);
        this.rewardManager.load();

        this.storageManager = new StorageManager(this);
        this.storageManager.connect();

        this.guiManager = new GuiManager(this, rewardManager, storageManager);

        this.timeTracker = new TimeTracker(this, storageManager);
        this.timeTracker.start();

        getServer().getPluginManager().registerEvents(
                new GuiListener(this, rewardManager, guiManager),
                this
        );

        FreeCommand freeCommand = new FreeCommand(this, rewardManager, storageManager, guiManager);
        PluginCommand command = getCommand("free");
        if (command != null) {
            command.setExecutor(freeCommand);
            command.setTabCompleter(freeCommand);
        }

        getLogger().info("MagmaFree включён.");
    }

    @Override
    public void onDisable() {
        if (timeTracker != null) {
            timeTracker.stop();
        }
        if (storageManager != null) {
            storageManager.close();
        }
        getLogger().info("MagmaFree выключен.");
    }

    public void reloadPluginData() {
        reloadConfig();
        rewardManager.load();
    }

    public static MagmaFreePlugin getInstance() {
        return instance;
    }
}
