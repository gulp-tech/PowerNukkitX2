package dev.kubix.donatecase;

import dev.kubix.donatecase.core.CaseData;
import dev.kubix.donatecase.core.Reward;
import org.cloudburstmc.protocol.bedrock.data.command.CommandParamType;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.command.data.CommandParameter;
import org.powernukkitx.item.Item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** All {@code /donatecase} subcommands. Player-only, {@code donatecase.admin}. */
final class DonateCaseCommand {
    private static final String[] ANIMATIONS = {"circle", "fireworks", "hearts", "portal",
            "snow", "roulette", "helix", "fountain", "chests", "none", "default"};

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
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "create" -> create(player, args);
                case "delete" -> delete(player, args);
                case "add" -> addItem(player, args);
                case "addcmd" -> addCommand(player, args);
                case "remove" -> remove(player, args);
                case "list" -> list(player);
                case "info" -> info(player, args);
                case "anim" -> animation(player, args);
                case "hologram" -> hologram(player, args);
                case "history" -> history(player, args);
                case "key" -> key(player, args);
                case "reload" -> {
                    // reloadConfig ПЕРЕЧИТЫВАЕТ config.yml с диска; при ошибке YAML
                    // он бросает исключение — раньше команда умирала молча, ничего
                    // не перечитав. Теперь игрок видит причину, старые настройки остаются.
                    try {
                        plugin.reloadConfig();
                    } catch (Throwable bad) {
                        plugin.getLogger().error("config.yml reload failed: " + bad.getMessage());
                        player.sendMessage("§6[Кейс] §r§cconfig.yml НЕ перечитался: " + bad.getMessage()
                                + " — проверь YAML (повторяющиеся ключи, отступы, кавычки)."
                                + " Старые настройки остались.");
                        yield true;
                    }
                    plugin.loadSettings();
                    int count = plugin.reloadCases();
                    plugin.reloadKeys(); // правки keys.yml тоже подхватываются
                    player.sendMessage(plugin.msg("reloaded") + " §7(DonateCase "
                            + plugin.getDescription().getVersion()
                            + ", кейсов: " + (count < 0 ? "ошибка чтения" : String.valueOf(count))
                            + ", ключи: " + (plugin.keysRequire() ? "требуются" : "бесплатно") + ")");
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

    // -------------------------------------------------------------- editing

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
        plugin.refreshHints();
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
        plugin.hideHologram(name);
        plugin.refreshHints();
        player.sendMessage(plugin.msg("deleted", "case", name));
        return true;
    }

    private boolean addItem(Player player, String[] args) {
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
        int weight = args.length >= 3 ? parseWeight(args[2]) : 1;
        Reward reward = new Reward(hand.getId(), hand.getDamage(), Math.max(1, hand.getCount()),
                hand.hasCustomName() ? hand.getCustomName() : "", weight);
        data.rewards.add(reward);
        save(player, data);
        player.sendMessage(plugin.msg("reward-added",
                "index", String.valueOf(data.rewards.size()),
                "total", String.valueOf(data.rewards.size()),
                "reward", reward.describe()));
        return true;
    }

    private boolean addCommand(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        CaseData data = plugin.cases().byName(name);
        if (data == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        if (args.length < 4) {
            sendUsage(player);
            return true;
        }
        int weight = parseWeight(args[2]);
        String line = String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length)).trim();
        if (line.isEmpty()) throw new IllegalArgumentException("пустая команда");
        Reward reward = Reward.command(line, weight);
        data.rewards.add(reward);
        save(player, data);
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
        save(player, data);
        player.sendMessage(plugin.msg("reward-removed",
                "index", String.valueOf(index), "reward", removed.describe()));
        return true;
    }

    private boolean animation(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        CaseData data = plugin.cases().byName(name);
        if (data == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        if (args.length < 3) {
            player.sendMessage(plugin.msg("anim-invalid", "styles", String.join("|", ANIMATIONS)));
            return true;
        }
        String style = args[2].toLowerCase(Locale.ROOT);
        boolean known = false;
        for (String candidate : ANIMATIONS) known |= candidate.equals(style);
        if (!known) {
            player.sendMessage(plugin.msg("anim-invalid", "styles", String.join("|", ANIMATIONS)));
            return true;
        }
        data.animation = "default".equals(style) ? null : style;
        save(player, data);
        player.sendMessage(plugin.msg(style.equals("default") ? "anim-default" : "anim-set",
                "case", name, "style", "default".equals(style) ? "из настройки" : style));
        return true;
    }

    private boolean hologram(Player player, String[] args) {
        String name = requireName(player, args);
        if (name == null) return true;
        CaseData data = plugin.cases().byName(name);
        if (data == null) {
            player.sendMessage(plugin.msg("not-found", "case", name));
            return true;
        }
        if (args.length < 3) {
            player.sendMessage(plugin.msg("hologram-usage"));
            return true;
        }
        String value = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)).trim();
        if (value.equalsIgnoreCase("off")) {
            data.hologram = "off";
            plugin.hideHologram(name);
            save(player, data);
            player.sendMessage(plugin.msg("hologram-off", "case", name));
            return true;
        }
        if (value.equalsIgnoreCase("default")) {
            data.hologram = null;
            plugin.hideHologram(name);
            save(player, data);
            player.sendMessage(plugin.msg("hologram-default", "case", name));
            return true;
        }
        data.hologram = value;
        plugin.hideHologram(name); // rebuilt with the new text on the next tick
        save(player, data);
        player.sendMessage(plugin.msg("hologram-set", "case", name, "text", value));
        return true;
    }

    // -------------------------------------------------------------- viewing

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
                "case", plugin.caseLabel(data), "world", data.world,
                "x", String.valueOf(data.x), "y", String.valueOf(data.y), "z", String.valueOf(data.z),
                "count", String.valueOf(data.rewards.size())));
        if (data.animation != null) {
            player.sendMessage(plugin.msg("info-anim", "style", data.animation));
        }
        if (data.hologram != null) {
            player.sendMessage(plugin.msg("info-hologram",
                    "text", data.hologram.isEmpty() ? "off" : data.hologram));
        }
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
                    "chance", String.format(Locale.ROOT, "%.1f", chance)));
        }
        return true;
    }

    /**
     * Виртуальные ключи: без аргументов — свои ключи; {@code key give|take <player> <case> <n>}
     * — выдать/снять (запись сразу в keys.yml).
     */
    private boolean key(Player player, String[] args) {
        if (args.length == 1) { // свои ключи
            var all = plugin.keys().all(player.getName());
            if (all.isEmpty()) {
                player.sendMessage(plugin.msg("key-none"));
                return true;
            }
            for (var entry : all.entrySet()) {
                player.sendMessage(plugin.msg("key-own",
                        "case", entry.getKey(),
                        "count", String.valueOf(entry.getValue())));
            }
            return true;
        }
        if (args.length < 2
                || !(args[1].equalsIgnoreCase("give") || args[1].equalsIgnoreCase("take"))) {
            sendUsage(player);
            return true;
        }
        if (args.length < 5) {
            sendUsage(player);
            return true;
        }
        boolean give = args[1].equalsIgnoreCase("give");
        String target = args[2];
        String caseId = CaseData.normalizeName(args[3]);
        if (!CaseData.isValidName(caseId) || plugin.cases().byName(caseId) == null) {
            player.sendMessage(plugin.msg("not-found", "case", caseId));
            return true;
        }
        int count;
        try {
            count = Integer.parseInt(args[4]);
            if (count < 1) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("количество должно быть целым числом >= 1");
        }
        if (give) {
            plugin.keys().add(target, caseId, count);
        } else if (!plugin.keys().take(target, caseId, count)) {
            player.sendMessage(plugin.msg("no-key", "case", caseId));
            return true;
        }
        try {
            plugin.keys().save();
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("keys.yml: " + e.getMessage(), e);
        }
        player.sendMessage(plugin.msg(give ? "key-given" : "key-taken",
                "player", target, "case", caseId, "count", String.valueOf(count)));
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

    // ---------------------------------------------------------------- hints

    /**
     * Rebuilds the Bedrock command overloads so the client shows real
     * suggestions (subcommands, existing case names, animation styles)
     * instead of the generic {@code [args: text]}.
     */
    void refreshHints() {
        Command target = plugin.getServer().getCommandMap().getCommand("donatecase");
        if (target == null) return;
        List<String> names = new ArrayList<>();
        for (CaseData data : plugin.cases().all()) names.add(data.name);
        boolean hasCases = !names.isEmpty();
        String[] caseValues = hasCases ? names.toArray(String[]::new) : new String[0];

        Map<String, CommandParameter[]> overloads = new LinkedHashMap<>();
        overloads.put("create", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "create"),
                CommandParameter.newType("case", false, CommandParamType.ID)});
        overloads.put("manage", new CommandParameter[]{
                CommandParameter.newEnum("action", false, new String[]{"delete", "info"}),
                nameParam(hasCases, caseValues)});
        overloads.put("add", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "add"),
                nameParam(hasCases, caseValues),
                CommandParameter.newType("weight", true, CommandParamType.INT)});
        overloads.put("addcmd", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "addcmd"),
                nameParam(hasCases, caseValues),
                CommandParameter.newType("weight", false, CommandParamType.INT),
                CommandParameter.newType("command", false, CommandParamType.MESSAGE)});
        overloads.put("remove", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "remove"),
                nameParam(hasCases, caseValues),
                CommandParameter.newType("index", false, CommandParamType.INT)});
        overloads.put("anim", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "anim"),
                nameParam(hasCases, caseValues),
                CommandParameter.newEnum("style", false, ANIMATIONS)});
        overloads.put("hologram", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "hologram"),
                nameParam(hasCases, caseValues),
                CommandParameter.newType("text", false, CommandParamType.MESSAGE)});
        overloads.put("history", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "history"),
                CommandParameter.newType("count", true, CommandParamType.INT)});
        overloads.put("key", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "key")});
        overloads.put("keyOp", new CommandParameter[]{
                CommandParameter.newEnum("action", false, "key"),
                CommandParameter.newEnum("op", false, new String[]{"give", "take"}),
                CommandParameter.newType("player", false, CommandParamType.ID),
                nameParam(hasCases, caseValues),
                CommandParameter.newType("count", false, CommandParamType.INT)});
        overloads.put("misc", new CommandParameter[]{
                CommandParameter.newEnum("action", false, new String[]{"list", "reload", "help"})});
        target.setCommandParameters(overloads);
    }

    private static CommandParameter nameParam(boolean hasCases, String[] caseValues) {
        return hasCases
                ? CommandParameter.newEnum("case", true, caseValues)
                : CommandParameter.newType("case", true, CommandParamType.ID);
    }

    // -------------------------------------------------------------- helpers

    private int parseWeight(String raw) {
        int weight;
        try {
            weight = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("вес должен быть целым числом");
        }
        if (weight < 1) throw new IllegalArgumentException("вес должен быть >= 1");
        return weight;
    }

    private void save(Player player, CaseData data) {
        try {
            plugin.cases().save(data);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("не удалось сохранить кейс: " + e.getMessage());
        }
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
