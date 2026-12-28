package io.github.geeree04.tokas.model;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.guess.CategoryModel;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The model that {@code training/train.py} made. It runs on the phone or computer itself, and
 * nothing is sent anywhere.
 *
 * <p>It multiplies the features of a text with what it has learned about each category. That is so
 * little that it needs no library: ONNX Runtime would make the Android app 150 MB larger for a
 * file of 0.2 MB. The tests run the same model with ONNX Runtime and compare the answers.
 */
public final class TrainedCategoryModel implements CategoryModel {

    /** What the training calls a text that says nothing, such as a transfer. */
    private static final String NONE = "NONE";
    private static final int FEWEST_LETTERS = 3;
    /** In shorter words, one other letter makes another word. */
    private static final int SHORTEST_MISSPELT = 5;

    private final List<String> classes;
    private final float sure;
    private final float[] bias;
    /** For each feature one number per class. */
    private final float[][] weights;
    /** Every word that it learned from. */
    private final Set<String> known = new HashSet<>();

    private TrainedCategoryModel(DataInputStream file) throws IOException {
        classes = List.of(file.readUTF().split(","));
        sure = file.readFloat();
        bias = floats(file);
        weights = new float[Words.BUCKETS][];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = floats(file);
        }
        for (int left = file.readInt(); left > 0; left--) {
            known.add(file.readUTF());
        }
    }

    /** Reads a small file, so not while someone waits. */
    public static CategoryModel load() {
        InputStream file = TrainedCategoryModel.class.getResourceAsStream("categories.bin");
        try (DataInputStream data = new DataInputStream(new BufferedInputStream(file))) {
            return new TrainedCategoryModel(data);
        } catch (IOException e) {
            // It is a part of the app, so without it the app is broken.
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Optional<Category> guess(String text) {
        if (Words.plain(text).length() < FEWEST_LETTERS) {
            return Optional.empty();
        }
        double[] chances = chances(text);
        int best = 0;
        for (int i = 1; i < chances.length; i++) {
            best = chances[i] > chances[best] ? i : best;
        }
        String name = classes.get(best);
        return chances[best] >= sure && !name.equals(NONE) && hasKnownWord(text)
                ? Optional.of(Category.valueOf(name))
                : Optional.empty();
    }

    /**
     * Pieces of words look alike: a drill is not to drink. So one word must be known as a whole, or
     * be only one slip away from a known one. Otherwise the app asks.
     */
    private boolean hasKnownWord(String text) {
        for (String word : Words.plain(text).split(" ")) {
            if (known.contains(word)
                    || word.length() >= SHORTEST_MISSPELT
                            && known.stream().anyMatch(other -> Words.oneSlipApart(word, other))) {
                return true;
            }
        }
        return false;
    }

    /** One for each class; together they are 1. */
    double[] chances(String text) {
        float[] features = Words.features(text);
        double[] scores = new double[bias.length];
        for (int i = 0; i < scores.length; i++) {
            scores[i] = bias[i];
        }
        for (int feature = 0; feature < features.length; feature++) {
            if (features[feature] != 0) {
                for (int i = 0; i < scores.length; i++) {
                    scores[i] += features[feature] * weights[feature][i];
                }
            }
        }
        return softmax(scores);
    }

    /** Turns scores into chances. The largest is taken away first, so that no power overflows. */
    private static double[] softmax(double[] scores) {
        double largest = Double.NEGATIVE_INFINITY;
        for (double score : scores) {
            largest = Math.max(largest, score);
        }
        double[] chances = new double[scores.length];
        double sum = 0;
        for (int i = 0; i < scores.length; i++) {
            chances[i] = Math.exp(scores[i] - largest);
            sum += chances[i];
        }
        for (int i = 0; i < chances.length; i++) {
            chances[i] /= sum;
        }
        return chances;
    }

    private float[] floats(DataInputStream file) throws IOException {
        float[] numbers = new float[classes.size()];
        for (int i = 0; i < numbers.length; i++) {
            numbers[i] = file.readFloat();
        }
        return numbers;
    }
}
