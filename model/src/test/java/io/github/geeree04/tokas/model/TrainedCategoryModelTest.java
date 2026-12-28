package io.github.geeree04.tokas.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.guess.Categories;
import io.github.geeree04.tokas.engine.guess.CategoryModel;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * That the app answers as the training measured it. How good the answers are is measured there, with
 * phrases that the model did not learn: see training/report.md.
 */
class TrainedCategoryModelTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 10);
    private static final int CLASSES = 7;

    private final TrainedCategoryModel model =
            assertInstanceOf(TrainedCategoryModel.class, TrainedCategoryModel.load());

    @Test
    void javaPythonAndOnnxRuntimeGiveTheSameAnswers() throws Exception {
        try (InputStream file = getClass().getResourceAsStream("categories.onnx");
                OrtEnvironment environment = OrtEnvironment.getEnvironment();
                OrtSession onnx = environment.createSession(file.readAllBytes())) {
            for (String[] row : phrases()) {
                double[] ours = model.chances(row[0]);
                float[] theirs = chances(environment, onnx, row[0]);
                for (int i = 0; i < CLASSES; i++) {
                    assertEquals(theirs[i], ours[i], 0.0001, row[0]);
                    assertEquals(Double.parseDouble(row[2 + i]), ours[i], 0.0002, row[0]);
                }
            }
        }
    }

    private static float[] chances(OrtEnvironment environment, OrtSession onnx, String text)
            throws OrtException {
        long[] shape = {1, Words.BUCKETS};
        FloatBuffer words = FloatBuffer.wrap(Words.features(text));
        try (OnnxTensor input = OnnxTensor.createTensor(environment, words, shape);
                OrtSession.Result result = onnx.run(Map.of("words", input))) {
            return ((float[][]) result.get(0).getValue())[0];
        }
    }

    /** Otherwise the word list alone would stay. */
    @Test
    void itHelpsMoreThanTheWordListAlone() throws IOException {
        int[] alone = rightAndWrong(CategoryModel.NONE);
        int[] together = rightAndWrong(model);
        assertTrue(together[0] >= alone[0] * 2, together[0] + " right, not " + alone[0]);
    }

    @Test
    void javaDecidesLikePython() throws IOException {
        for (String[] row : phrases()) {
            assertEquals(row[1], model.guess(row[0]).map(Enum::name).orElse("NONE"), row[0]);
        }
    }

    /** Pieces of it look like other words, but the word itself was never learned. */
    @Test
    void itAsksWhenItKnowsNoWord() {
        for (String text : List.of("blorfing", "foodelix", "taxonomia", "zzz qqq")) {
            assertEquals(Optional.empty(), model.guess(text), text);
        }
    }

    @Test
    void oneSlipStillCounts() {
        assertEquals(Optional.of(Category.TRANSPORT), model.guess("petrl"));
        assertTrue(Words.oneSlipApart("bread", "bread"));
        assertTrue(Words.oneSlipApart("bread", "breads"));
        assertTrue(Words.oneSlipApart("bread", "brad"));
        assertTrue(Words.oneSlipApart("bread", "broad"));
        assertTrue(Words.oneSlipApart("bread", "braed"));
        assertFalse(Words.oneSlipApart("bread", "beard"));
        assertFalse(Words.oneSlipApart("bread", "brand new"));
        assertFalse(Words.oneSlipApart("bread", "adder"));
    }

    @Test
    void itAsksWhenNobodyCouldKnow() {
        for (String text : List.of("", "  ", "12", "ok", "Ana Example", "Rs 350", "日本語")) {
            assertEquals(Optional.empty(), model.guess(text), text);
        }
    }

    private int[] rightAndWrong(CategoryModel used) throws IOException {
        Categories categories = new Categories(List.of(), used);
        int right = 0;
        int wrong = 0;
        for (String[] row : phrases()) {
            Optional<Category> guess = categories.of(row[0], TODAY);
            if (guess.map(Enum::name).orElse("NONE").equals(row[1])) {
                right++;
            } else if (guess.isPresent()) {
                wrong++;
            }
        }
        return new int[] {right, wrong};
    }

    private static List<String[]> phrases() throws IOException {
        try (BufferedReader file =
                new BufferedReader(
                        new InputStreamReader(
                                TrainedCategoryModelTest.class.getResourceAsStream("expected.csv"),
                                StandardCharsets.UTF_8))) {
            return file.lines().skip(1).map(row -> row.split(",")).collect(Collectors.toList());
        }
    }
}
