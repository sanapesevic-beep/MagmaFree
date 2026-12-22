package su.magmaworld.magmafree;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class FreeCommand implements CommandExecutor, TabCompleter {

    private final MagmaFreePlugin plugin;
    private final RewardManager rewardManager;
    private final StorageManager storage;
    private final GuiManager guiManager;
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();

    public FreeCommand(
            MagmaFreePlugin plugin,
            RewardManager rewardManager,
            StorageManager storage,
            GuiManager guiManager
    ) {
        this.plugin = plugin;
        this.rewardManager = rewardManager;
        this.storage = storage;
        this.guiManager = guiManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Команда доступна только игроку.");
                return true;
            }
            if (!player.hasPermission("magmafree.use") && !player.hasPermission("magmafree.admin")) {
                player.sendMessage(color(msg("no-permission", "&cНедостаточно прав.")));
                return true;
            }
            guiManager.openMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            if (!sender.hasPermission("magmafree.admin")) {
                sender.sendMessage(color(msg("no-permission", "&cНедостаточно прав.")));
                return true;
            }
            plugin.reloadPluginData();
            sender.sendMessage(color(msg("reloaded", "&aКонфиг и награды перезагружены.")));
            return true;
        }

        if (sub.equals("addtime")) {
            if (!sender.hasPermission("magmafree.admin")) {
                sender.sendMessage(color(msg("no-permission", "&cНедостаточно прав.")));
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage(color("&7Использование: &f/free addtime <ник> <минуты>"));
                return true;
            }
            long minutes;
            try {
                minutes = Long.parseLong(args[2]);
            } catch (NumberFormatException ex) {
                sender.sendMessage(color("&cУкажите число минут."));
                return true;
            }
            UUID uuid = resolvePlayerUuid(args[1]);
            if (uuid == null) {
                sender.sendMessage(color(msg("player-not-found", "&cИгрок не найден.")));
                return true;
            }
            storage.addSeconds(uuid, minutes * 60L);
            sender.sendMessage(color(msg("time-added", "&aИгроку &f%player% &aдобавлено &f%minutes% мин&a.")
                    .replace("%player%", args[1])
                    .replace("%minutes%", String.valueOf(minutes))));
            return true;
        }

        if (sub.equals("reset")) {
            if (!sender.hasPermission("magmafree.admin")) {
                sender.sendMessage(color(msg("no-permission", "&cНедостаточно прав.")));
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(color("&7Использование: &f/free reset <ник|*> [id|confirm]"));
                return true;
            }

            String target = args[1];
            if (target.equals("*")) {
                if (args.length >= 3 && !args[2].equalsIgnoreCase("confirm")) {
                    String rewardId = args[2];
                    if (rewardManager.get(rewardId) == null) {
                        sender.sendMessage(color("&cНаграда не найдена: &f" + rewardId));
                        return true;
                    }
                    storage.resetRewardAll(rewardId);
                    sender.sendMessage(color("&aНаграда &f" + rewardId + " &aсброшена всем игрокам."));
                    return true;
                }
                if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
                    sender.sendMessage(color(msg("reset-all-confirm", "&eВведите &f/free reset * confirm&e.")));
                    return true;
                }
                storage.resetAll();
                sender.sendMessage(color(msg("reset-all-done", "&aВсе игроки и награды сброшены.")));
                return true;
            }

            UUID uuid = resolvePlayerUuid(target);
            if (uuid == null) {
                sender.sendMessage(color(msg("player-not-found", "&cИгрок не найден.")));
                return true;
            }

            if (args.length >= 3) {
                String rewardId = args[2];
                if (rewardManager.get(rewardId) == null) {
                    sender.sendMessage(color("&cНаграда не найдена: &f" + rewardId));
                    return true;
                }
                storage.resetReward(uuid, rewardId);
                sender.sendMessage(color("&aНаграда &f" + rewardId + " &aсброшена игроку &f" + target + "&a."));
                return true;
            }

            storage.resetPlayer(uuid);
            sender.sendMessage(color(msg("reset-player", "&aПрогресс игрока &f%player% &aсброшен.")
                    .replace("%player%", target)));
            return true;
        }

        sender.sendMessage(color("&7Команды: &f/free&7, &f/free reload&7, &f/free addtime <ник> <мин>&7, &f/free reset <ник|*> [id|confirm]"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("magmafree.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(List.of("reload", "addtime", "reset"), args[0]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("addtime") || args[0].equalsIgnoreCase("reset"))) {
            List<String> names = new ArrayList<>();
            if (args[0].equalsIgnoreCase("reset")) {
                names.add("*");
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return filter(names, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("reset")) {
            List<String> opts = new ArrayList<>(rewardManager.getAll().keySet());
            if (args[1].equals("*")) {
                opts.add("confirm");
            }
            return filter(opts, args[2]);
        }
        return List.of();
    }

    private UUID resolvePlayerUuid(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
        return offline != null ? offline.getUniqueId() : null;
    }

    private List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase().startsWith(lower)) {
                result.add(option);
            }
        }
        return result;
    }

    private String msg(String key, String fallback) {
        return plugin.getConfig().getString("messages." + key, fallback);
    }

    private Component color(String text) {
        return legacy.deserialize(text).decoration(TextDecoration.ITALIC, false);
    }
}
