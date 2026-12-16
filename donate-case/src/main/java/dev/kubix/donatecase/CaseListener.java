package dev.kubix.donatecase;

import dev.kubix.donatecase.core.CaseData;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.math.Vector3;

/**
 * Opens cases on right-click and protects case blocks from being broken.
 * The interact event is always cancelled for a case block so the underlying
 * block (chest, door, …) never triggers its own behaviour.
 */
public final class CaseListener implements Listener {
    private final DonateCasePlugin plugin;

    public CaseListener(DonateCasePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        PlayerInteractEvent.Action action = event.getAction();
        // PNX шлёт RIGHT_CLICK_BLOCK (PLAYER_INPUT) либо RIGHT_HOLD_BLOCK
        // (prediction-путь) — без отмены второго ванильный шалкер/сундук
        // успевает открыться поверх кейса.
        boolean right = action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                || action == PlayerInteractEvent.Action.RIGHT_HOLD_BLOCK;
        if (!right && action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) return;
        Vector3 block = event.getBlock();
        if (block == null) return;
        Player player = event.getPlayer();
        if (player == null || player.getLevel() == null) return;
        CaseData data = plugin.cases().byPos(player.getLevel().getFolderName(),
                block.getFloorX(), block.getFloorY(), block.getFloorZ());
        if (data == null) {
            // клик по сундуку активной мини-игры «4 сундука» = выбор
            if (right && plugin.handleChoiceClick(player, player.getLevel().getFolderName(),
                    block.getFloorX(), block.getFloorY(), block.getFloorZ())) {
                event.setCancelled(true); // ванильный сундук мини-игры не открываем
            }
            return;
        }
        event.setCancelled(true);
        if (action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
            plugin.preview(player, data);   // левый клик — список наград с шансами
        } else {
            plugin.openCase(player, data);  // правый клик — открытие (кулдаун против повторов)
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        var block = event.getBlock();
        if (block == null || block.getLevel() == null) return;
        CaseData data = plugin.cases().byPos(block.getLevel().getFolderName(),
                block.getFloorX(), block.getFloorY(), block.getFloorZ());
        if (data == null) {
            // сундуки мини-игры «4 сундука» ломать нельзя (молча)
            if (plugin.isChoiceBlock(block.getLevel().getFolderName(),
                    block.getFloorX(), block.getFloorY(), block.getFloorZ())) {
                event.setCancelled(true);
            }
            return;
        }
        event.setCancelled(true);
        // Ломатель без прав получает молчаливую отмену; подсказка — только админу.
        if (event.getPlayer() != null && event.getPlayer().hasPermission("donatecase.admin")) {
            event.getPlayer().sendMessage(plugin.msg("protected", "case", data.name));
        }
    }
}
