package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.RegionManager;
import dev.kubix.regionguard.core.RegionPolicy;
import org.powernukkitx.Player;
import org.powernukkitx.block.*;
import org.powernukkitx.entity.item.EntityTnt;
import org.powernukkitx.entity.item.EntityTntMinecart;
import org.powernukkitx.entity.mob.EntityCreeper;
import org.powernukkitx.event.*;
import org.powernukkitx.event.block.*;
import org.powernukkitx.event.entity.*;
import org.powernukkitx.level.Position;
import org.powernukkitx.math.BlockFace;
import java.util.ArrayList;
import java.util.LinkedHashSet;

/** Experimental coverage for selected PNX events. Not a comprehensive world protection. */
public final class EnvironmentProtectionListener implements Listener {
    private final RegionManager regions;
    private final RegionPolicy policy;
    public EnvironmentProtectionListener(RegionManager regions, RegionPolicy policy) { this.regions = regions; this.policy = policy; }

    private boolean valid(Position p) { return p != null && p.getLevel() != null; }
    private String world(Position p) { return p.getLevel().getFolderName(); }
    private boolean protectedAt(Position p) {
        return !valid(p) || !regions.at(world(p),p.getFloorX(),p.getFloorY(),p.getFloorZ()).isEmpty();
    }
    private boolean flag(Position p, String flag, boolean fallback) {
        return valid(p) && policy.permitsFlag(world(p),p.getFloorX(),p.getFloorY(),p.getFloorZ(),flag,fallback);
    }
    /** Default: deny environmental effects at protected blocks; allow explicit ALLOW. */
    private boolean environmental(Position p, String flag) {
        return valid(p) && (flag == null ? !protectedAt(p) : flag(p,flag,!protectedAt(p)));
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            // mob-damage: a player may not harm a non-player entity where the flag
            // is denied at the victim's position. Player-owned projectiles are
            // covered too: their damager is the player (EntityDamageByChildEntityEvent).
            if (event instanceof EntityDamageByEntityEvent attack && attack.getDamager() instanceof Player
                    && valid(event.getEntity()) && !flag(event.getEntity(), "mob-damage", true)) event.setCancelled();
            return;
        }
        if (flag(victim,"invincible",false)) { event.setCancelled(); return; }
        if (event instanceof EntityDamageByEntityEvent attack && attack.getDamager() instanceof Player attacker
                && (!flag(victim,"pvp",true) || !flag(attacker,"pvp",true))) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!flag(event.getPosition(),"mob-spawning",true)) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onFlow(LiquidFlowEvent event) {
        String flag = event.getSource() instanceof BlockFlowingLava ? "lava-flow" :
                event.getSource() instanceof BlockFlowingWater ? "water-flow" : null;
        if (flag == null || !environmental(event.getTo(),flag) || !flag(event.getSource(),flag,true)) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onIgnite(BlockIgniteEvent event) {
        String flag = switch (event.getCause()) {
            case LAVA -> "lava-fire";
            case SPREAD -> "fire-spread";
            default -> null;
        };
        if (flag != null && (!environmental(event.getBlock(),flag)
                || (event.getSource() != null && !flag(event.getSource(),flag,true)))) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onBurn(BlockBurnEvent event) {
        if (!environmental(event.getBlock(),"fire-spread")) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onPiston(BlockPistonEvent event) {
        // No actor is available: conservatively block any piston moving or destroying
        // blocks in, into, or out of protected regions.
        if (protectedAt(event.getBlock())) { event.setCancelled(); return; }
        BlockFace direction = event.isExtending() ? event.getDirection() : event.getDirection().getOpposite();
        for (Block block : event.getBlocks()) {
            long x = (long)block.getFloorX()+direction.getXOffset();
            long y = (long)block.getFloorY()+direction.getYOffset();
            long z = (long)block.getFloorZ()+direction.getZOffset();
            if (x<Integer.MIN_VALUE || x>Integer.MAX_VALUE || y<Integer.MIN_VALUE || y>Integer.MAX_VALUE || z<Integer.MIN_VALUE || z>Integer.MAX_VALUE
                    || protectedAt(block) || protectedAt(new Position(x,y,z,block.getLevel()))) { event.setCancelled(); return; }
        }
        for (Block block : event.getDestroyedBlocks()) if (protectedAt(block)) { event.setCancelled(); return; }
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        String flag = event.getEntity() instanceof EntityCreeper ? "creeper-explosion" :
                (event.getEntity() instanceof EntityTnt || event.getEntity() instanceof EntityTntMinecart) ? "tnt" : null;
        if (!environmental(event.getPosition(),flag)) { event.setCancelled(); return; }
        var blocks = new ArrayList<Block>();
        for (Block block : event.getBlockList()) if (environmental(block,flag)) blocks.add(block);
        var ignitions = new LinkedHashSet<Block>();
        for (Block block : event.getIgnitions()) if (environmental(block,flag)) ignitions.add(block);
        event.setBlockList(blocks); event.setIgnitions(ignitions);
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        if (!environmental(event.getPosition(),null)) { event.setCancelled(); return; }
        var blocks = new LinkedHashSet<Block>();
        for (Block block : event.getAffectedBlocks()) if (environmental(block,null)) blocks.add(block);
        var ignitions = new LinkedHashSet<Block>();
        for (Block block : event.getIgnitions()) if (environmental(block,null)) ignitions.add(block);
        event.setAffectedBlocks(blocks); event.setIgnitions(ignitions);
    }
}
