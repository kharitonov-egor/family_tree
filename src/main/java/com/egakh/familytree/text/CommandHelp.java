package com.egakh.familytree.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The command list {@code /familytree} prints, grouped by task, one chat line per group. Argument names come from the
 * translated {@code familytree.command.usage} line, which keeps each subcommand's English name as its first word.
 */
public final class CommandHelp {
    public record Command(String name, String arguments) {
        /** What clicking the command puts in the chat box: the command, and a space when it takes arguments. */
        public String suggestion() {
            return "/familytree " + name + (arguments.isEmpty() ? "" : " ");
        }
    }

    public record Group(String labelKey, List<Command> commands) {}

    private static final List<Map.Entry<String, List<String>>> GROUPS = List.of(
            Map.entry("familytree.command.help.browse", List.of("menu", "list", "info", "locate")),
            Map.entry("familytree.command.help.records", List.of("scan", "pair", "unpair")),
            Map.entry("familytree.command.help.age", List.of("setage", "setbirth")),
            Map.entry("familytree.command.help.breeding", List.of("breed", "appraise")),
            Map.entry("familytree.command.help.map", List.of("map")),
            Map.entry("familytree.command.help.admin", List.of("prune", "reload", "settings")));

    /** Admin commands that the usage line leaves out, with arguments that are the same in every language. */
    private static final Map<String, String> UNLISTED = Map.of("reload", "", "settings", "[all]");

    /** {@code map on} needs the map and locate nodes. A player without them may still check the map or run {@code map off}. */
    public static final String MAP_ON = "map on";

    private CommandHelp() {}

    /** The groups with at least one command the player may run, holding only those commands. */
    public static List<Group> groups(String usage, Predicate<String> mayRun) {
        Map<String, String> arguments = arguments(usage);
        List<Group> groups = new ArrayList<>();
        for (Map.Entry<String, List<String>> group : GROUPS) {
            List<Command> commands = new ArrayList<>();
            for (String name : group.getValue()) {
                if (!mayRun.test(name)) continue;
                String shown = arguments.getOrDefault(name, UNLISTED.getOrDefault(name, ""));
                if (name.equals("map") && !mayRun.test(MAP_ON)) shown = "[off]";
                commands.add(new Command(name, shown));
            }
            if (!commands.isEmpty()) groups.add(new Group(group.getKey(), List.copyOf(commands)));
        }
        return groups;
    }

    /**
     * Each subcommand's arguments as the usage line spells them, or nothing for a line that doesn't parse. Choices are
     * split by slashes, because Minecraft's font draws a bar much like a lowercase L.
     */
    static Map<String, String> arguments(String usage) {
        Map<String, String> arguments = new HashMap<>();
        if (usage == null) return arguments;
        int open = usage.indexOf('<');
        int close = usage.lastIndexOf('>');
        if (open < 0 || close <= open) return arguments;
        for (String choice : choices(usage.substring(open + 1, close))) {
            if (choice == null) return new HashMap<>();
            int space = choice.indexOf(' ');
            String shown = space < 0 ? "" : choice.substring(space + 1).strip().replace('|', '/');
            arguments.put(space < 0 ? choice : choice.substring(0, space), shown);
        }
        return arguments;
    }

    /** Splits on the bars outside nested brackets. A null entry means the brackets don't balance. */
    static List<String> choices(String inner) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (c == '<' || c == '[') depth++;
            else if (c == '>' || c == ']') depth--;
            else if (c == '|' && depth == 0) {
                parts.add(inner.substring(start, i).strip());
                start = i + 1;
            }
            if (depth < 0) {
                parts.add(null);
                return parts;
            }
        }
        parts.add(depth == 0 ? inner.substring(start).strip() : null);
        return parts;
    }
}
