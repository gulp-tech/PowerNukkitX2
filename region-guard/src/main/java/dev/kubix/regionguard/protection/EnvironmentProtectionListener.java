package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.RegionManager;
import dev.kubix.regionguard.core.RegionPolicy;
import org.powernukkitx.Player;
import org.powernukkitx.block.*;
import org.powernukkitx.entity.item.EntityBoat;
import org.powernukkitx.entity.item.EntityMinecartAbstract;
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
    private final boolean blockClaimExplosions;
    public EnvironmentProtectionListener(RegionManager regions, RegionPolicy policy) { this(regions, policy, false); }
    public EnvironmentProtectionListener(RegionManager regions, RegionPolicy policy, boolean blockClaimExplosions) {
        this.regions = regions; this.policy = policy; this.blockClaimExplosions = blockClaimExplosions;
    }

    private boolean explosionSource(Position p, String name) {
        if (!valid(p)) return false;
        var at = regions.at(world(p), p.getFloorX(), p.getFloorY(), p.getFloorZ());
        // Claim-only sources may explode, but the block list is still filtered by
        // environmental() below. An overlapping ordinary region keeps its policy.
        if (blockClaimExplosions && !at.isEmpty() && at.stream().allMatch(r -> {
            try { dev.kubix.regionguard.core.BlockClaim.fromRegion(r); return true; }
            catch (IllegalArgumentException e) { return false; }
        })) return flag(p, name, true);
        return environmental(p, name);
    }

    private boolean valid(Position p) { return p != null && p.getLevel() != null; }
    private String world(Position p) { return p.getLevel().getFolderName(); }
    private boolean claimAnchor(Position p) {
        if (!valid(p)) return false;
        for (var region : regions.at(world(p), p.getFloorX(), p.getFloorY(), p.getFloorZ())) {
            if (!region.textFlags().containsKey("blockclaim.version")) continue;
            try {
                var claim = dev.kubix.regionguard.core.BlockClaim.fromRegion(region);
                if (claim.x() == p.getFloorX() && claim.y() == p.getFloorY() && claim.z() == p.getFloorZ()) return true;
            } catch (IllegalArgumentException e) { return true; }
        }
        return false;
    }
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
            // Boats and minecarts are covered by vehicle-destroy (WorldGuard 7 parity).
            if (event instanceof EntityDamageByEntityEvent attack && attack.getDamager() instanceof Player
                    && valid(event.getEntity())) {
                String flag = (event.getEntity() instanceof EntityBoat || event.getEntity() instanceof EntityMinecartAbstract)
                        ? "vehicle-destroy" : "mob-damage";
                if (!flag(event.getEntity(), flag, true)) event.setCancelled();
            }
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
            case FLINT_AND_STEEL, FIREBALL -> "lighter";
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
        // blocks in, into, or out of protected regions — unless the region sets
        // piston-move=allow (WorldGuard 7 parity, keeps deny as the default).
        if (claimAnchor(event.getBlock()) || !environmental(event.getBlock(), "piston-move")) { event.setCancelled(); return; }
        BlockFace direction = event.isExtending() ? event.getDirection() : event.getDirection().getOpposite();
        for (Block block : event.getBlocks()) {
            long x = (long)block.getFloorX()+direction.getXOffset();
            long y = (long)block.getFloorY()+direction.getYOffset();
            long z = (long)block.getFloorZ()+direction.getZOffset();
            if (x<Integer.MIN_VALUE || x>Integer.MAX_VALUE || y<Integer.MIN_VALUE || y>Integer.MAX_VALUE || z<Integer.MIN_VALUE || z>Integer.MAX_VALUE
                    || claimAnchor(block) || claimAnchor(new Position(x,y,z,block.getLevel()))
                    || !environmental(block, "piston-move") || !environmental(new Position(x,y,z,block.getLevel()), "piston-move")) { event.setCancelled(); return; }
        }
        for (Block block : event.getDestroyedBlocks()) if (claimAnchor(block) || !environmental(block, "piston-move")) { event.setCancelled(); return; }
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        // Everything that is not a creeper or TNT (beds, ghast fireballs, respawning
        // anchors, unknown sources) is governed by other-explosion.
        String flag = event.getEntity() instanceof EntityCreeper ? "creeper-explosion" :
                (event.getEntity() instanceof EntityTnt || event.getEntity() instanceof EntityTntMinecart) ? "tnt" : "other-explosion";
        if (!explosionSource(event.getPosition(),flag)) { event.setCancelled(); return; }
        var blocks = new ArrayList<Block>();
        for (Block block : event.getBlockList()) if (!claimAnchor(block) && environmental(block,flag)) blocks.add(block);
        var ignitions = new LinkedHashSet<Block>();
        for (Block block : event.getIgnitions()) if (environmental(block,flag)) ignitions.add(block);
        event.setBlockList(blocks); event.setIgnitions(ignitions);
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        // Bed/anchor explosions arrive as block explosions: other-explosion governs them.
        if (!explosionSource(event.getPosition(),"other-explosion")) { event.setCancelled(); return; }
        var blocks = new LinkedHashSet<Block>();
        for (Block block : event.getAffectedBlocks()) if (!claimAnchor(block) && environmental(block,"other-explosion")) blocks.add(block);
        var ignitions = new LinkedHashSet<Block>();
        for (Block block : event.getIgnitions()) if (environmental(block,"other-explosion")) ignitions.add(block);
        event.setAffectedBlocks(blocks); event.setIgnitions(ignitions);
    }
}
