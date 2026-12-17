package fr.fastedit;

import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandMap;
import org.powernukkitx.plugin.PluginBase;
import fr.fastedit.command.BrushCommand;
import fr.fastedit.command.CopyCommand;
import fr.fastedit.command.CutCommand;
import fr.fastedit.command.CylCommand;
import fr.fastedit.command.ExpandCommand;
import fr.fastedit.command.ExpandRodCommand;
import fr.fastedit.command.FlipCommand;
import fr.fastedit.command.InspectCommand;
import fr.fastedit.command.MaskCommand;
import fr.fastedit.command.LineCommand;
import fr.fastedit.command.HollowCommand;
import fr.fastedit.command.OverlayCommand;
import fr.fastedit.command.FacesCommand;
import fr.fastedit.command.CenterCommand;
import fr.fastedit.command.ShiftCommand;
import fr.fastedit.command.ContractCommand;
import fr.fastedit.command.DrainCommand;
import fr.fastedit.command.FixWaterCommand;
import fr.fastedit.command.FixLavaCommand;
import fr.fastedit.command.ExCommand;
import fr.fastedit.command.FillCommand;
import fr.fastedit.command.ButcherCommand;
import fr.fastedit.command.MoveCommand;
import fr.fastedit.command.OutlineCommand;
import fr.fastedit.command.PasteCommand;
import fr.fastedit.command.Pos1Command;
import fr.fastedit.command.Pos2Command;
import fr.fastedit.command.PyramidCommand;
import fr.fastedit.command.RedoCommand;
import fr.fastedit.command.ReplaceCommand;
import fr.fastedit.command.RotateCommand;
import fr.fastedit.command.SchemCommand;
import fr.fastedit.command.SelCommand;
import fr.fastedit.command.SetCommand;
import fr.fastedit.command.SizeCommand;
import fr.fastedit.command.SphereCommand;
import fr.fastedit.command.StackCommand;
import fr.fastedit.command.UndoCommand;
import fr.fastedit.command.WallsCommand;
import fr.fastedit.command.WandCommand;
// WorldEdit-parity batch (pos, outset, hcyl, nav, calc, …) — wildcard is fine
// next to the explicit imports above; every class name is unique.
import fr.fastedit.command.*;
import fr.fastedit.clipboard.UnknownBlocks;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.listener.CommandAliasListener;
import fr.fastedit.listener.WandListener;
import fr.fastedit.session.SelectionOutline;

public class FastEdit extends PluginBase {

    /** Operator-only gate for every command and every FastEdit tool. Declared in plugin.yml as default: op. */
    public static final String PERMISSION = "fastedit.use";

    private static FastEdit INSTANCE;
    public static FastEdit get() { return INSTANCE; }

    /**
     * Max blocks ONE edit may touch (//set, //stack, //replace, //paste volume…).
     * Bigger edits are rejected with a message instead of lagging the server.
     * 0 = unlimited. Backed by config.yml {@code max-blocks-per-operation}.
     */
    private static volatile int maxBlocksPerOperation = 3_000_000;
    public static int maxBlocksPerOperation() { return maxBlocksPerOperation; }

    @Override
    public void onLoad() { INSTANCE = this; }

    @Override
    public void onEnable() {
        try {
            EditEngine.boot(this);
            SelectionOutline.boot(this);
            UnknownBlocks.load();
            // PNX reloadConfig() parses plugins/FastEdit/config.yml itself, and the
            // first getConfig() creates an EMPTY file (loadAs("") -> null -> NPE in
            // getInt). Copy the bundled resource over that empty file — never over a
            // user-edited one. A config problem must never kill startup.
            try {
                java.io.File cfgFile = new java.io.File(getDataFolder(), "config.yml");
                if (!cfgFile.exists() || cfgFile.length() == 0) {
                    saveResource("config.yml", true);
                }
                maxBlocksPerOperation = getConfig().getInt("max-blocks-per-operation", 3_000_000);
            } catch (Throwable t) {
                getLogger().error("[FastEdit] config load failed, using default max-blocks-per-operation="
                    + maxBlocksPerOperation + ": " + t);
            }

            safeRegister(new WandListener());
            safeRegister(new CommandAliasListener());

            CommandMap map = getServer().getCommandMap();
            register(map, new WandCommand());
            register(map, new Pos1Command());
            register(map, new Pos2Command());
            register(map, new SelCommand());
            register(map, new OutlineCommand());
            register(map, new SizeCommand());
            register(map, new ExpandCommand());
            register(map, new ExpandRodCommand());
            register(map, new SetCommand());
            register(map, new ReplaceCommand());
            register(map, new WallsCommand());
            register(map, new SphereCommand());
            register(map, new CylCommand());
            register(map, new PyramidCommand());
            register(map, new CopyCommand());
            register(map, new CutCommand());
            register(map, new PasteCommand());
            register(map, new RotateCommand());
            register(map, new FlipCommand());
            register(map, new MoveCommand());
            register(map, new StackCommand());
            register(map, new UndoCommand());
            register(map, new RedoCommand());
            register(map, new SchemCommand());
            register(map, new BrushCommand());
            register(map, new MaskCommand());
            register(map, new InspectCommand());
        register(map, new LineCommand());
        register(map, new HollowCommand());
        register(map, new OverlayCommand());
        register(map, new FacesCommand());
        register(map, new CenterCommand());
        register(map, new ShiftCommand());
        register(map, new ContractCommand());
        register(map, new DrainCommand());
        register(map, new FixWaterCommand());
        register(map, new FixLavaCommand());
        register(map, new ExCommand());
        register(map, new FillCommand());
            register(map, new ButcherCommand());

            // WorldEdit parity — info & selection
            register(map, new PosCommand());
            register(map, new ExpandWandCommand());
            register(map, new OutsetCommand());
            register(map, new InsetCommand());
            register(map, new VolumeCommand());
            register(map, new CountCommand());
            register(map, new ChunkInfoCommand());
            register(map, new ClearHistoryCommand());
            // WorldEdit parity — shapes
            register(map, new HcylCommand());
            register(map, new HpyramidCommand());
            register(map, new MixCommand());
            // WorldEdit parity — replace variants
            register(map, new ReplaceAboveCommand());
            register(map, new ReplaceBelowCommand());
            register(map, new ReplaceNearCommand());
            // WorldEdit parity — nature
            register(map, new SnowCommand());
            register(map, new ThawCommand());
            register(map, new GreenCommand());
            // WorldEdit parity — navigation
            register(map, new JumptoCommand());
            register(map, new ThruCommand());
            register(map, new UpCommand());
            register(map, new AscendCommand());
            register(map, new DescendCommand());
            register(map, new CeilCommand());
            register(map, new UnstuckCommand());
            // WorldEdit parity — utility
            register(map, new CalcCommand());
            register(map, new LoadCommand());
            register(map, new SaveCommand());
            register(map, new SetBiomeCommand());

            getLogger().info("§aFastEdit ready — //wand to start.");
        } catch (Throwable t) {
            getLogger().error("[FastEdit] startup failed: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            t.printStackTrace();
        }
    }

    @Override
    public void onDisable() {
        SelectionOutline.shutdown();
    }

    private void safeRegister(org.powernukkitx.event.Listener listener) {
        // EventBridge instead of PluginManager.registerEvents: registerEvents
        // defines its handler class via ClassLoader.defineClass, which throws
        // InaccessibleObjectException on Java 17+ without --add-opens.
        try { EventBridge.register(this, listener); }
        catch (Throwable t) {
            getLogger().error("[FastEdit] listener " + listener.getClass().getSimpleName() + " failed: " + t.getMessage());
        }
    }

    private void register(CommandMap map, Command cmd) {
        try {
            // The core ships a vanilla /fill (SimpleCommandMap registers it at boot).
            // Without this, //fill dispatches to the vanilla command and FastEdit's
            // fill only lives under the fastedit:fill prefix — replace the core one.
            Command prior = map.getCommand(cmd.getName());
            if (prior != null && prior != cmd) {
                map.unregister(cmd.getName());
                getLogger().info("Replaced core command '" + cmd.getName() + "' with FastEdit.");
            }
            if (!map.register("fastedit", cmd)) {
                getLogger().warning("Command '" + cmd.getName()
                        + "' label conflict: available as fastedit:" + cmd.getName());
            }
        } catch (Throwable t) {
            getLogger().error("[FastEdit] command " + cmd.getName() + " failed to register: " + t.getMessage());
        }
    }
}
