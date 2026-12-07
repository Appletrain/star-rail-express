// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.utils.ai;
import java.util.*;
public class SimpleKNN {
    private static class Sample {
        double[] features;
        byte[][] rawMatrix;
        int label;
    }
    private final List<Sample> samples = new ArrayList<>();
    private final int k;
    public SimpleKNN(int k) {
        if (k <= 0) throw new IllegalArgumentException("k must be positive");
        this.k = k;
    }
    public void addSample(double[] features, int label) { addSample(features, null, label); }
    public void addSample(double[] features, byte[][] rawMatrix, int label) {
        Sample s = new Sample();
        s.features = features.clone();
        s.rawMatrix = rawMatrix;
        s.label = label;
        samples.add(s);
    }
    private static class Neighbor {
        double distance;
        int label;
        Neighbor(double distance, int label) {
            this.distance = distance;
            this.label = label;
        }
    }
    private double euclideanDistance(double[] a, double[] b) {
        if (a.length != b.length) { throw new IllegalArgumentException("Feature vectors must have same length"); }
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            double diff = a[i] - b[i];
            sum += diff * diff;
        }
        return Math.sqrt(sum);
    }
    private double shapeAwareDistance(double[] a, double[] b) { return shapeAwareDistance(a, b, 0.05, 0.3, 1.0); }
    public double shapeAwareDistance(double[] a, double[] b, double extraPenalty, double missingPenalty, double colorPenalty) {
        if (a.length != b.length) { throw new IllegalArgumentException("Feature vectors must have same length"); }
        double sum = 0;
        int validCount = 0;
        for (int i = 0; i < a.length; i++) {
            double va = a[i];
            double vb = b[i];
            boolean aIsTransparent = Math.abs(va) < 0.01;
            boolean bIsTransparent = Math.abs(vb) < 0.01;
            if (aIsTransparent && bIsTransparent) { continue; }
            if (aIsTransparent) {
                sum += extraPenalty * vb * vb;
            } else if (bIsTransparent) {
                sum += missingPenalty * va * va;
            } else {
                double diff = va - vb;
                sum += colorPenalty * diff * diff;
                validCount++;
            }
        }
        if (validCount > 0) { return Math.sqrt(sum / validCount); }
        return Math.sqrt(sum);
    }
    private double pureShapeDistance(double[] a, double[] b) {
        if (a.length != b.length) { throw new IllegalArgumentException("Feature vectors must have same length"); }
        double sum = 0;
        int validCount = 0;
        for (int i = 0; i < a.length; i++) {
            double va = a[i];
            double vb = b[i];
            boolean aHasColor = Math.abs(va) > 0.01;
            boolean bHasColor = Math.abs(vb) > 0.01;
            if (aHasColor && bHasColor) {
                validCount++;
            } else if (aHasColor) {
                sum += 1.0;
            } else if (bHasColor) { sum += 1.0; }
        }
        if (validCount > 0) { return sum / (validCount + sum); }
        return sum;
    }
    private double colorHistogramDistance(double[] a, double[] b, int colorLevels) {
        if (a.length != b.length) { throw new IllegalArgumentException("Feature vectors must have same length"); }
        int[] histA = new int[colorLevels];
        int[] histB = new int[colorLevels];
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i]) > 0.01) {
                int bin = Math.min((int) (a[i] * colorLevels), colorLevels - 1);
                histA[bin]++;
            }
            if (Math.abs(b[i]) > 0.01) {
                int bin = Math.min((int) (b[i] * colorLevels), colorLevels - 1);
                histB[bin]++;
            }
        }
        double sum = 0;
        for (int i = 0; i < colorLevels; i++) {
            if (histA[i] + histB[i] > 0) {
                sum += (histA[i] - histB[i]) * (histA[i] - histB[i]) / (double) (histA[i] + histB[i]);
            }
        }
        return sum;
    }
    private double colorCountDistance(double[] a, double[] b) {
        if (a.length != b.length) { throw new IllegalArgumentException("Feature vectors must have same length"); }
        Map<Integer, Integer> countA = new HashMap<>();
        Map<Integer, Integer> countB = new HashMap<>();
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i]) > 0.01) {
                int colorIndex = Math.min((int) (a[i] * 16), 15);
                countA.put(colorIndex, countA.getOrDefault(colorIndex, 0) + 1);
            }
            if (Math.abs(b[i]) > 0.01) {
                int colorIndex = Math.min((int) (b[i] * 16), 15);
                countB.put(colorIndex, countB.getOrDefault(colorIndex, 0) + 1);
            }
        }
        int maxCountB = countB.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        double totalDiff = 0;
        double totalWeight = 0;
        Set<Integer> allColors = new HashSet<>();
        allColors.addAll(countA.keySet());
        allColors.addAll(countB.keySet());
        for (int color : allColors) {
            int cntA = countA.getOrDefault(color, 0);
            int cntB = countB.getOrDefault(color, 0);
            if (cntB < 3) { continue; }
            double weight = cntB / (double) maxCountB;
            totalWeight += weight;
            int diff = Math.abs(cntA - cntB);
            double colorDiff = diff / (double) Math.max(cntA, cntB);
            if (cntA < cntB && colorDiff > 0.3) {
                double extraPenalty = (colorDiff - 0.3) * 2;
                colorDiff += extraPenalty;
            }
            totalDiff += colorDiff * weight;
        }
        return totalWeight > 0 ? totalDiff / totalWeight : 1.0;
    }
    private double centroidAwareDistance(double[] a, double[] b, int width, int height) {
        if (a.length != b.length || a.length != width * height) { throw new IllegalArgumentException("Invalid dimensions"); }
        double cxA = 0, cyA = 0, weightA = 0;
        double cxB = 0, cyB = 0, weightB = 0;
        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                int idx = i * width + j;
                if (Math.abs(a[idx]) > 0.01) {
                    cxA += j;
                    cyA += i;
                    weightA++;
                }
                if (Math.abs(b[idx]) > 0.01) {
                    cxB += j;
                    cyB += i;
                    weightB++;
                }
            }
        }
        if (weightA > 0) { cxA /= weightA; cyA /= weightA; }
        if (weightB > 0) { cxB /= weightB; cyB /= weightB; }
        double dx = cxA - cxB;
        double dy = cyA - cyB;
        double centroidPenalty = Math.sqrt(dx * dx + dy * dy) * 0.1;
        double countDiff = Math.abs(weightA - weightB) / Math.max(weightA, weightB);
        double countPenalty = countDiff * 0.2;
        return centroidPenalty + countPenalty;
    }
    public int predict(double[] features) { return predictByAlgorithm(features, "euclidean"); }
    public int predictShapeMatch(double[] features) { return predictByAlgorithm(features, "shape"); }
    public int predictPureShape(double[] features) { return predictByAlgorithm(features, "pureShape"); }
    public int predictCentroidAware(double[] features, int width, int height) {
        return predictByAlgorithmWithDims(features, "centroid", width, height);
    }
    public int predictByAlgorithm(double[] features, String algorithm) {
        if (samples.isEmpty()) { throw new IllegalStateException("No training samples added"); }
        PriorityQueue<Neighbor> heap = new PriorityQueue<>(Comparator.comparingDouble(n -> n.distance));
        for (Sample s : samples) {
            double dist = calculateDistance(features, s.features, algorithm);
            heap.offer(new Neighbor(dist, s.label));
        }
        Map<Integer, Integer> labelCount = new HashMap<>();
        for (int i = 0; i < k && !heap.isEmpty(); i++) {
            Neighbor neighbor = heap.poll();
            labelCount.put(neighbor.label, labelCount.getOrDefault(neighbor.label, 0) + 1);
        }
        int bestLabel = -1;
        int bestCount = -1;
        for (Map.Entry<Integer, Integer> entry : labelCount.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                bestLabel = entry.getKey();
            }
        }
        return bestLabel;
    }
    public int getClosestCategory(double[] features) {
        if (samples.isEmpty()) { return -1; }
        double minDistance = Double.MAX_VALUE;
        int closestLabel = -1;
        for (Sample s : samples) {
            double dist = calculateDistance(features, s.features, "euclidean");
            if (dist < minDistance) {
                minDistance = dist;
                closestLabel = s.label;
            }
        }
        return closestLabel;
    }
    public int predictByAlgorithmWithDims(double[] features, String algorithm, int width, int height) {
        if (samples.isEmpty()) { throw new IllegalStateException("No training samples added"); }
        PriorityQueue<Neighbor> heap = new PriorityQueue<>(Comparator.comparingDouble(n -> n.distance));
        for (Sample s : samples) {
            double dist = calculateDistanceWithDims(features, s.features, algorithm, width, height);
            heap.offer(new Neighbor(dist, s.label));
        }
        Map<Integer, Integer> labelCount = new HashMap<>();
        for (int i = 0; i < k && !heap.isEmpty(); i++) {
            Neighbor neighbor = heap.poll();
            labelCount.put(neighbor.label, labelCount.getOrDefault(neighbor.label, 0) + 1);
        }
        int bestLabel = -1;
        int bestCount = -1;
        for (Map.Entry<Integer, Integer> entry : labelCount.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                bestLabel = entry.getKey();
            }
        }
        return bestLabel;
    }
    private double calculateDistance(double[] a, double[] b, String algorithm) {
        switch (algorithm) {
            case "shape": return shapeAwareDistance(a, b);
            case "shapeColor":
                double sd = shapeAwareDistance(a, b);
                double cd = colorCountDistance(a, b);
                return (sd + cd) / 2.0;
            case "pureShape": return pureShapeDistance(a, b);
            case "histogram": return colorHistogramDistance(a, b, 8);
            case "colorCount": return colorCountDistance(a, b);
            default: return euclideanDistance(a, b);
        }
    }
    private double calculateDistanceWithDims(double[] a, double[] b, String algorithm, int width, int height) {
        switch (algorithm) {
            case "centroid": return centroidAwareDistance(a, b, width, height);
            default: return calculateDistance(a, b, algorithm);
        }
    }
    private static final double EXTRA_PIXEL_THRESHOLD = 0.45;
    private static final double MISSING_PIXEL_THRESHOLD = 0.40;
    public boolean validatePixelConstraints(byte[][] input, int label) {
        for (Sample s : samples) {
            if (s.label == label && s.rawMatrix != null) { return validatePixelConstraintsForMatrix(input, s.rawMatrix); }
        }
        return true;
    }
    private boolean validatePixelConstraintsForMatrix(byte[][] input, byte[][] pattern) {
        if (input == null || pattern == null || input.length != pattern.length) { return true; }
        int width = Math.min(input[0].length, pattern[0].length);
        int height = Math.min(input.length, pattern.length);
        int patternTransparentCount = 0;
        int extraColorCount = 0;
        int patternColoredCount = 0;
        int missingColorCount = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int patternColor = pattern[y][x] & 0xFF;
                int inputColor = input[y][x] & 0xFF;
                boolean patternIsTransparent = patternColor == 16;
                boolean inputIsTransparent = inputColor == 16;
                if (patternIsTransparent) {
                    patternTransparentCount++;
                    if (!inputIsTransparent) { extraColorCount++; }
                } else {
                    patternColoredCount++;
                    if (inputIsTransparent) { missingColorCount++; }
                }
            }
        }
        if (patternTransparentCount > 0) {
            double extraRatio = (double) extraColorCount / patternTransparentCount;
            if (extraRatio > EXTRA_PIXEL_THRESHOLD) { return false; }
        }
        if (patternColoredCount > 0) {
            double missingRatio = (double) missingColorCount / patternColoredCount;
            if (missingRatio > MISSING_PIXEL_THRESHOLD) { return false; }
        }
        return true;
    }
    public byte[][] getSampleRawMatrix(int label) {
        for (Sample s : samples) {
            if (s.label == label && s.rawMatrix != null) { return s.rawMatrix; }
        }
        return null;
    }
    public int predictMultiAlgorithm(double[] features) { return predictMultiAlgorithmWithDims(features, 16, 16); }
    public int predictMultiAlgorithmWithDims(double[] features, int width, int height) {
        Map<Integer, Integer> totalVotes = new HashMap<>();
        int result1 = predictByAlgorithm(features, "euclidean");
        if (result1 != -1) { totalVotes.put(result1, totalVotes.getOrDefault(result1, 0) + 6); }
        int result2 = predictByAlgorithm(features, "histogram");
        if (result2 != -1) { totalVotes.put(result2, totalVotes.getOrDefault(result2, 0) + 5); }
        int result6 = predictByAlgorithm(features, "colorCount");
        if (result6 != -1) { totalVotes.put(result6, totalVotes.getOrDefault(result6, 0) + 4); }
        int result3 = predictByAlgorithm(features, "shape");
        if (result3 != -1) { totalVotes.put(result3, totalVotes.getOrDefault(result3, 0) + 3); }
        int result4 = predictByAlgorithm(features, "pureShape");
        if (result4 != -1) { totalVotes.put(result4, totalVotes.getOrDefault(result4, 0) + 2); }
        int result5 = predictByAlgorithmWithDims(features, "centroid", width, height);
        if (result5 != -1) { totalVotes.put(result5, totalVotes.getOrDefault(result5, 0) + 1); }
        int bestLabel = -1;
        int bestCount = 0;
        for (Map.Entry<Integer, Integer> entry : totalVotes.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                bestLabel = entry.getKey();
            }
        }
        return bestLabel;
    }
    public int predictWithThreshold(double[] features, double minMatchRatio) {
        return predictWithThresholdByAlgorithm(features, minMatchRatio, "euclidean");
    }
    public int predictWithThresholdByAlgorithm(double[] features, double minMatchRatio, String algorithm) {
        if (samples.isEmpty()) { throw new IllegalStateException("No training samples added"); }
        if (minMatchRatio <= 0 || minMatchRatio > 1) { throw new IllegalArgumentException("minMatchRatio must be in (0,1]"); }
        PriorityQueue<Neighbor> heap = new PriorityQueue<>(Comparator.comparingDouble(n -> n.distance));
        for (Sample s : samples) {
            double dist = calculateDistance(features, s.features, algorithm);
            heap.offer(new Neighbor(dist, s.label));
        }
        Map<Integer, Integer> labelCount = new HashMap<>();
        for (int i = 0; i < k && !heap.isEmpty(); i++) {
            Neighbor neighbor = heap.poll();
            labelCount.put(neighbor.label, labelCount.getOrDefault(neighbor.label, 0) + 1);
        }
        int maxVotes = 0;
        int bestLabel = -1;
        for (Map.Entry<Integer, Integer> entry : labelCount.entrySet()) {
            if (entry.getValue() > maxVotes) {
                maxVotes = entry.getValue();
                bestLabel = entry.getKey();
            }
        }
        double confidence = (double) maxVotes / k;
        if (confidence >= minMatchRatio) {
            return bestLabel;
        } else { return -1; }
    }
    public int predictWithDistanceLimit(double[] features, double maxDistance) {
        if (samples.isEmpty()) return -1;
        double minDist = Double.MAX_VALUE;
        int bestLabel = -1;
        for (Sample s : samples) {
            double dist = euclideanDistance(features, s.features);
            if (dist < minDist) {
                minDist = dist;
                bestLabel = s.label;
            }
        }
        if (minDist <= maxDistance) {
            return bestLabel;
        } else { return -1; }
    }
    public static double[] matrixToFeature(byte[][] matrix) { return matrixToFeature(matrix, true); }
    public static double[] matrixToFeature(byte[][] matrix, boolean transparentAsZero) {
        if (matrix == null || matrix.length == 0) return new double[0];
        int rows = matrix.length;
        int cols = matrix[0].length;
        final int BACKGROUND_WHITE_ID = 16;
        if (transparentAsZero) {
            double[] feature = new double[rows * cols];
            int idx = 0;
            for (int i = 0; i < rows; i++) {
                for (int j = 0; j < cols; j++) {
                    int val = matrix[i][j] & 0xFF;
                    if (val == BACKGROUND_WHITE_ID) {
                        feature[idx++] = -1.0 / 255.0;
                    } else { feature[idx++] = val / 255.0; }
                }
            }
            return feature;
        } else {
            double[] feature = new double[rows * cols];
            int idx = 0;
            for (int i = 0; i < rows; i++) {
                for (int j = 0; j < cols; j++) {
                    int val = matrix[i][j] & 0xFF;
                    feature[idx++] = val / 255.0;
                }
            }
            return feature;
        }
    }
    public static double[] matrixToFeatureRaw(byte[][] matrix) {
        if (matrix == null || matrix.length == 0) return new double[0];
        int rows = matrix.length;
        int cols = matrix[0].length;
        double[] feature = new double[rows * cols];
        int idx = 0;
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) { feature[idx++] = matrix[i][j] & 0xFF; }
        }
        return feature;
    }
    public static void main(String[] args) {
        SimpleKNN knn = new SimpleKNN(5);
        byte[][] circle = {
            {0,0,0,0,0,0,0,0}, {0,1,1,1,1,1,1,0}, {0,1,2,2,2,2,1,0}, {0,1,2,3,3,2,1,0}, {0,1,2,3,3,2,1,0}, {0,1,2,2,2,2,1,0},
            {0,1,1,1,1,1,1,0}, {0,0,0,0,0,0,0,0}
        };
        knn.addSample(matrixToFeature(circle), 0);
        byte[][] square = {
            {0,0,0,0,0,0,0,0}, {0,3,3,3,3,3,3,0}, {0,3,1,1,1,1,3,0}, {0,3,1,1,1,1,3,0}, {0,3,1,1,1,1,3,0}, {0,3,1,1,1,1,3,0},
            {0,3,3,3,3,3,3,0}, {0,0,0,0,0,0,0,0}
        };
        knn.addSample(matrixToFeature(square), 1);
        byte[][] circle2 = {
            {0,0,0,0,0,0,0,0}, {0,1,1,1,1,1,0,0}, {0,1,2,2,2,1,0,0}, {0,1,2,3,2,1,0,0}, {0,1,2,2,2,1,0,0}, {0,1,1,1,1,1,0,0},
            {0,0,0,0,0,0,0,0}, {0,0,0,0,0,0,0,0}
        };
        knn.addSample(matrixToFeature(circle2), 0);
        byte[][] square2 = {
            {0,0,0,0,0,0,0,0}, {0,2,2,2,2,2,2,0}, {0,2,1,1,1,1,2,0}, {0,2,1,1,1,1,2,0}, {0,2,1,1,1,1,2,0}, {0,2,2,2,2,2,2,0},
            {0,0,0,0,0,0,0,0}, {0,0,0,0,0,0,0,0}
        };
        knn.addSample(matrixToFeature(square2), 1);
        byte[][] unknownCircle = {
            {0,0,0,0,0,0,0,0}, {0,1,1,1,1,1,1,0}, {0,1,2,2,2,2,1,0}, {0,1,2,2,2,2,1,0}, {0,1,2,2,2,2,1,0}, {0,1,2,2,2,2,1,0},
            {0,1,1,1,1,1,1,0}, {0,0,0,0,0,0,0,0}
        };
        double[] feat = matrixToFeature(unknownCircle);
        int normalResult = knn.predict(feat);
        System.out.println("无阈值预测结果: " + normalResult + (normalResult == 0 ? " (圆形)" : " (方形)"));
        int thresholdResult = knn.predictWithThreshold(feat, 0.6);
        if (thresholdResult == -1) {
            System.out.println("带阈值(0.6)预测结果: 无法确定，匹配度不足");
        } else { System.out.println("带阈值(0.6)预测结果: " + thresholdResult + (thresholdResult == 0 ? " (圆形)" : " (方形)")); }
        byte[][] noise = new byte[8][8];
        Random rand = new Random();
        for (int i = 0; i < 8; i++) {
            for (int j = 0; j < 8; j++) { noise[i][j] = (byte) rand.nextInt(256); }
        }
        double[] noiseFeat = matrixToFeature(noise);
        int noiseResult = knn.predictWithThreshold(noiseFeat, 0.6);
        System.out.println("\n随机噪声预测结果: " + (noiseResult == -1 ? "无法识别" : "类别 " + noiseResult));
    }
    public Map<Integer, Integer> getVotesByAlgorithm(double[] features, String algorithm, int width, int height) {
        Map<Integer, Integer> labelCount = new HashMap<>();
        if (samples.isEmpty()) { return labelCount; }
        PriorityQueue<Neighbor> heap = new PriorityQueue<>(Comparator.comparingDouble(n -> n.distance));
        for (Sample s : samples) {
            double dist;
            if (algorithm.equals("centroid")) {
                dist = calculateDistanceWithDims(features, s.features, algorithm, width, height);
            } else { dist = calculateDistance(features, s.features, algorithm); }
            heap.offer(new Neighbor(dist, s.label));
        }
        for (int i = 0; i < k && !heap.isEmpty(); i++) {
            Neighbor neighbor = heap.poll();
            labelCount.put(neighbor.label, labelCount.getOrDefault(neighbor.label, 0) + 1);
        }
        return labelCount;
    }
    public Map<Integer, Integer> getVotesByAlgorithm(double[] features, String algorithm) {
        return getVotesByAlgorithm(features, algorithm, 16, 16);
    }
}
