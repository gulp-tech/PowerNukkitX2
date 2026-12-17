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
import org.cloudburstmc.protocol.bedrock.data.command.CommandParamType;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.command.data.CommandParameter;
import org.powernukkitx.plugin.PluginBase;
import org.powernukkitx.utils.Config;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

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
    private BlockClaimHolograms blockClaimHolograms;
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
                String world = level.getFolderName();
                // Even operators must remove a claim through its physical block,
                // not overwrite the anchor through FastEdit.
                for (Region r : regions.at(world, pos.x(), pos.y(), pos.z())) {
                    if (!r.textFlags().containsKey("blockclaim.version")) continue;
                    try {
                        BlockClaim c = BlockClaim.fromRegion(r);
                        if (c.x() == pos.x() && c.y() == pos.y() && c.z() == pos.z()) return false;
                    } catch (IllegalArgumentException invalid) { return false; }
                }
                if (player.hasPermission("regionguard.bypass")) return true;
                return policy.canBuild(uuid, world, pos.x(), pos.y(), pos.z(), "block-break")
                        && policy.canBuild(uuid, world, pos.x(), pos.y(), pos.z(), "block-place");
            });
            BlockClaimSettings claimSettings;
            try {
                File claimConfigFile = new File(getDataFolder(), "block-claims.yml");
                if (!claimConfigFile.exists()) saveResource("block-claims.yml");
                claimSettings = new BlockClaimSettings(new Config(claimConfigFile));
            } catch (Exception invalidConfig) {
                getLogger().critical("Block claims disabled: invalid block-claims.yml; existing regions remain protected", invalidConfig);
                claimSettings = BlockClaimSettings.disabled();
            }
            SelectionProvider selection = new FastEditSelectionProvider();
            commands = new RegionCommand(this, regions, flags, saver, selection);
            // EventBridge instead of PluginManager.registerEvents: registerEvents
            // needs --add-opens java.base/java.lang on Java 17+ (defineClass), and
            // the hosting launch command cannot be changed.
            EventBridge.register(this, new PlayerProtectionListener(policy));
            EventBridge.register(this, new EnvironmentProtectionListener(regions, policy, claimSettings.enabled));
            EventBridge.register(this, new BlockClaimListener(this, publicRegions, claimSettings));
            if (claimSettings.enabled) {
                EventBridge.register(this, new BlockClaimExplosions(this, publicRegions, claimSettings));
                blockClaimHolograms = new BlockClaimHolograms(publicRegions, claimSettings);
                getServer().getScheduler().scheduleRepeatingTask(this, blockClaimHolograms::tick, 20);
            }
            EventBridge.register(this, new HopperProtectionListener(regions));
            EventBridge.register(this, new RegionMovementListener(regions, policy,
                    event -> getServer().getPluginManager().callEvent(event), getLogger()));
            initialized = true;
            refreshHints();
            // Version marker: builds without this line do not have join-greeting,
            // tolerant placeholders or the greeting/farewell console log.
            getLogger().info("RegionGuard build 2026-12-16: join-greeting + tolerant placeholders active");
            getLogger().warning("RegionGuard active: player actions (events) and FastEdit writes are guarded. "
                + "NOT covered: non-player mechanics (dispensers, physics updates) — see README.md.");
        } catch (Exception | LinkageError error) {
            getLogger().critical("RegionGuard startup failed; region protection is NOT active", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        if (blockClaimHolograms != null) blockClaimHolograms.close();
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
            boolean handled = initialized && commands != null && commands.execute(sender, args);
            if (initialized) refreshHints(); // region ids may have changed
            return handled;
        }
    }
    /**
     * Rebuilds the Bedrock overloads for /rg so the client shows real
     * subcommands, existing region ids and flag names instead of the generic
     * {@code [args: text]} (same mechanism as DonateCase hints).
     */
    void refreshHints() {
        Command target = getServer().getCommandMap().getCommand("rg");
        if (target == null) return;
        String[] existing = new TreeSet<>(regions.snapshot().stream().map(Region::id).toList()).toArray(String[]::new);
        boolean hasRegions = existing.length > 0;
        // define needs a NEW id (always ID type); every other subcommand targets an existing region.
        CommandParameter idParam = hasRegions
                ? CommandParameter.newEnum("id", false, existing)
                : CommandParameter.newType("id", false, CommandParamType.ID);
        String[] flagNames = flags.snapshot().keySet().stream().sorted().toArray(String[]::new);
        Map<String, CommandParameter[]> overloads = new LinkedHashMap<>();
        overloads.put("define", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "define"),
                CommandParameter.newType("newId", false, CommandParamType.ID)});
        overloads.put("infoAt", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "info")});
        overloads.put("region", new CommandParameter[]{
                CommandParameter.newEnum("action", false, new String[]{"info", "delete", "redefine"}),
                idParam});
        overloads.put("member", new CommandParameter[]{
                CommandParameter.newEnum("action", false, new String[]{"addowner", "removeowner", "addmember", "removemember"}),
                idParam,
                CommandParameter.newType("player", false, CommandParamType.MESSAGE)});
        overloads.put("flag", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "flag"),
                idParam,
                CommandParameter.newEnum("name", false, flagNames),
                CommandParameter.newType("value", false, CommandParamType.MESSAGE)});
        overloads.put("priority", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "setpriority"),
                idParam,
                CommandParameter.newType("value", false, CommandParamType.INT)});
        overloads.put("parent", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "setparent"),
                idParam,
                CommandParameter.newType("parent", false, CommandParamType.MESSAGE)});
        overloads.put("misc", new CommandParameter[]{
                CommandParameter.newEnum("action", false, new String[]{"list", "flags"})});
        overloads.put("flagsId", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "flags"),
                idParam});
        target.setCommandParameters(overloads);
        for (var player : getServer().getOnlinePlayers().values()) {
            try {
                player.syncAvailableCommands();
            } catch (Throwable ignored) {
                // Stale hints until the next join are harmless.
            }
        }
    }
    String message(String key) { return messages.getString(key, "§cMissing message: " + key); }
    /** Mutations schedule asynchronous persistence; scheduling failure is reported after the in-memory change. */
    public RegionManager getRegionManager() { return publicRegions; }
    public FlagRegistry getFlagRegistry() { return flags; }
}
