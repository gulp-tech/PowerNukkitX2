package fr.fastedit.command;

import org.powernukkitx.Player;
import org.powernukkitx.registry.Registries;
import fr.fastedit.FastEdit;
import fr.fastedit.math.Region;
import fr.fastedit.session.Session;

/**
 * {@code //setbiome <biome>} — set the biome of the whole selection
 * (e.g. {@code //setbiome desert}). Synchronous and without undo, like
 * WorldEdit's biome writes.
 */
public class SetBiomeCommand extends FeCommand {
    public SetBiomeCommand() { super("setbiome", "Set the biome of the selection (no undo).");
        params(txt("biome", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //setbiome <biome>   e.g. //setbiome desert");
        require(session.hasSelection(), "no selection — set pos1/pos2 first");

        String raw = args[0].trim();
        String bare = raw.contains(":") ? raw.substring(raw.lastIndexOf(':') + 1) : raw;
        int id = Registries.BIOME.getBiomeId("minecraft:" + bare);
        // getBiomeId() silently defaults to 0 for unknown names, so verify the
        // round-trip through the registry before trusting the id.
        String back = Registries.BIOME.getBiomeName(id);
        require(back != null && bare.equalsIgnoreCase(back),
            "unknown biome: " + raw + " (examples: plains, desert, jungle, taiga)");

        Region r = session.region();
        int max = FastEdit.maxBlocksPerOperation();
        require(max <= 0 || r.volume() <= max,
            "selection too large for //setbiome: " + r.volume()
                + " blocks exceeds max-blocks-per-operation (" + max + ")");

        var level = session.level();
        int x0 = r.min().x(), x1 = r.max().x();
        int y0 = r.min().y(), y1 = r.max().y();
        int z0 = r.min().z(), z1 = r.max().z();
        long n = 0;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) {
                    level.setBiomeId(x, y, z, id);
                    n++;
                }
        p.sendMessage("§dFastEdit §7| biome §f" + bare + " §7set in §f" + n + " §7positions (no undo).");
        return true;
    }
}
