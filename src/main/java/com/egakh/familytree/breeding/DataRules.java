package com.egakh.familytree.breeding;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.api.BreedingRuleProvider;
import com.egakh.familytree.api.OffspringVariants;
import com.egakh.familytree.api.StatRule;
import com.egakh.familytree.util.HorseStatUnits.Stat;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Breeding rules read from JSON: data pack files under {@code data/<namespace>/familytree/breeding_rules/}, the
 * plugin's {@code breeding_rules} folder, or the server's copy sent to the client. A file with any problem is
 * skipped whole, so a half-read rule never changes the odds.
 */
public final class DataRules implements BreedingRuleProvider {
    public static final String SOURCE = "familytree:data_pack";
    public static final DataRules EMPTY = new DataRules(List.of());
    public static final List<Stat> STATS = List.of(Stat.SPEED, Stat.JUMP, Stat.HEALTH);
    static final int MAX_CASES = 1024;
    static final int MAX_OUTCOMES = 64;
    static final int MAX_NAME = 256;
    private static final String ANY = "*";
    private static final String PARENTS = "$parents";
    private static final String OTHER = "$other";
    private static final Set<String> FIELDS = Set.of("species", "priority", "variants", "stats", "description");
    private static final Pattern SPECIES = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    record Case(String a, String b, Map<String, Double> offspring) {
        int specificity() {
            return (ANY.equals(a) ? 0 : 1) + (ANY.equals(b) ? 0 : 1);
        }

        boolean matches(String x, String y) {
            return fits(a, x) && fits(b, y) || fits(a, y) && fits(b, x);
        }

        private static boolean fits(String pattern, String variant) {
            return ANY.equals(pattern) || pattern.equals(variant);
        }
    }

    public record Rule(String id, int priority, List<String> species, List<Case> variants, Map<Stat, StatRule> stats, JsonObject json) {}

    private static volatile DataRules server = EMPTY;
    private static volatile DataRules synced;

    private final List<Rule> rules;
    private final Map<String, List<Rule>> bySpecies = new HashMap<>();
    private String syncJson;

    private DataRules(List<Rule> rules) {
        List<Rule> sorted = new ArrayList<>(rules);
        sorted.sort(Comparator.comparingInt(Rule::priority).reversed().thenComparing(Rule::id));
        this.rules = List.copyOf(sorted);
        for (Rule rule : this.rules)
            for (String species : rule.species()) bySpecies.computeIfAbsent(species, key -> new ArrayList<>()).add(rule);
    }

    public static DataRules of(List<Rule> rules) {
        return rules.isEmpty() ? EMPTY : new DataRules(rules);
    }

    /** The client's copy of the connected server's rules, or none when the server sent none. */
    public static DataRules synced() {
        DataRules received = synced;
        return received != null ? received : EMPTY;
    }

    public static void setServer(DataRules rules) {
        server = rules;
    }

    public static DataRules server() {
        return server;
    }

    public static void setSynced(DataRules rules) {
        synced = rules;
    }

    public static void clearSynced() {
        synced = null;
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    public int size() {
        return rules.size();
    }

    @Override
    public OffspringVariants variants(String species, String parentA, String parentB) {
        if (parentA == null || parentB == null || parentA.isBlank() || parentB.isBlank()) return null;
        for (Rule rule : bySpecies.getOrDefault(species, List.of())) {
            Case best = null;
            for (Case candidate : rule.variants())
                if (candidate.matches(parentA, parentB) && (best == null || candidate.specificity() > best.specificity())) best = candidate;
            if (best != null) return resolve(best, parentA, parentB);
        }
        return null;
    }

    @Override
    public StatRule stat(String species, String stat) {
        Stat named = statNamed(stat);
        if (named == null) return null;
        for (Rule rule : bySpecies.getOrDefault(species, List.of())) {
            StatRule found = rule.stats().get(named);
            if (found != null) return found;
        }
        return null;
    }

    public static String statName(Stat stat) {
        return stat.name().toLowerCase(Locale.ROOT);
    }

    static Stat statNamed(String name) {
        for (Stat stat : STATS) if (statName(stat).equals(name)) return stat;
        return null;
    }

    private static OffspringVariants resolve(Case chosen, String a, String b) {
        Map<String, Double> weights = new LinkedHashMap<>();
        double other = 0;
        for (Map.Entry<String, Double> entry : chosen.offspring().entrySet()) {
            switch (entry.getKey()) {
                case PARENTS -> {
                    weights.merge(a, entry.getValue() / 2, Double::sum);
                    weights.merge(b, entry.getValue() / 2, Double::sum);
                }
                case OTHER -> other += entry.getValue();
                default -> weights.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        return new OffspringVariants(weights, other);
    }

    /** The rules the server sends to clients, encoded once because a reload sends them to everyone online. */
    public String toSyncJson() {
        if (syncJson == null) syncJson = encode();
        return syncJson;
    }

    /** Each accepted file's ID and JSON, in a fixed order. */
    private String encode() {
        JsonArray list = new JsonArray();
        for (Rule rule : rules) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", rule.id());
            entry.add("rule", rule.json().deepCopy());
            list.add(entry);
        }
        JsonObject root = new JsonObject();
        root.add("rules", list);
        return root.toString();
    }

    public static DataRules fromSyncJson(String text) {
        List<Rule> rules = new ArrayList<>();
        try {
            for (JsonElement element : JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("rules")) {
                JsonObject entry = element.getAsJsonObject();
                String id = entry.get("id").getAsString();
                try {
                    rules.add(parse(id, entry.get("rule")));
                } catch (IllegalArgumentException problem) {
                    FamilyTreeMod.LOGGER.warn("Ignored the server's breeding rule {}: {}", id, problem.getMessage());
                }
            }
        } catch (RuntimeException malformed) {
            FamilyTreeMod.LOGGER.warn("Ignored the server's breeding rules, which couldn't be read: {}", malformed.getMessage());
            return EMPTY;
        }
        return of(rules);
    }

    /** Reads one rule file. The message of the exception names the field that is wrong. */
    public static Rule parse(String id, JsonElement json) {
        if (json == null || !json.isJsonObject()) throw new IllegalArgumentException("the file must hold one JSON object");
        JsonObject root = json.getAsJsonObject();
        for (String key : root.keySet())
            if (!FIELDS.contains(key)) throw new IllegalArgumentException("unknown field \"" + key + "\"; use species, priority, description, variants, or stats");
        List<String> species = species(root.get("species"));
        int priority = root.has("priority") ? integer(root.get("priority"), "priority") : 0;
        if (root.has("description") && !isString(root.get("description")))
            throw new IllegalArgumentException("description must be text");
        List<Case> variants = root.has("variants") ? variants(root.get("variants")) : List.of();
        Map<Stat, StatRule> stats = root.has("stats") ? stats(root.get("stats")) : Map.of();
        if (variants.isEmpty() && stats.isEmpty()) throw new IllegalArgumentException("the rule has no variants or stats");
        return new Rule(id, priority, species, variants, stats, root.deepCopy());
    }

    private static List<String> species(JsonElement json) {
        if (json == null) throw new IllegalArgumentException("species is missing");
        List<String> names = new ArrayList<>();
        if (isString(json)) names.add(json.getAsString());
        else if (json.isJsonArray() && !json.getAsJsonArray().isEmpty()) {
            for (JsonElement element : json.getAsJsonArray()) {
                if (!isString(element)) throw new IllegalArgumentException("species must list entity IDs as text");
                names.add(element.getAsString());
            }
        } else throw new IllegalArgumentException("species must be an entity ID or a list of them");
        List<String> ids = new ArrayList<>();
        for (String name : names) {
            String id = name.indexOf(':') < 0 ? "minecraft:" + name : name;
            if (!SPECIES.matcher(id).matches()) throw new IllegalArgumentException("\"" + name + "\" is not an entity ID such as minecraft:horse");
            if (!ids.contains(id)) ids.add(id);
        }
        return List.copyOf(ids);
    }

    private static List<Case> variants(JsonElement json) {
        if (!json.isJsonArray()) throw new IllegalArgumentException("variants must be a list");
        JsonArray array = json.getAsJsonArray();
        if (array.size() > MAX_CASES) throw new IllegalArgumentException("variants has more than " + MAX_CASES + " entries");
        List<Case> cases = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            String where = "variants[" + i + "]";
            if (!array.get(i).isJsonObject()) throw new IllegalArgumentException(where + " must be an object");
            JsonObject entry = array.get(i).getAsJsonObject();
            for (String key : entry.keySet())
                if (!key.equals("parents") && !key.equals("offspring"))
                    throw new IllegalArgumentException(where + " has unknown field \"" + key + "\"; use parents and offspring");
            JsonElement parents = entry.get("parents");
            if (parents == null || !parents.isJsonArray() || parents.getAsJsonArray().size() != 2
                    || !isString(parents.getAsJsonArray().get(0)) || !isString(parents.getAsJsonArray().get(1)))
                throw new IllegalArgumentException(where + ".parents must list two variants, or * for any");
            String a = variantName(parents.getAsJsonArray().get(0).getAsString(), where + ".parents");
            String b = variantName(parents.getAsJsonArray().get(1).getAsString(), where + ".parents");
            cases.add(new Case(a, b, offspring(entry.get("offspring"), where + ".offspring")));
        }
        return List.copyOf(cases);
    }

    private static Map<String, Double> offspring(JsonElement json, String where) {
        if (json == null || !json.isJsonObject()) throw new IllegalArgumentException(where + " must be an object of variant weights");
        JsonObject object = json.getAsJsonObject();
        int named = object.size() + (object.has(PARENTS) ? 1 : 0) - (object.has(OTHER) ? 1 : 0);
        if (object.size() == 0 || named > MAX_OUTCOMES)
            throw new IllegalArgumentException(where + " needs at least one entry and can name at most " + MAX_OUTCOMES + " variants, counting $parents as two");
        Map<String, Double> weights = new LinkedHashMap<>();
        double total = 0;
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("$") && !key.equals(PARENTS) && !key.equals(OTHER))
                throw new IllegalArgumentException(where + " has \"" + key + "\"; only $parents and $other start with $");
            if (!key.startsWith("$")) variantName(key, where);
            if (ANY.equals(key)) throw new IllegalArgumentException(where + " can't use * as an outcome");
            double weight = number(entry.getValue(), where + "." + key);
            if (weight < 0) throw new IllegalArgumentException(where + "." + key + " must be 0 or more");
            weights.put(key, weight);
            total += weight;
        }
        if (!(total > 0) || !Double.isFinite(total)) throw new IllegalArgumentException(where + " needs a weight above 0");
        return weights;
    }

    private static Map<Stat, StatRule> stats(JsonElement json) {
        if (!json.isJsonObject()) throw new IllegalArgumentException("stats must be an object");
        Map<Stat, StatRule> stats = new EnumMap<>(Stat.class);
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
            String where = "stats." + entry.getKey();
            Stat stat = statNamed(entry.getKey());
            if (stat == null) throw new IllegalArgumentException(where + " isn't supported; use speed, jump, or health");
            if (!entry.getValue().isJsonObject()) throw new IllegalArgumentException(where + " must be an object");
            JsonObject rule = entry.getValue().getAsJsonObject();
            for (String key : rule.keySet())
                if (!key.equals("type") && !key.equals("min") && !key.equals("max"))
                    throw new IllegalArgumentException(where + " has unknown field \"" + key + "\"; use type, min, and max");
            if (!isString(rule.get("type"))) throw new IllegalArgumentException(where + ".type must be inherit or uniform");
            StatRule.Type type = switch (rule.get("type").getAsString()) {
                case "inherit" -> StatRule.Type.INHERIT;
                case "uniform" -> StatRule.Type.UNIFORM;
                default -> throw new IllegalArgumentException(where + ".type must be inherit or uniform");
            };
            StatRule parsed = new StatRule(type, number(rule.get("min"), where + ".min"), number(rule.get("max"), where + ".max"));
            if (!parsed.valid()) throw new IllegalArgumentException(where + ".min must be 0 or more and below " + where + ".max, "
                    + "and " + where + ".max must be below 8.9e307");
            stats.put(stat, parsed);
        }
        return stats;
    }

    private static String variantName(String name, String where) {
        if (name.isBlank() || name.length() > MAX_NAME) throw new IllegalArgumentException(where + " has an empty or overlong variant");
        return name;
    }

    private static boolean isString(JsonElement json) {
        return json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isString();
    }

    private static double number(JsonElement json, String where) {
        if (json == null || !json.isJsonPrimitive() || !((JsonPrimitive) json).isNumber())
            throw new IllegalArgumentException(where + " must be a number");
        double value = json.getAsDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException(where + " must be a finite number");
        return value;
    }

    private static int integer(JsonElement json, String where) {
        double value = number(json, where);
        if (value != Math.rint(value) || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE)
            throw new IllegalArgumentException(where + " must be a whole number");
        return (int) value;
    }
}
