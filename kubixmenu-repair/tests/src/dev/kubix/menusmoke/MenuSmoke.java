package dev.kubix.menusmoke;

import java.lang.reflect.*;
import java.util.*;
import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.level.Level;
import org.powernukkitx.plugin.PluginBase;

/** Server-side stand-in only: no real Bedrock packets or client rendering. */
public final class MenuSmoke extends PluginBase {
    private static Inventory opened;
    private static Runnable closeAck;
    private static FakeInventory fakeInventory;
    private static long balance;
    private static int removedCount;
    private static boolean partialDelivery;
    private static boolean runInventoryClose;
    private static final com.google.common.collect.BiMap<Byte, Inventory> windowIndex = com.google.common.collect.HashBiMap.create();
    private static org.powernukkitx.inventory.CraftingGridInventory craftingGrid;
    private static org.powernukkitx.inventory.PlayerCursorInventory cursorInventory;
    private static FakePlayer fixturePlayer;
    public static class FakeHolder extends org.powernukkitx.network.process.PlayerSessionHolder {
        public FakeHolder() { super(null, null); }
        @Override public Player getPlayer() { return fixturePlayer; }
    }
    private static final List<org.cloudburstmc.protocol.bedrock.packet.BedrockPacket> packets = new ArrayList<>();
    public long getBalance(UUID id) { return balance; }
    public boolean charge(UUID id, long amount) { balance -= amount; return true; }
    public void refund(UUID id, long amount) { balance += amount; }
    public static class FakeInventory extends org.powernukkitx.inventory.HumanInventory {
        public FakeInventory() { super(null); }
        @Override public boolean canAddItem(org.powernukkitx.item.Item item) { return true; }
        @Override public org.powernukkitx.item.Item[] addItem(org.powernukkitx.item.Item... items) {
            if (!partialDelivery) return org.powernukkitx.item.Item.EMPTY_ARRAY;
            var remaining = items[0].clone(); remaining.setCount(3);
            return new org.powernukkitx.item.Item[]{remaining};
        }
        @Override public org.powernukkitx.item.Item[] removeItem(org.powernukkitx.item.Item... items) {
            removedCount = items[0].getCount();
            return org.powernukkitx.item.Item.EMPTY_ARRAY;
        }
    }
    public static class FakePlayer extends Player {
        public FakePlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return new UUID(42, 23); }
        @Override public String getName() { return "MenuSmoke"; }
        @Override public String getDisplayName() { return "MenuSmoke"; }
        @Override public Level getLevel() { return Server.getInstance().getDefaultLevel(); }
        @Override public Server getServer() { return Server.getInstance(); }
        @Override public boolean isOnline() { return true; }
        @Override public org.powernukkitx.level.Position getPosition() { return new org.powernukkitx.level.Position(20, 80, 20, getLevel()); }
        @Override public org.powernukkitx.math.Vector3 getDirectionVector() { return new org.powernukkitx.math.Vector3(1, 0, 0); }
        @Override public float getWidth() { return 0.6f; }
        @Override public float getHeight() { return 1.8f; }
        @Override public void sendPacket(org.cloudburstmc.protocol.bedrock.packet.BedrockPacket packet) {
            var event = new org.powernukkitx.event.server.PacketSendEvent(this, packet);
            getServer().getPluginManager().callEvent(event);
            if (!event.isCancelled()) packets.add(packet);
        }
        @Override public org.powernukkitx.inventory.HumanInventory getInventory() { return fakeInventory; }
        @Override public int addWindow(Inventory inventory) { opened = inventory; return 7; }
        @Override public Optional<Inventory> getTopWindow() { return Optional.ofNullable(opened); }
        @Override public int getWindowId(Inventory inventory) { return inventory == opened ? 7 : -1; }
        @Override public com.google.common.collect.BiMap<Byte, Inventory> getWindowIndex() { return MenuSmoke.windowIndex; }
        @Override public Inventory getWindowById(int id) { return MenuSmoke.windowIndex.get((byte) id); }
        @Override public int getInventoryWindowId() { return Integer.MIN_VALUE; }
        @Override public void setClosingWindowId(int id) { }
        @Override public int getClosingWindowId() { return Integer.MIN_VALUE; }
        @Override public org.powernukkitx.inventory.CraftingGridInventory getCraftingGrid() { return craftingGrid; }
        @Override public org.powernukkitx.inventory.PlayerCursorInventory getCursorInventory() { return cursorInventory; }
        @Override public int addWindow(Inventory inventory, Byte id) { MenuSmoke.windowIndex.put(id, inventory); return id; }
        @Override public void removeWindow(Inventory inventory) {
            if (inventory == opened && runInventoryClose) inventory.close(this);
            if (inventory == opened) opened = null;
            MenuSmoke.windowIndex.values().remove(inventory);
        }
        @Override public void waitForAck(Runnable runnable) { closeAck = runnable; }
        @Override public void sendMessage(String msg) { /* messages are not a client/UI assertion */ }
    }
    @Override public void onEnable() {
        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            try { runTest(); }
            catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
        }, 40);
    }
    private void runTest() throws Exception {
        var plugin = getServer().getPluginManager().getPlugin("KubixMENU");
        if (plugin == null || !plugin.isEnabled()) throw new AssertionError("KubixMENU not enabled");
        if (java.util.Arrays.stream(org.powernukkitx.event.server.PacketSendEvent.getHandlers().getRegisteredListeners())
                .noneMatch(l -> l.getPlugin() == plugin && l.getListener().getClass().getSimpleName().equals("MenuPacketTrace")))
            throw new AssertionError("Packet observer was not registered");
        var cls = plugin.getClass();
        var field = cls.getDeclaredField("menus"); field.setAccessible(true);
        var menus = (List<?>) field.get(plugin);
        if (menus.size() != 13) throw new AssertionError("Expected 13 menus, got " + menus.size());
        var defClass = menus.get(0).getClass();
        var source = defClass.getDeclaredMethod("source"); source.setAccessible(true);
        var items = defClass.getDeclaredMethod("items"); items.setAccessible(true);
        var open = cls.getDeclaredMethod("openMenu", Player.class, defClass); open.setAccessible(true);
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
        var unsafe = (sun.misc.Unsafe)f.get(null);
        var player = (FakePlayer) unsafe.allocateInstance(FakePlayer.class);
        player.spawned = true; // BaseInventory refuses to send contents to unspawned players
        fixturePlayer = player;
        craftingGrid = new org.powernukkitx.inventory.CraftingGridInventory(player);
        cursorInventory = new org.powernukkitx.inventory.PlayerCursorInventory(player);
        Inventory mainWindow = null;
        Inventory doubleWindow = null;
        org.powernukkitx.inventory.fake.FakeBlock doubleBlock = null;
        org.powernukkitx.inventory.fake.FakeBlock singleBlock = null;
        int totalItems = 0;
        for (Object menu : menus) {
            opened = null;
            try { open.invoke(plugin, player, menu); }
            catch (InvocationTargetException ex) { throw new AssertionError("Opening " + source.invoke(menu), ex.getCause()); }
            if (opened == null) throw new AssertionError("Window not opened for " + source.invoke(menu));
            String menuSource = (String)source.invoke(menu);
            if (menuSource.equals("menu.yml")) mainWindow = opened;
            if (menuSource.equals("menu.yml") || menuSource.equals("menus/donateshop.yml")) {
                // Inspect the actual PNX FakeBlock packets; no real client receives them.
                var inventoryClass = opened.getClass();
                String fieldName = opened.getSize() == 27 ? "chest" : "fakeDoubleChest";
                var fake = inventoryClass.getDeclaredField(fieldName); fake.setAccessible(true);
                var block = (org.powernukkitx.inventory.fake.FakeBlock)fake.get(opened);
                if (opened.getSize() == 54) { doubleWindow = opened; doubleBlock = block; }
                else singleBlock = block;
                packets.clear();
                block.create(player, ((org.powernukkitx.inventory.fake.FakeInventory)opened).getTitle());
                var actors = packets.stream().filter(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.BlockActorDataPacket)
                        .map(p -> (org.cloudburstmc.protocol.bedrock.packet.BlockActorDataPacket)p).toList();
                int expected = opened.getSize() == 27 ? 1 : 2;
                var blocks = packets.stream().filter(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket)
                        .map(p -> (org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket)p).toList();
                if (blocks.size() != expected || blocks.stream().anyMatch(p -> !p.getFlags().contains(org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket.Flag.NETWORK)))
                    throw new AssertionError("Fake chest update missing NETWORK flag");
                if (actors.size() != expected) throw new AssertionError("Bad fake chest count " + menuSource);
                for (var actor : actors) {
                    var nbt = actor.getActorDataTags();
                    if (!"Chest".equals(nbt.getString("id"))) throw new AssertionError("Bad chest entity id: " + nbt);
                    if (expected == 2 && !nbt.containsKey("pairx")) throw new AssertionError("Missing double chest pair");
                }
                if (expected == 2) {
                    if (!(packets.get(0) instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket)
                            || !(packets.get(1) instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket))
                        throw new AssertionError("Both blocks must precede actor data");
                    var a = actors.get(0); var b = actors.get(1);
                    var ap = a.getBlockPosition(); var bp = b.getBlockPosition();
                    var an = a.getActorDataTags(); var bn = b.getActorDataTags();
                    if (an.getInt("pairx") != bp.getX() || an.getInt("pairz") != bp.getZ()
                            || bn.getInt("pairx") != ap.getX() || bn.getInt("pairz") != ap.getZ()
                            || an.getBoolean("pairlead") == bn.getBoolean("pairlead"))
                        throw new AssertionError("Invalid chest pair tags: " + an + " " + bn);
                }
                String methodName = opened.getSize() == 27 ? "openAfterSpawn" : "openAfterFakeChestSpawn";
                var openAfter = inventoryClass.getDeclaredMethod(methodName, Player.class); openAfter.setAccessible(true);
                openAfter.invoke(opened, player);
                if (packets.stream().noneMatch(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket))
                    throw new AssertionError("No ContainerOpen for " + menuSource);
                if (expected == 2) {
                    var sentOpen = (org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket) packets.stream()
                            .filter(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket).findFirst().orElseThrow();
                    var lead = actors.stream().filter(p -> p.getActorDataTags().getBoolean("pairlead")).findFirst().orElseThrow();
                    if (!sentOpen.getPosition().equals(lead.getBlockPosition())) throw new AssertionError("Open position is not lead chest");
                }
                if (packets.stream().noneMatch(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket))
                    throw new AssertionError("No InventoryContent for " + menuSource);
                if (packets.stream().anyMatch(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket))
                    throw new AssertionError("Unexpected ContainerClose for " + menuSource);
                getLogger().info("MENU_SMOKE_PACKET_PASSED " + menuSource + " actors=" + expected);
            }
            int n = ((List<?>)items.invoke(menu)).size(); totalItems += n;
            getLogger().info("MENU_SMOKE_OPENED " + source.invoke(menu) + " items=" + n + " slots=" + opened.getSize());
        }
        // A real close of a 54-slot window must schedule fake-block cleanup.
        opened = doubleWindow;
        windowIndex.clear(); windowIndex.put((byte)-1, craftingGrid); windowIndex.put((byte)7, doubleWindow);
        var rejected = new org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket();
        rejected.setContainerID((byte)7);
        rejected.setContainerType(org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType.CONTAINER);
        var rejectedEvent = new org.powernukkitx.event.server.PacketReceiveEvent(player, rejected);
        getServer().getPluginManager().callEvent(rejectedEvent);
        if (rejectedEvent.isCancelled()) throw new AssertionError("Rejected double chest left open");
        var rejectedHolder = (FakeHolder) unsafe.allocateInstance(FakeHolder.class);
        runInventoryClose = true;
        new org.powernukkitx.network.process.handler.ContainerCloseHandler().handle(rejected, rejectedHolder, getServer());
        runInventoryClose = false;
        if (opened != null || closeAck == null) throw new AssertionError("Rejected chest did not schedule cleanup");
        closeAck.run();
        var blockToCheck = doubleBlock;
        var newBlock = singleBlock;
        var oldPositions = doubleBlock.getLastPositions(player).stream().map(p -> org.cloudburstmc.math.vector.Vector3i.from(p.getFloorX(), p.getFloorY(), p.getFloorZ())).toList();
        newBlock.create(player, "New window");
        var newPositions = newBlock.getLastPositions(player).stream().map(p -> org.cloudburstmc.math.vector.Vector3i.from(p.getFloorX(), p.getFloorY(), p.getFloorZ())).toList();
        if (oldPositions.stream().noneMatch(newPositions::contains)) throw new AssertionError("Fixture chests do not overlap");
        packets.clear();
        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            try {
                if (!blockToCheck.getLastPositions(player).isEmpty()) throw new AssertionError("Chest positions not restored");
                var updates = packets.stream().filter(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket)
                        .map(p -> ((org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket)p).getBlockPosition()).toList();
                for (var pos : oldPositions) {
                    if (newPositions.contains(pos) && updates.contains(pos)) throw new AssertionError("Old cleanup erased new window");
                    if (!newPositions.contains(pos) && !updates.contains(pos)) throw new AssertionError("Old chest half not restored");
                }
                newBlock.remove(player);
                getLogger().info("MENU_SMOKE_REJECTED_DOUBLE_CLEANUP_PASSED");
            } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
        }, 3);
        // Reproduce handling of a client close for the permanent crafting window (-1).
        opened = mainWindow;
        windowIndex.clear(); windowIndex.put((byte)-1, craftingGrid);
        var closePacket = new org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket();
        closePacket.setContainerID((byte)-1);
        closePacket.setContainerType(org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType.INVENTORY);
        var closeEvent = new org.powernukkitx.event.server.PacketReceiveEvent(player, closePacket);
        packets.clear();
        getServer().getPluginManager().callEvent(closeEvent);
        if (closeEvent.isCancelled()) throw new AssertionError("Single chest rejected close was suppressed");
        var holder = (FakeHolder) unsafe.allocateInstance(FakeHolder.class);
        new org.powernukkitx.network.process.handler.ContainerCloseHandler().handle(closePacket, holder, getServer());
        if (opened != null) throw new AssertionError("Rejected single chest remained open");
        long acknowledgements = packets.stream().filter(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket c && c.getContainerID() == -1 && !c.isServerInitiatedClose()).count();
        if (acknowledgements != 1) throw new AssertionError("Missing -1 close acknowledgement");
        // Closing the active window must still flow through the actual PNX handler.
        opened = mainWindow;
        windowIndex.put((byte)7, mainWindow);
        var ownPacket = new org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket();
        ownPacket.setContainerID((byte)7);
        ownPacket.setContainerType(org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType.CONTAINER);
        var ownEvent = new org.powernukkitx.event.server.PacketReceiveEvent(player, ownPacket);
        getServer().getPluginManager().callEvent(ownEvent);
        if (ownEvent.isCancelled()) throw new AssertionError("Suppressed menu's own close");
        new org.powernukkitx.network.process.handler.ContainerCloseHandler().handle(ownPacket, holder, getServer());
        if (opened != null) throw new AssertionError("Menu's own close did not remove the window");
        getLogger().info("MENU_SMOKE_CLOSE_MINUS_ONE_AND_OWN_ID_PASSED");
        // Exercise the real partial-delivery rollback branch using a fake points API
        // and inventory. No real currency or production plugin is involved.
        fakeInventory = (FakeInventory) unsafe.allocateInstance(FakeInventory.class);
        for (String[] entry : new String[][]{
                {"pointsApi", ""}, {"pointsBalanceMethod", "getBalance"},
                {"pointsChargeMethod", "charge"}, {"pointsRefundMethod", "refund"}}) {
            var pf = cls.getDeclaredField(entry[0]); pf.setAccessible(true);
            if (entry[1].isEmpty()) pf.set(plugin, this);
            else if (entry[1].equals("getBalance")) pf.set(plugin, getClass().getMethod(entry[1], UUID.class));
            else pf.set(plugin, getClass().getMethod(entry[1], UUID.class, long.class));
        }
        Object valuable = menus.stream().filter(m -> {
            try { return source.invoke(m).equals("menus/donate-valuable.yml"); } catch (Exception e) { throw new RuntimeException(e); }
        }).findFirst().orElseThrow();
        List<?> products = (List<?>)items.invoke(valuable);
        var price = products.get(0).getClass().getDeclaredMethod("price"); price.setAccessible(true);
        Object product = null;
        for (Object item : products) if (((Long) price.invoke(item)) == 399L) { product = item; break; }
        if (product == null) throw new AssertionError("Test product missing");
        var purchase = cls.getDeclaredMethod("purchaseMenuItem", Player.class, product.getClass(), String.class);
        purchase.setAccessible(true);
        balance = 10000; partialDelivery = true; removedCount = 0;
        boolean result;
        try { result = (Boolean)purchase.invoke(plugin, player, product, "smoke"); }
        catch (InvocationTargetException ex) { throw new AssertionError("Partial purchase rollback", ex.getCause()); }
        if (result || balance != 10000 || removedCount != 5) throw new AssertionError("Partial purchase rollback or refund");
        balance = 10000; partialDelivery = false;
        result = (Boolean)purchase.invoke(plugin, player, product, "smoke");
        if (!result || balance != 9601) throw new AssertionError("Successful mock purchase");
        getLogger().info("MENU_SMOKE_MOCK_PURCHASE_PASSED (including partial rollback)");
        // Exercise scheduling and two queued transitions, with a manually supplied ACK.
        // This does not emulate the client's GUI or real network acknowledgements.
        var command = cls.getDeclaredMethod("openMenuCommand", org.powernukkitx.command.CommandSender.class, defClass);
        command.setAccessible(true);
        Object main = menus.stream().filter(m -> {
            try { return source.invoke(m).equals("menu.yml"); } catch (Exception e) { throw new RuntimeException(e); }
        }).findFirst().orElseThrow();
        Object shop = menus.stream().filter(m -> {
            try { return source.invoke(m).equals("menus/donateshop.yml"); } catch (Exception e) { throw new RuntimeException(e); }
        }).findFirst().orElseThrow();
        Object test = menus.stream().filter(m -> {
            try { return source.invoke(m).equals("menus/test.yml"); } catch (Exception e) { throw new RuntimeException(e); }
        }).findFirst().orElseThrow();
        opened = null;
        int count = totalItems;
        Inventory mainMenuForHandshake = mainWindow;
        command.invoke(plugin, player, main);
        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            try {
                if (opened == null || opened.getSize() != 27) throw new AssertionError("First scheduled menu");
                closeAck = null;
                command.invoke(plugin, player, shop);
                command.invoke(plugin, player, test);
                if (opened != null || closeAck == null) throw new AssertionError("Waiting for close ACK");
                closeAck.run();
                getServer().getScheduler().scheduleDelayedTask(this, () -> {
                    try {
                        if (opened == null || opened.getSize() != 27) throw new AssertionError("Latest menu transition");
                        String title = ((org.powernukkitx.inventory.fake.FakeInventory)opened).getTitle();
                        if (!title.contains("Тестовое")) throw new AssertionError("Wrong queued menu: " + title);
                        runHandshakeTest(player, mainMenuForHandshake, (PluginBase) plugin, menus.size(), count);
                    } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
                }, 5);
            } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
        }, 5);
    }

    private void runHandshakeTest(FakePlayer player, Inventory menu, PluginBase plugin, int menuCount, int count) throws Exception {
        var dispatcher = plugin.getClass().getClassLoader().loadClass("ru.kubixmc.kubixmenu.MenuOpenDispatcher");
        var start = dispatcher.getDeclaredMethod("start", Player.class, org.cloudburstmc.protocol.bedrock.packet.BedrockPacket.class,
                org.powernukkitx.inventory.fake.FakeInventory.class, PluginBase.class);
        start.setAccessible(true);
        var guard = dispatcher.getDeclaredMethod("guard", org.powernukkitx.inventory.fake.ItemHandler.class);
        guard.setAccessible(true);
        int[] called = {0};
        org.powernukkitx.inventory.fake.ItemHandler delegate = (inv, slot, oldItem, newItem, event) -> called[0]++;
        var guarded = (org.powernukkitx.inventory.fake.ItemHandler) guard.invoke(null, delegate);
        opened = menu;
        windowIndex.clear(); windowIndex.put((byte)-1, craftingGrid); windowIndex.put((byte)7, menu);
        var openPacket = new org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket();
        openPacket.setContainerID((byte)7);
        openPacket.setContainerType(org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType.CONTAINER);
        openPacket.setPosition(org.cloudburstmc.math.vector.Vector3i.from(18, 80, 20));
        start.invoke(null, player, openPacket, menu, plugin);
        var pendingClick = new org.powernukkitx.event.inventory.ItemStackRequestActionEvent(player, null, null);
        guarded.handle((org.powernukkitx.inventory.fake.FakeInventory)menu, 0, null, null, pendingClick);
        if (!pendingClick.isCancelled() || called[0] != 0) throw new AssertionError("Unconfirmed menu invoked click handler");
        var nonePacket = new org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket();
        nonePacket.setContainerID((byte)-1);
        nonePacket.setContainerType(org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType.NONE);
        var none = new org.powernukkitx.event.server.PacketReceiveEvent(player, nonePacket);
        packets.clear(); getServer().getPluginManager().callEvent(none);
        if (!none.isCancelled() || !packets.isEmpty() || opened != menu) throw new AssertionError("NONE transition not deferred safely");
        craftingGrid.setItem(0, org.powernukkitx.item.Item.get("minecraft:stone"));
        var occupied = new org.powernukkitx.event.server.PacketReceiveEvent(player, nonePacket);
        getServer().getPluginManager().callEvent(occupied);
        if (occupied.isCancelled()) throw new AssertionError("Suppressed item return from occupied crafting grid");
        craftingGrid.clearAll();
        // A real close for the menu's own ID must never be swallowed, even while opening.
        var ownPacket = new org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket();
        ownPacket.setContainerID((byte)7); ownPacket.setContainerType(org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType.CONTAINER);
        var own = new org.powernukkitx.event.server.PacketReceiveEvent(player, ownPacket);
        getServer().getPluginManager().callEvent(own);
        if (own.isCancelled()) throw new AssertionError("Own window close suppressed during dispatch");
        player.removeWindow(menu);
        opened = menu; windowIndex.put((byte)7, menu);
        packets.clear(); start.invoke(null, player, openPacket, menu, plugin); packets.clear();
        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            try {
                boolean retried = packets.stream().anyMatch(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket o && o.getContainerID() == 7);
                boolean ackClose = packets.stream().anyMatch(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket c && c.getContainerID() == 7 && !c.isServerInitiatedClose());
                if (!retried || !ackClose) throw new AssertionError("No bounded protocol retry");
                var unrelated = new org.cloudburstmc.protocol.bedrock.packet.PacketViolationWarningPacket();
                unrelated.setViolationType(org.cloudburstmc.protocol.bedrock.data.PacketViolationType.PACKET_MALFORMED);
                unrelated.setViolationSeverity(org.cloudburstmc.protocol.bedrock.data.PacketViolationSeverity.WARNING);
                unrelated.setViolatingPacketId(0x9c);
                var unrelatedEvent = new org.powernukkitx.event.server.PacketReceiveEvent(player, unrelated);
                getServer().getPluginManager().callEvent(unrelatedEvent);
                if (unrelatedEvent.isCancelled()) throw new AssertionError("Suppressed unrelated warning");
                var warning = new org.cloudburstmc.protocol.bedrock.packet.PacketViolationWarningPacket();
                warning.setViolationType(org.cloudburstmc.protocol.bedrock.data.PacketViolationType.UNKNOWN);
                warning.setViolationSeverity(org.cloudburstmc.protocol.bedrock.data.PacketViolationSeverity.WARNING);
                warning.setViolatingPacketId(0x9c);
                var ack = new org.powernukkitx.event.server.PacketReceiveEvent(player, warning);
                packets.clear(); getServer().getPluginManager().callEvent(ack);
                if (!ack.isCancelled() || packets.stream().noneMatch(p -> p instanceof org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket))
                    throw new AssertionError("Client acknowledgement did not finalize and resync");
                var confirmedClick = new org.powernukkitx.event.inventory.ItemStackRequestActionEvent(player, null, null);
                guarded.handle((org.powernukkitx.inventory.fake.FakeInventory)menu, 0, null, null, confirmedClick);
                if (confirmedClick.isCancelled() || called[0] != 1) throw new AssertionError("Confirmed menu handler blocked");
                var lateNone = new org.powernukkitx.event.server.PacketReceiveEvent(player, nonePacket);
                getServer().getPluginManager().callEvent(lateNone);
                if (!lateNone.isCancelled() || opened != menu) throw new AssertionError("Late NONE closed confirmed menu");
                // Even after all expected warnings, a late NONE must not destroy the window.
                for (int i = 0; i < 20; i++) getServer().getPluginManager().callEvent(
                        new org.powernukkitx.event.server.PacketReceiveEvent(player, warning));
                var afterWarnings = new org.powernukkitx.event.server.PacketReceiveEvent(player, nonePacket);
                getServer().getPluginManager().callEvent(afterWarnings);
                if (!afterWarnings.isCancelled() || opened != menu) throw new AssertionError("Late NONE after warnings closed menu");
                craftingGrid.setItem(0, org.powernukkitx.item.Item.get("minecraft:stone"));
                var occupiedDuringFinalization = new org.powernukkitx.event.server.PacketReceiveEvent(player, nonePacket);
                getServer().getPluginManager().callEvent(occupiedDuringFinalization);
                if (occupiedDuringFinalization.isCancelled()) throw new AssertionError("Suppressed occupied grid after confirmation");
                craftingGrid.clearAll();
                var closeAfterConfirm = new org.powernukkitx.event.server.PacketReceiveEvent(player, ownPacket);
                getServer().getPluginManager().callEvent(closeAfterConfirm);
                if (closeAfterConfirm.isCancelled()) throw new AssertionError("Own close suppressed during finalization");
                player.removeWindow(menu);
                opened = menu; windowIndex.put((byte)7, menu);
                start.invoke(null, player, openPacket, menu, plugin);
                var reopenedClick = new org.powernukkitx.event.inventory.ItemStackRequestActionEvent(player, null, null);
                guarded.handle((org.powernukkitx.inventory.fake.FakeInventory)menu, 0, null, null, reopenedClick);
                if (!reopenedClick.isCancelled() || called[0] != 1) throw new AssertionError("Stale confirmation accepted on reopen");
                getServer().getScheduler().scheduleDelayedTask(this, () -> {
                    try {
                        var ackAgain = new org.powernukkitx.event.server.PacketReceiveEvent(player, warning);
                        getServer().getPluginManager().callEvent(ackAgain);
                        if (!ackAgain.isCancelled()) throw new AssertionError("Second acknowledgement missed");
                        getServer().getScheduler().scheduleDelayedTask(this, () -> {
                            try {
                                var afterGrace = new org.powernukkitx.event.server.PacketReceiveEvent(player, nonePacket);
                                getServer().getPluginManager().callEvent(afterGrace);
                                if (afterGrace.isCancelled()) throw new AssertionError("NONE remained suppressed after finalization timeout");
                                player.removeWindow(menu);
                                // No acknowledgement: bounded timeout removes the top window.
                                opened = menu; windowIndex.put((byte)7, menu);
                                start.invoke(null, player, openPacket, menu, plugin);
                                getServer().getScheduler().scheduleDelayedTask(this, () -> {
                                    try {
                                        if (opened != null) throw new AssertionError("Unconfirmed window survived timeout");
                                        getLogger().info("MENU_SMOKE_HANDSHAKE_FINALIZATION_AND_TIMEOUT_PASSED");
                                        getLogger().info("MENU_SMOKE_PASSED menus=" + menuCount + " definitions=" + count + " queued-transitions=2");
                                    } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
                                }, 25);
                            } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
                        }, 22);
                    } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
                }, 3);
            } catch (Throwable ex) { getLogger().critical("MENU_SMOKE_FAILED", ex); }
        }, 3);
    }
}
