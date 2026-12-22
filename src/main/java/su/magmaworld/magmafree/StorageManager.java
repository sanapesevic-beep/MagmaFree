package su.magmaworld.magmafree;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StorageManager {

    private final MagmaFreePlugin plugin;
    private final Map<UUID, Long> playtimeSeconds = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> claimedRewards = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Long>> cooldownClaims = new ConcurrentHashMap<>();
    private Connection connection;

    public StorageManager(MagmaFreePlugin plugin) {
        this.plugin = plugin;
    }

    public void connect() {
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                plugin.getLogger().warning("Не удалось создать папку плагина.");
            }

            String dbFileName = plugin.getConfig().getString("settings.database.file", "data.db");
            File dbFile = new File(plugin.getDataFolder(), dbFileName);
            String url = "jdbc:sqlite:" + dbFile.getAbsolutePath();

            connection = DriverManager.getConnection(url);
            createTables();
            loadAll();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка подключения к SQLite: " + ex.getMessage());
        }
    }

    private void createTables() throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS player_time (
                        uuid TEXT PRIMARY KEY,
                        seconds INTEGER NOT NULL DEFAULT 0
                    )
                    """);

            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS claimed_rewards (
                        uuid TEXT NOT NULL,
                        reward_id TEXT NOT NULL,
                        PRIMARY KEY (uuid, reward_id)
                    )
                    """);

            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS cooldown_claims (
                        uuid TEXT NOT NULL,
                        reward_id TEXT NOT NULL,
                        last_claimed_ms INTEGER NOT NULL,
                        PRIMARY KEY (uuid, reward_id)
                    )
                    """);
        }
    }

    private void loadAll() throws SQLException {
        playtimeSeconds.clear();
        claimedRewards.clear();
        cooldownClaims.clear();

        try (PreparedStatement ps = connection.prepareStatement("SELECT uuid, seconds FROM player_time");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                long seconds = rs.getLong("seconds");
                playtimeSeconds.put(uuid, seconds);
            }
        }

        try (PreparedStatement ps = connection.prepareStatement("SELECT uuid, reward_id FROM claimed_rewards");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                String rewardId = rs.getString("reward_id");
                claimedRewards.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet()).add(rewardId);
            }
        }

        try (PreparedStatement ps = connection.prepareStatement("SELECT uuid, reward_id, last_claimed_ms FROM cooldown_claims");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                String rewardId = rs.getString("reward_id");
                long lastClaimedMs = rs.getLong("last_claimed_ms");
                cooldownClaims.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(rewardId, lastClaimedMs);
            }
        }
    }

    public long getSeconds(UUID uuid) {
        return playtimeSeconds.getOrDefault(uuid, 0L);
    }

    public void addSeconds(UUID uuid, long delta) {
        if (delta == 0L) {
            return;
        }
        long updated = Math.max(0L, getSeconds(uuid) + delta);
        playtimeSeconds.put(uuid, updated);
        savePlayerTime(uuid, updated);
    }

    public boolean hasClaimed(UUID uuid, String rewardId) {
        Set<String> set = claimedRewards.get(uuid);
        return set != null && set.contains(rewardId);
    }

    public void markClaimed(UUID uuid, String rewardId) {
        claimedRewards.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet()).add(rewardId);
        if (connection == null) {
            return;
        }
        String sql = "INSERT OR IGNORE INTO claimed_rewards (uuid, reward_id) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, rewardId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка сохранения награды: " + ex.getMessage());
        }
    }

    public long getLastCooldownClaimMs(UUID uuid, String rewardId) {
        Map<String, Long> map = cooldownClaims.get(uuid);
        if (map == null) {
            return 0L;
        }
        return map.getOrDefault(rewardId, 0L);
    }

    public void setCooldownClaimMs(UUID uuid, String rewardId, long timestampMs) {
        cooldownClaims.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(rewardId, timestampMs);
        if (connection == null) {
            return;
        }
        String sql = """
                INSERT INTO cooldown_claims (uuid, reward_id, last_claimed_ms) VALUES (?, ?, ?)
                ON CONFLICT(uuid, reward_id) DO UPDATE SET last_claimed_ms = excluded.last_claimed_ms
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, rewardId);
            ps.setLong(3, timestampMs);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка сохранения кулдауна: " + ex.getMessage());
        }
    }

    public void resetPlayer(UUID uuid) {
        playtimeSeconds.put(uuid, 0L);
        claimedRewards.remove(uuid);
        cooldownClaims.remove(uuid);
        if (connection == null) {
            return;
        }
        try {
            try (PreparedStatement ps1 = connection.prepareStatement("DELETE FROM player_time WHERE uuid = ?")) {
                ps1.setString(1, uuid.toString());
                ps1.executeUpdate();
            }
            try (PreparedStatement ps2 = connection.prepareStatement("DELETE FROM claimed_rewards WHERE uuid = ?")) {
                ps2.setString(1, uuid.toString());
                ps2.executeUpdate();
            }
            try (PreparedStatement ps3 = connection.prepareStatement("DELETE FROM cooldown_claims WHERE uuid = ?")) {
                ps3.setString(1, uuid.toString());
                ps3.executeUpdate();
            }
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка сброса игрока: " + ex.getMessage());
        }
    }

    public void resetReward(UUID uuid, String rewardId) {
        Set<String> set = claimedRewards.get(uuid);
        if (set != null) {
            set.remove(rewardId);
        }
        Map<String, Long> cd = cooldownClaims.get(uuid);
        if (cd != null) {
            cd.remove(rewardId);
        }
        if (connection == null) {
            return;
        }
        try {
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM claimed_rewards WHERE uuid = ? AND reward_id = ?")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, rewardId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM cooldown_claims WHERE uuid = ? AND reward_id = ?")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, rewardId);
                ps.executeUpdate();
            }
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка сброса награды: " + ex.getMessage());
        }
    }

    public void resetAll() {
        playtimeSeconds.clear();
        claimedRewards.clear();
        cooldownClaims.clear();
        if (connection == null) {
            return;
        }
        try (Statement stmt = connection.createStatement()) {
            stmt.executeUpdate("DELETE FROM player_time");
            stmt.executeUpdate("DELETE FROM claimed_rewards");
            stmt.executeUpdate("DELETE FROM cooldown_claims");
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка полного сброса: " + ex.getMessage());
        }
    }

    public void resetRewardAll(String rewardId) {
        claimedRewards.values().forEach(set -> set.remove(rewardId));
        cooldownClaims.values().forEach(map -> map.remove(rewardId));
        if (connection == null) {
            return;
        }
        try {
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM claimed_rewards WHERE reward_id = ?")) {
                ps.setString(1, rewardId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM cooldown_claims WHERE reward_id = ?")) {
                ps.setString(1, rewardId);
                ps.executeUpdate();
            }
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка сброса награды у всех: " + ex.getMessage());
        }
    }

    public Set<UUID> getKnownPlayers() {
        Set<UUID> all = new HashSet<>(playtimeSeconds.keySet());
        all.addAll(claimedRewards.keySet());
        all.addAll(cooldownClaims.keySet());
        return all;
    }

    private void savePlayerTime(UUID uuid, long seconds) {
        if (connection == null) {
            return;
        }
        String sql = """
                INSERT INTO player_time (uuid, seconds) VALUES (?, ?)
                ON CONFLICT(uuid) DO UPDATE SET seconds = excluded.seconds
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setLong(2, seconds);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка сохранения времени: " + ex.getMessage());
        }
    }

    public void close() {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Ошибка закрытия SQLite: " + ex.getMessage());
        }
    }
}
