package dev.kubix.regionguard;

import dev.kubix.regionguard.core.*;
import dev.kubix.regionguard.api.SelectionProvider;
import dev.kubix.regionguard.integration.fastedit.FastEditSelectionProvider;
import dev.kubix.regionguard.protection.PlayerProtectionListener;
import dev.kubix.regionguard.protection.EnvironmentProtectionListener;
import dev.kubix.regionguard.protection.HopperProtectionListener;
import dev.kubix.regionguard.protection.RegionMovementListener;
import dev.kubix.regionguard.storage.*;
import fr.fastedit.edit.EditEngine;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.plugin.PluginBase;
import org.powernukkitx.utils.Config;
import java.io.File;

/**
 * Region protection for player actions and FastEdit edits. Coverage limits
 * (non-player mechanics, undispatched core events) are documented in README.md;
 * the FastEdit write path is guarded atomically (all-or-nothing edits).
 */
public final class RegionGuardPlugin extends PluginBase {
    private final ChunkRegionManager regions = new ChunkRegionManager();
    private final FlagRegistry flags = new FlagRegistry();
    private final RegionPolicy policy = new RegionPolicy(regions);
    private PnxRegionSaver saver;
    private Config messages;
    private AutoCloseable fastEditGuard;
    private RegionCommand commands;
    private volatile boolean initialized;
    private final RegionManager publicRegions = new PersistentRegionManager(regions, () -> initialized, () -> saver.saveAsync());

    @Override public void onEnable() {
        try {
            saveDefaultConfig(); saveResource("messages.yml");
            messages = new Config(new File(getDataFolder(), "messages.yml"));
            if (!getConfig().getBoolean("allow-experimental", true)) {
                getLogger().warning("RegionGuard disabled by configuration (allow-experimental: false).");
                getServer().getPluginManager().disablePlugin(this); return;
            }
            RegionFile file = new RegionFile(getDataFolder().toPath().resolve("regions.json"));
            for (Region region : file.load()) regions.put(region);
            saver = new PnxRegionSaver(this, regions, new OrderedRegionWriter(file),
                    error -> getLogger().critical("Region save failed", error));
            if (EditEngine.get() == null) throw new IllegalStateException("FastEdit engine unavailable");
            fastEditGuard = EditEngine.get().protection().registerRequired((uuid, level, pos) -> {
                var player = getServer().getPlayer(uuid).orElse(null);
                if (player == null || !isEnabled()) return false;
                if (player.hasPermission("regionguard.bypass")) return true;
                String world = level.getFolderName();
                return policy.canBuild(uuid, world, pos.x(), pos.y(), pos.z(), "block-break")
                        && policy.canBuild(uuid, world, pos.x(), pos.y(), pos.z(), "block-place");
            });
            SelectionProvider selection = new FastEditSelectionProvider();
            commands = new RegionCommand(this, regions, flags, saver, selection);
            // EventBridge instead of PluginManager.registerEvents: registerEvents
            // needs --add-opens java.base/java.lang on Java 17+ (defineClass), and
            // the hosting launch command cannot be changed.
            EventBridge.register(this, new PlayerProtectionListener(policy));
            EventBridge.register(this, new EnvironmentProtectionListener(regions, policy));
            EventBridge.register(this, new HopperProtectionListener(regions));
            EventBridge.register(this, new RegionMovementListener(regions, policy,
                    event -> getServer().getPluginManager().callEvent(event)));
            initialized = true;
            getLogger().warning("RegionGuard active: player actions (events) and FastEdit writes are guarded. "
                + "NOT covered: non-player mechanics (dispensers, physics updates) — see README.md.");
        } catch (Exception | LinkageError error) {
            getLogger().critical("RegionGuard startup failed; region protection is NOT active", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        if (fastEditGuard != null) try { fastEditGuard.close(); } catch (Exception e) { getLogger().error("Could not remove FastEdit hook", e); }
        // Serialize the last snapshot with external mutations. No write may begin
        // after the final snapshot is captured.
        synchronized (regions) {
            boolean wasInitialized = initialized;
            initialized = false;
            if (wasInitialized && saver != null) try { saver.flush(); } catch (Exception e) { getLogger().critical("Final region save failed", e); }
        }
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        synchronized (regions) {
            return initialized && commands != null && commands.execute(sender, args);
        }
    }
    String message(String key) { return messages.getString(key, "§cMissing message: " + key); }
    /** Mutations schedule asynchronous persistence; scheduling failure is reported after the in-memory change. */
    public RegionManager getRegionManager() { return publicRegions; }
    public FlagRegistry getFlagRegistry() { return flags; }
}
