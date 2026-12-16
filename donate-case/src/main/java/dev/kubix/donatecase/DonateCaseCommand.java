package dev.kubix.donatecase;

import dev.kubix.donatecase.core.CaseData;
import dev.kubix.donatecase.core.Reward;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.item.Item;

import java.util.List;

/** All {@code /donatecase} subcommands. Player-only, {@code donatecase.admin}. */
final class DonateCaseCommand {
    private final DonateCasePlugin plugin;

    DonateCaseCommand(DonateCasePlugin plugin) {
        this.plugin = plugin;
    }

    boolean execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.msg("player-only"));
            return true;
        }
        if (!sender.hasPermission("donatecase.admin")) {
            sender.sendMessage(plugin.msg("no-permission"));
            return true;
        }
        if (args.length == 0) {
            sendUsage(player);
            return true;
        }
        try {
            return switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "create" -> create(player, args);
                case "delete" -> delete(player, args);
                case "add" -> add(player, args);
                case "remove" -> remove(player, args);
                case "list" -> list(player);
                case "info" -> info(player, args);
                case "history" -> history(player, args);
                case "reload" -> {
                    plugin.reloadConfig();
                    plugin.loadSettings();
                    player.sendMessage(plugin.msg("reloaded"));
                    yield true;
                }
                case "help" -> {
                    sendUsage(player);
                    yield true;
                }
                default -> {
                    sendUsage(player);
                    yield true;
                }
            };
        } catch (IllegalArgumentException bad) {
            player.sendMessage("§c[DonateCase] " + bad.getMessage());
            return true;
        }
    }

    private void sendUsage(Player player) {
        player.sendMessage(plugin.msg("usage"));
    }

    private boolean create(Player player, String[] args) {
        if (args.length < 2) {
            sendUsage(player);
            return true;
        }
        String name = CaseData.normalizeName(args[1]);
        if (!CaseData.isValidName(name)) {
            player.sendMessage(plugin.msg("bad-name"));
            return true;
        }
        if (plugin.cases().byName(name) != null) {
            player.sendMessage(plugin.msg("exists", "case", name));
            return true;
        }
        Block target = RayTrace.targetBlock(player, 8);
        if (target == null) {
            player.sendMessage(plugin.msg("no-target"));
            return true;
        }
        CaseData data = new CaseData(name, target.getLevel().getFolderName(),
                target.getFloorX(), target.getFloorY(), target.getFloorZ());
        try {
            plugin.cases().save(data);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("не удалось сохранить кейс: " + e.getMessage());
        }
        player.sendMessage(plugin.msg("created", "case", name, "world", data.world,
                "x", String.valueOf(data.x), "y", String.valueOf(data.y), "z", String.valueOf(data.z)));
        return true;
    }

    private boolean delete(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        if (plugin.cases().byName(name) == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        try {
            plugin.cases().delete(name);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("не удалось удалить файл кейса: " + e.getMessage());
        }
        player.sendMessage(plugin.msg("deleted", "case", name));
        return true;
    }

    private boolean add(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        CaseData data = plugin.cases().byName(name);
        if (data == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        Item hand = player.getItemInHand();
        if (hand == null || "minecraft:air".equals(hand.getId())) {
            player.sendMessage(plugin.msg("no-item"));
            return true;
        }
        int weight = 1;
        if (args.length >= 4) {
            try {
                weight = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("вес должен быть целым числом");
            }
            if (weight < 1) throw new IllegalArgumentException("вес должен быть >= 1");
        }
        Reward reward = new Reward(hand.getId(), hand.getDamage(), Math.max(1, hand.getCount()),
                hand.hasCustomName() ? hand.getCustomName() : "", weight);
        data.rewards.add(reward);
        try {
            plugin.cases().save(data);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("не удалось сохранить кейс: " + e.getMessage());
        }
        player.sendMessage(plugin.msg("reward-added",
                "index", String.valueOf(data.rewards.size()),
                "total", String.valueOf(data.rewards.size()),
                "reward", reward.describe()));
        return true;
    }

    private boolean remove(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        CaseData data = plugin.cases().byName(name);
        if (data == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        if (args.length < 3) {
            player.sendMessage(plugin.msg("bad-index"));
            return true;
        }
        int index;
        try {
            index = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("номер должен быть целым числом");
        }
        if (index < 1 || index > data.rewards.size()) {
            player.sendMessage(plugin.msg("bad-index"));
            return true;
        }
        Reward removed = data.rewards.remove(index - 1);
        try {
            plugin.cases().save(data);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("не удалось сохранить кейс: " + e.getMessage());
        }
        player.sendMessage(plugin.msg("reward-removed",
                "index", String.valueOf(index), "reward", removed.describe()));
        return true;
    }

    private boolean list(Player player) {
        var all = plugin.cases().all();
        if (all.isEmpty()) {
            player.sendMessage(plugin.msg("list-empty"));
            return true;
        }
        for (CaseData data : all) {
            player.sendMessage(plugin.msg("list-entry",
                    "case", data.name, "world", data.world,
                    "x", String.valueOf(data.x), "y", String.valueOf(data.y), "z", String.valueOf(data.z),
                    "count", String.valueOf(data.rewards.size())));
        }
        return true;
    }

    private boolean info(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        CaseData data = plugin.cases().byName(name);
        if (data == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        player.sendMessage(plugin.msg("info-head",
                "case", data.name, "world", data.world,
                "x", String.valueOf(data.x), "y", String.valueOf(data.y), "z", String.valueOf(data.z),
                "count", String.valueOf(data.rewards.size())));
        if (data.rewards.isEmpty()) {
            player.sendMessage(plugin.msg("empty-case"));
            return true;
        }
        long total = 0;
        for (Reward reward : data.rewards) total += reward.effectiveWeight();
        int index = 1;
        for (Reward reward : data.rewards) {
            double chance = reward.effectiveWeight() * 100.0 / total;
            player.sendMessage(plugin.msg("info-entry",
                    "index", String.valueOf(index++),
                    "reward", reward.describe(),
                    "chance", String.format(java.util.Locale.ROOT, "%.1f", chance)));
        }
        return true;
    }

    private boolean history(Player player, String[] args) {
        int n = 10;
        if (args.length >= 2) {
            try {
                n = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("количество должно быть целым числом");
            }
        }
        n = Math.max(1, Math.min(50, n));
        try {
            List<String> lines = plugin.history().tail(n);
            if (lines.isEmpty()) {
                player.sendMessage(plugin.msg("history-empty"));
                return true;
            }
            for (String line : lines) player.sendMessage("§7" + line);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("не удалось прочитать историю: " + e.getMessage());
        }
        return true;
    }

    /** Returns the normalized case name, or {@code null} after sending a message. */
    private String requireName(Player player, String[] args) {
        if (args.length < 2) {
            sendUsage(player);
            return null;
        }
        String name = CaseData.normalizeName(args[1]);
        if (!CaseData.isValidName(name)) {
            player.sendMessage(plugin.msg("bad-name"));
            return null;
        }
        return name;
    }
}
