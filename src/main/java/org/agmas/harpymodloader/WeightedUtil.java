// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader;
import java.util.*;
import java.util.function.Predicate;
public class WeightedUtil<T> {
    protected final Map<T, Float> weights;
    protected final List<T> keys;
    protected List<Float> cumulativeWeights;
    protected float totalWeight;
    protected final Random random;
    public Map<T, Float> getWeights() {
        return weights;
    };
    public WeightedUtil(Map<T, Float> weights) {
        if (weights == null) { throw new IllegalArgumentException("Weights map cannot be null"); }
        this.weights = new LinkedHashMap<>(weights);
        this.keys = new ArrayList<>(this.weights.keySet());
        this.random = new Random();
        validateAndCleanWeights();
        calculateCumulativeWeights();
    }
    public WeightedUtil(Map<T, Float> weights, Random random) {
        this(weights);
        if (random != null) { this.random.setSeed(random.nextLong()); }
    }
    private void validateAndCleanWeights() {
        Iterator<Map.Entry<T, Float>> iterator = weights.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<T, Float> entry = iterator.next();
            if (entry.getValue() == null || entry.getValue() <= 0) {
                iterator.remove();
                System.err.println("Warning: Removed invalid weight for key: " + entry.getKey());
            }
        }
        keys.clear();
        keys.addAll(weights.keySet());
    }
    private void calculateCumulativeWeights() {
        totalWeight = 0f;
        cumulativeWeights = new ArrayList<>(keys.size());
        for (T key : keys) {
            Float weight = weights.get(key);
            if (weight != null && weight > 0) {
                totalWeight += weight;
                cumulativeWeights.add(totalWeight);
            }
        }
    }
    public void merge(WeightedUtil<T> other) {
        if (other == null)
            return;
        other.weights.forEach((key, value) -> this.weights.merge(key, value, Float::sum));
        keys.clear();
        keys.addAll(weights.keySet());
        calculateCumulativeWeights();
    }
    public void removeKey(T key) {
        if (weights.remove(key) != null) {
            keys.remove(key);
            calculateCumulativeWeights();
        }
    }
    public float getProbability(T key) {
        Float weight = weights.get(key);
        if (weight == null || weight <= 0 || totalWeight <= 0) { return 0f; }
        return weight / totalWeight;
    }
    public T selectRandomKeyBasedOnWeights() {
        if (weights.isEmpty() || totalWeight <= 0) { return null; }
        float value = random.nextFloat() * totalWeight;
        int index = binarySearch(value);
        if (index >= 0 && index < keys.size()) { return keys.get(index); }
        return linearSearchFallback(value);
    }
    private int binarySearch(float value) {
        int low = 0;
        int high = cumulativeWeights.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            float midValue = cumulativeWeights.get(mid);
            if (midValue < value) {
                low = mid + 1;
            } else if (midValue > value) {
                if (mid == 0 || cumulativeWeights.get(mid - 1) < value) { return mid; }
                high = mid - 1;
            } else { return mid; }
        }
        return -1;
    }
    private T linearSearchFallback(float value) {
        for (int i = 0; i < cumulativeWeights.size(); i++) {
            if (value <= cumulativeWeights.get(i)) { return keys.get(i); }
        }
        return keys.isEmpty() ? null : keys.get(keys.size() - 1);
    }
    public T selectRandomKeyBasedOnWeightsAndRemoved() {
        T selected = selectRandomKeyBasedOnWeights();
        if (selected != null) { removeKey(selected); }
        return selected;
    }
    public void increaseWeightsByRarity(int rarity) {
        if (rarity <= 0)
            return;
        for (Map.Entry<T, Float> entry : weights.entrySet()) {
            float currentWeight = entry.getValue();
            float increase = ((float) rarity / 2) / Math.max(currentWeight, 1);
            float newWeight = currentWeight + increase;
            if (newWeight <= 0) { newWeight = 1f; }
            entry.setValue(newWeight);
        }
        calculateCumulativeWeights();
    }
    public void scaleWeights(float multiplier) {
        if (multiplier <= 0) { throw new IllegalArgumentException("Multiplier must be positive"); }
        weights.replaceAll((k, v) -> v * multiplier);
        calculateCumulativeWeights();
    }
    public void normalizeWeights() {
        if (totalWeight <= 0)
            return;
        float scale = 1.0f / totalWeight;
        weights.replaceAll((k, v) -> v * scale);
        calculateCumulativeWeights();
    }
    public T getHighestWeightKey() {
        if (weights.isEmpty())
            return null;
        return weights.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }
    public T getLowestWeightKey() {
        if (weights.isEmpty())
            return null;
        return weights.entrySet().stream().min(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }
    public Map<T, Float> getWeightDistribution() {
        if (totalWeight <= 0)
            return Collections.emptyMap();
        Map<T, Float> distribution = new LinkedHashMap<>();
        weights.forEach((key, weight) -> distribution.put(key, weight / totalWeight));
        return distribution;
    }
    public float getTotalWeight() { return totalWeight; }
    public Set<T> getKeys() { return Collections.unmodifiableSet(weights.keySet()); }
    public WeightedUtil<T> filter(Predicate<T> filter) {
        LinkedHashMap<T, Float> newWeights = new LinkedHashMap<>();
        var sets = weights.entrySet();
        for (var set : sets) {
            if (filter.test(set.getKey())) { newWeights.put(set.getKey(), set.getValue()); }
        }
        return new WeightedUtil<>(newWeights);
    }
    public Float getWeight(T key) { return weights.get(key); }
    public void setWeight(T key, float weight) {
        if (weight <= 0) {
            removeKey(key);
            return;
        }
        if (!weights.containsKey(key)) { keys.add(key); }
        weights.put(key, weight);
        calculateCumulativeWeights();
    }
    public int size() { return weights.size(); }
    public boolean isEmpty() { return weights.isEmpty(); }
    public void clear() {
        weights.clear();
        keys.clear();
        totalWeight = 0;
        cumulativeWeights.clear();
    }
    public WeightedUtil<T> copy() { return new WeightedUtil<>(new LinkedHashMap<>(this.weights)); }
    public List<T> getWeightedSample(int count, boolean withReplacement) {
        if (count <= 0 || isEmpty()) { return Collections.emptyList(); }
        List<T> samples = new ArrayList<>();
        WeightedUtil<T> source = withReplacement ? this : this.copy();
        for (int i = 0; i < count; i++) {
            T sample = source.selectRandomKeyBasedOnWeights();
            if (sample == null)
                break;
            samples.add(sample);
            if (!withReplacement) { source.removeKey(sample); }
        }
        return samples;
    }
    @Override public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("WeightedUtil{\n");
        sb.append("  totalWeight: ").append(totalWeight).append("\n");
        sb.append("  weights: {\n");
        for (Map.Entry<T, Float> entry : weights.entrySet()) {
            float probability = getProbability(entry.getKey());
            sb.append(String.format("    %s: %.4f (%.2f%%)\n", entry.getKey(), entry.getValue(), probability * 100));
        }
        sb.append("  }\n}");
        return sb.toString();
    }
}
