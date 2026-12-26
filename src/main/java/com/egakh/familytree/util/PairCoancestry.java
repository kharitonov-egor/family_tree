package com.egakh.familytree.util;

import com.egakh.familytree.data.AnimalRecord;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * The coancestry of one pair, in a single pass over their ancestors from oldest to youngest. {@link Kinship#coancestry}
 * keeps every pair it meets, which is right for many questions about one herd but reaches millions of pairs for one
 * question about an interbred herd. This keeps only animals that a younger one still names as a parent. Both replace the
 * animal of the later generation, then the higher ID, with its parents, so the results are equal to the last bit.
 */
final class PairCoancestry {
    private static final int NONE = -1;
    private static final int UNSEEN = -2, OPEN = -1;
    private static final int FIRST_SIDE = 1, SECOND_SIDE = 2, BOTH_SIDES = 3;

    private final Map<UUID, AnimalRecord> records;
    private final Map<UUID, Integer> indices = new HashMap<>();
    private final List<UUID> animals = new ArrayList<>();
    private int[] parentA = new int[64], parentB = new int[64], generation = new int[64];
    /** Every ancestor after its own parents. */
    private int[] lineage = new int[64];
    private int count;
    private int[] side, uses;

    private PairCoancestry(Map<UUID, AnimalRecord> records) {
        this.records = records;
    }

    /** Empty when damaged data makes one of the ancestors its own ancestor. */
    static OptionalDouble of(Map<UUID, AnimalRecord> records, UUID first, UUID second) {
        PairCoancestry pair = new PairCoancestry(records);
        int a = pair.index(first), b = pair.index(second);
        if (!pair.collect(a) || !pair.collect(b)) return OptionalDouble.empty();
        return OptionalDouble.of(pair.related(a, b) ? pair.sweep(a, b) : 0);
    }

    private int index(UUID id) {
        Integer known = indices.get(id);
        if (known != null) return known;
        int next = animals.size();
        if (next == generation.length) {
            parentA = Arrays.copyOf(parentA, next * 2);
            parentB = Arrays.copyOf(parentB, next * 2);
            generation = Arrays.copyOf(generation, next * 2);
            lineage = Arrays.copyOf(lineage, next * 2);
        }
        animals.add(id);
        indices.put(id, next);
        generation[next] = UNSEEN;
        return next;
    }

    /** Adds the animal and its ancestors to {@link #lineage}. False when it meets a cycle. */
    private boolean collect(int start) {
        int[] pending = new int[64];
        int size = 0;
        pending[size++] = start;
        while (size > 0) {
            int animal = pending[size - 1];
            if (generation[animal] >= 0) {
                size--;
                continue;
            }
            if (generation[animal] == OPEN) {
                size--;
                int a = parentA[animal], b = parentB[animal];
                generation[animal] = 1 + Math.max(a == NONE ? 0 : generation[a], b == NONE ? 0 : generation[b]);
                lineage[count++] = animal;
                continue;
            }
            AnimalRecord record = records.get(animals.get(animal));
            if (record == null) {
                size--;
                parentA[animal] = parentB[animal] = NONE;
                generation[animal] = 0;
                lineage[count++] = animal;
                continue;
            }
            int a = record.parentA() == null ? NONE : index(record.parentA());
            int b = record.parentB() == null ? NONE : index(record.parentB());
            parentA[animal] = a;
            parentB[animal] = b;
            generation[animal] = OPEN;
            if (a != NONE && generation[a] == OPEN || b != NONE && generation[b] == OPEN) return false;
            if (size + 2 > pending.length) pending = Arrays.copyOf(pending, size * 2);
            if (b != NONE && generation[b] == UNSEEN) pending[size++] = b;
            if (a != NONE && generation[a] == UNSEEN) pending[size++] = a;
        }
        return true;
    }

    /** Marks whose ancestor each animal is, and counts how often it is named as a parent. False when they share none. */
    private boolean related(int first, int second) {
        side = new int[count];
        uses = new int[count];
        side[first] |= FIRST_SIDE;
        side[second] |= SECOND_SIDE;
        uses[first]++;
        uses[second]++;
        boolean shared = false;
        for (int i = count - 1; i >= 0; i--) {
            int animal = lineage[i], a = parentA[animal], b = parentB[animal];
            shared |= side[animal] == BOTH_SIDES;
            if (a != NONE) {
                side[a] |= side[animal];
                uses[a]++;
            }
            if (b != NONE) {
                side[b] |= side[animal];
                uses[b]++;
            }
        }
        return shared;
    }

    private boolean founder(int animal) {
        return parentA[animal] == NONE && parentB[animal] == NONE;
    }

    /** A founder with one child is related to nobody but that child's line, the same as an unknown parent. */
    private void dropLoneFounders() {
        for (int i = 0; i < count; i++) {
            int animal = lineage[i], a = parentA[animal], b = parentB[animal];
            if (a != NONE && uses[a] == 1 && founder(a)) parentA[animal] = NONE;
            if (b != NONE && uses[b] == 1 && founder(b)) parentB[animal] = NONE;
        }
    }

    /**
     * One batch per generation, sorted by ID, so nobody in a batch is another's parent. Founders come in a batch before
     * their first child's, because until then they are related to nobody.
     */
    private List<int[]> batches(int first, int second) {
        List<List<Integer>> generations = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (founder(lineage[i])) continue;
            while (generations.size() <= generation[lineage[i]]) generations.add(new ArrayList<>());
            generations.get(generation[lineage[i]]).add(lineage[i]);
        }
        List<int[]> batches = new ArrayList<>();
        boolean[] placed = new boolean[count];
        for (List<Integer> born : generations) {
            born.sort(Comparator.comparing(animals::get));
            int[] children = new int[born.size()], founders = new int[2 * children.length];
            int found = 0;
            for (int i = 0; i < children.length; i++) {
                int child = children[i] = born.get(i), a = parentA[child], b = parentB[child];
                if (a != NONE && founder(a) && !placed[a]) {
                    placed[a] = true;
                    founders[found++] = a;
                }
                if (b != NONE && founder(b) && !placed[b]) {
                    placed[b] = true;
                    founders[found++] = b;
                }
            }
            if (found > 0) batches.add(Arrays.copyOf(founders, found));
            batches.add(children);
        }
        if (founder(first) && !placed[first]) batches.add(new int[]{first});
        if (founder(second) && !placed[second] && second != first) batches.add(new int[]{second});
        return batches;
    }

    /**
     * Rows are the first animal's ancestors and columns the second's, so a shared ancestor has one of each. A row gets
     * the columns of later batches only when a child needs it, which keeps the work inside one row at a time.
     */
    private double sweep(int first, int second) {
        dropLoneFounders();
        List<int[]> batches = batches(first, second);
        int[] row = new int[count], column = new int[count];
        int rows = assign(batches, row, FIRST_SIDE), columns = assign(batches, column, SECOND_SIDE);
        double[][] values = new double[rows + 1][columns + 1];
        int[] filled = new int[rows + 1];
        List<Columns> added = new ArrayList<>(batches.size());
        for (int[] batch : batches) {
            Columns born = columns(batch, column, columns);
            added.add(born);
            int younger = 0;
            for (int animal : batch) {
                if ((side[animal] & SECOND_SIDE) != 0) younger++;
                if ((side[animal] & FIRST_SIDE) == 0) continue;
                int slot = row[animal], a = slot(row, parentA[animal], rows), b = slot(row, parentB[animal], rows);
                fill(values[a], filled, a, added);
                fill(values[b], filled, b, added);
                average(values[slot], values[a], values[b]);
                born.fill(values[slot], younger);
                if (side[animal] == BOTH_SIDES)
                    values[slot][column[animal]] = (1 + values[a][slot(column, parentB[animal], columns)]) / 2;
                filled[slot] = added.size();
            }
        }
        fill(values[row[first]], filled, row[first], added);
        return values[row[first]][column[second]];
    }

    private static void fill(double[] line, int[] filled, int slot, List<Columns> added) {
        while (filled[slot] < added.size()) added.get(filled[slot]++).fill(line, 0);
    }

    private Columns columns(int[] batch, int[] column, int zero) {
        int[] target = new int[batch.length], left = new int[batch.length], right = new int[batch.length];
        int size = 0;
        for (int animal : batch) {
            if ((side[animal] & SECOND_SIDE) == 0) continue;
            target[size] = column[animal];
            left[size] = slot(column, parentA[animal], zero);
            right[size++] = slot(column, parentB[animal], zero);
        }
        return new Columns(target, left, right, size);
    }

    /** One batch's columns, each the average of its parents' columns. */
    private record Columns(int[] target, int[] left, int[] right, int size) {
        void fill(double[] line, int from) {
            for (int i = from; i < size; i++) line[target[i]] = (line[left[i]] + line[right[i]]) / 2;
        }
    }

    /** An unknown parent reads the slot past the last one, which stays zero. */
    private static int slot(int[] slots, int parent, int zero) {
        return parent == NONE ? zero : slots[parent];
    }

    /** Gives each animal on this side a slot, reusing a parent's once its last child has one. Returns the slot count. */
    private int assign(List<int[]> batches, int[] slots, int wanted) {
        int[] left = uses.clone(), free = new int[count];
        int size = 0, spare = 0;
        for (int[] batch : batches) {
            for (int animal : batch)
                if ((side[animal] & wanted) != 0) slots[animal] = spare > 0 ? free[--spare] : size++;
            for (int animal : batch) {
                int a = parentA[animal], b = parentB[animal];
                if (a != NONE && --left[a] == 0 && (side[a] & wanted) != 0) free[spare++] = slots[a];
                if (b != NONE && --left[b] == 0 && (side[b] & wanted) != 0) free[spare++] = slots[b];
            }
        }
        return size;
    }

    private static void average(double[] target, double[] a, double[] b) {
        for (int i = 0; i < target.length; i++) target[i] = (a[i] + b[i]) / 2;
    }
}
