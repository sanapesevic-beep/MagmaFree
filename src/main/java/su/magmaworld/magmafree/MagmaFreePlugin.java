package su.magmaworld.magmafree;

import org.bukkit.plugin.java.JavaPlugin;

public final class MagmaFreePlugin extends JavaPlugin {

    private static MagmaFreePlugin instance;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        getLogger().info("MagmaFree включён.");
    }

    @Override
    public void onDisable() {
        getLogger().info("MagmaFree выключен.");
    }

    public static MagmaFreePlugin getInstance() {
        return instance;
    }
}
