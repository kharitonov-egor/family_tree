package com.egakh.familytree.text;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class CommandHelpTest {
    private static final Set<String> SUBCOMMANDS = Set.of("menu", "list", "scan", "locate", "pair", "unpair", "breed",
            "setage", "setbirth", "prune", "map", "appraise", "info");

    @Test
    void groupsHoldOnlyTheCommandsAPlayerCanRun() {
        String usage = LangTables.template(LangTables.DEFAULT, "familytree.command.usage");
        Set<String> denied = Set.of("menu", "pair", "unpair", "setage", "setbirth", "prune", "map", "appraise", "reload", "settings");
        List<CommandHelp.Group> groups = CommandHelp.groups(usage, sub -> !denied.contains(sub));
        assertEquals(List.of("familytree.command.help.browse", "familytree.command.help.records", "familytree.command.help.breeding"),
                groups.stream().map(CommandHelp.Group::labelKey).toList());
        assertEquals(List.of(new CommandHelp.Command("list", ""), new CommandHelp.Command("info", "[name]"),
                new CommandHelp.Command("locate", "<name>")), groups.get(0).commands());
        assertEquals(List.of(new CommandHelp.Command("scan", "")), groups.get(1).commands());
    }

    @Test
    void mapOffersOnlyOffWithoutTheLocateNode() {
        String usage = LangTables.template(LangTables.DEFAULT, "familytree.command.usage");
        CommandHelp.Command map = CommandHelp.groups(usage, sub -> !sub.equals("locate") && !sub.equals(CommandHelp.MAP_ON)).stream()
                .filter(group -> group.labelKey().equals("familytree.command.help.map")).findFirst().orElseThrow().commands().get(0);
        assertEquals(new CommandHelp.Command("map", "[off]"), map);
    }

    @Test
    void everyCommandSuggestsItselfWithRoomForItsArguments() {
        String usage = LangTables.template(LangTables.DEFAULT, "familytree.command.usage");
        Map<String, CommandHelp.Command> all = new java.util.HashMap<>();
        for (CommandHelp.Group group : CommandHelp.groups(usage, sub -> true))
            for (CommandHelp.Command command : group.commands()) assertNull(all.put(command.name(), command), command.name());
        assertEquals("/familytree list", all.get("list").suggestion());
        assertEquals("/familytree pair ", all.get("pair").suggestion());
        assertEquals("<parentA> <parentB> <child>", all.get("pair").arguments());
        assertEquals("<deceased/farm/species <id>>", all.get("prune").arguments());
        assertEquals("[on/off]", all.get("map").arguments());
        assertEquals("[all]", all.get("settings").arguments());
        assertEquals("/familytree reload", all.get("reload").suggestion());
        Set<String> expected = new TreeSet<>(SUBCOMMANDS);
        expected.addAll(Set.of("reload", "settings"));
        assertEquals(expected, new TreeSet<>(all.keySet()));
    }

    @Test
    void everyLanguageListsEachSubcommandOnceUnderItsEnglishName() {
        for (String language : LangTables.SHIPPED) {
            String usage = LangTables.template(language, "familytree.command.usage");
            int open = usage.indexOf('<');
            List<String> choices = CommandHelp.choices(usage.substring(open + 1, usage.lastIndexOf('>')));
            Set<String> names = new TreeSet<>();
            for (String choice : choices) {
                assertNotNull(choice, language + ": brackets don't balance");
                names.add(choice.split(" ", 2)[0]);
            }
            assertEquals(new TreeSet<>(SUBCOMMANDS), names, language);
            assertEquals(SUBCOMMANDS.size(), choices.size(), language);
            assertEquals(SUBCOMMANDS, CommandHelp.arguments(usage).keySet(), language);
        }
    }

    @Test
    void anUnexpectedLineStillListsTheCommands() {
        assertTrue(CommandHelp.arguments("/familytree").isEmpty());
        assertTrue(CommandHelp.arguments("/familytree <a|b <c>").isEmpty());
        assertTrue(CommandHelp.arguments(null).isEmpty());
        List<CommandHelp.Group> groups = CommandHelp.groups(null, sub -> sub.equals("locate"));
        assertEquals(List.of(new CommandHelp.Command("locate", "")), groups.get(0).commands());
    }
}
