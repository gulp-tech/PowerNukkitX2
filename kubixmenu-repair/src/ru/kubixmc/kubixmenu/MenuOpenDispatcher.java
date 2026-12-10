package ru.kubixmc.kubixmenu;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import org.cloudburstmc.protocol.bedrock.data.PacketViolationSeverity;
import org.cloudburstmc.protocol.bedrock.data.PacketViolationType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.PacketViolationWarningPacket;
import org.powernukkitx.Player;
import org.powernukkitx.event.server.PacketReceiveEvent;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.ItemHandler;
import org.powernukkitx.plugin.PluginBase;

/** Bounded Bedrock window-opening handshake. All gameplay callbacks run on the main thread. */
final class MenuOpenDispatcher {
    private static final int RETRIES = 20;
    private static final int PACKET_VIOLATION_WARNING_ID = 0x9c;
    private static final Map<Player, State> STATES = new HashMap<>();
    private static final Map<FakeInventory, Boolean> CONFIRMED = new WeakHashMap<>();

    static ItemHandler guard(ItemHandler handler) {
        return (inventory, slot, oldItem, newItem, event) -> {
            Player player = event.getPlayer();
            if (!Boolean.TRUE.equals(CONFIRMED.get(inventory)) || player == null
                    || player.getTopWindow().orElse(null) != inventory) {
                event.setCancelled(true);
                return;
            }
            handler.handle(inventory, slot, oldItem, newItem, event);
        };
    }
    private static final class State {
        final Player player;
        final FakeInventory menu;
        final ContainerOpenPacket packet;
        final PluginBase plugin;
        int attempts;
        int outstanding;
        boolean sending = true;
        State(Player player, FakeInventory menu, ContainerOpenPacket packet, PluginBase plugin) {
            this.player = player; this.menu = menu; this.packet = packet; this.plugin = plugin;
        }
    }

    static void start(Player player, BedrockPacket packet, FakeInventory menu, PluginBase plugin) {
        if (!(packet instanceof ContainerOpenPacket open)) throw new IllegalArgumentException("Expected ContainerOpen");
        CONFIRMED.remove(menu);
        State state = new State(player, menu, open, plugin);
        STATES.put(player, state);
        player.sendPacket(open);
        later(state, () -> retry(state), 1);
    }

    private static boolean current(State state) {
        return STATES.get(state.player) == state && state.player.isOnline()
                && state.player.getTopWindow().orElse(null) == state.menu
                && state.player.getWindowId(state.menu) == state.packet.getContainerID();
    }
    private static void later(State state, Runnable task, int ticks) {
        state.plugin.getServer().getScheduler().scheduleDelayedTask(state.plugin, task, ticks);
    }
    private static void retry(State state) {
        if (STATES.get(state.player) != state) return;
        if (!current(state)) { STATES.remove(state.player, state); return; }
        if (!state.sending) return;
        if (state.attempts >= RETRIES) {
            STATES.remove(state.player, state);
            MenuTrace.window(state.player, "opening timed out; closing fake window");
            state.player.removeWindow(state.menu);
            return;
        }
        // A non-server-initiated close is a protocol acknowledgement, followed by
        // a retry. A violation warning for the duplicated open acts as the client's
        // evidence that the original window has been accepted.
        ContainerClosePacket close = new ContainerClosePacket();
        close.setContainerID(state.packet.getContainerID());
        close.setContainerType(state.packet.getContainerType());
        close.setServerInitiatedClose(false);
        state.outstanding++;
        state.attempts++;
        state.player.sendPacket(close);
        state.player.sendPacket(state.packet.clone());
        later(state, () -> retry(state), 1);
    }
    private static void success(State state, String evidence) {
        if (!state.sending || !current(state)) return;
        state.sending = false;
        CONFIRMED.put(state.menu, true);
        MenuTrace.window(state.player, "opening confirmed by " + evidence + " attempts=" + state.attempts);
        state.menu.sendContents(state.player);
        if (state.outstanding == 0) STATES.remove(state.player, state);
        else later(state, () -> STATES.remove(state.player, state), 20);
    }
    static void received(PacketReceiveEvent event) {
        Player player = event.getPlayer();
        if (player == null || event.isCancelled()) return;
        State state = STATES.get(player);
        if (state == null) return;
        if (!current(state)) { STATES.remove(player, state); return; }
        BedrockPacket packet = event.getPacket();
        if (packet instanceof ContainerClosePacket close) {
            if (close.getContainerID() == -1 && close.getContainerType() == ContainerType.NONE
                    && !close.isServerInitiatedClose() && state.sending && !player.isInventoryOpen() && player.getInventoryWindowId() != -1
                    && empty(player.getCraftingGrid()) && empty(player.getCursorInventory())) {
                // Do not acknowledge an unrelated NONE close during dispatch: doing
                // so can close the new screen. Never skip item-return cleanup.
                event.setCancelled(true);
                MenuTrace.window(player, "deferred NONE close during opening");
            } else if (close.getContainerID() == state.packet.getContainerID()) {
                STATES.remove(player, state); // actual close is always allowed
            }
        } else if (packet instanceof PacketViolationWarningPacket warning
                && state.outstanding > 0 && warning.getViolationType() == PacketViolationType.UNKNOWN
                && warning.getViolationSeverity() == PacketViolationSeverity.WARNING
                && warning.getViolatingPacketId() == PACKET_VIOLATION_WARNING_ID) {
            state.outstanding--;
            event.setCancelled(true);
            if (state.sending) success(state, "client retry acknowledgement");
            else if (state.outstanding == 0) STATES.remove(player, state);
        }
    }
    private static boolean empty(Inventory inventory) {
        return inventory != null && inventory.getContents().values().stream().allMatch(item -> item == null || item.isNull());
    }
}
