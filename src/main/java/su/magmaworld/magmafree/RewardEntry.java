package su.magmaworld.magmafree;

import org.bukkit.Material;
import org.bukkit.Sound;

import java.util.List;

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
    public long requiredSeconds() {
        return requiredMinutes * 60L;
    }
}
