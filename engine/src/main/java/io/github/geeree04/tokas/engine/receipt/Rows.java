package io.github.geeree04.tokas.engine.receipt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Puts pieces of text back into rows. On a receipt "TOTAL" is on the left and its amount far on
 * the right, and the phone reads them as two pieces.
 */
final class Rows {

    /** Part of the height of a letter. Pieces that are closer than this are on the same row. */
    private static final double SAME_ROW = 0.6;

    private Rows() {}

    static List<String> of(Collection<TextLine> lines) {
        return pieces(lines).stream()
                .map(
                        row ->
                                row.stream()
                                        .map(line -> line.text().strip())
                                        .collect(Collectors.joining("  ")))
                .collect(Collectors.toList());
    }

    /** The rows from top to bottom, each with its pieces from left to right. */
    static List<List<TextLine>> pieces(Collection<TextLine> lines) {
        double angle = middleAngle(lines);
        List<TextLine> straight =
                lines.stream()
                        .map(line -> turnedBack(line, angle))
                        .sorted(Comparator.comparingDouble(TextLine::y))
                        .collect(Collectors.toList());
        List<List<TextLine>> rows = new ArrayList<>();
        for (TextLine line : straight) {
            List<TextLine> row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
            if (row != null && isOnRow(line, row)) {
                row.add(line);
            } else {
                rows.add(new ArrayList<>(List.of(line)));
            }
        }
        rows.forEach(row -> row.sort(Comparator.comparingDouble(TextLine::x)));
        return rows;
    }

    private static boolean isOnRow(TextLine line, List<TextLine> row) {
        double middle = row.stream().mapToDouble(TextLine::y).average().orElseThrow();
        double height = Math.min(line.height(), row.get(0).height());
        return line.y() - middle < height * SAME_ROW;
    }

    /** The one in the middle, so that a single crooked piece does not turn the whole receipt. */
    private static double middleAngle(Collection<TextLine> lines) {
        List<Double> angles =
                lines.stream().map(TextLine::angle).sorted().collect(Collectors.toList());
        return angles.isEmpty() ? 0 : angles.get(angles.size() / 2);
    }

    private static TextLine turnedBack(TextLine line, double degrees) {
        double angle = Math.toRadians(-degrees);
        double x = line.x() * Math.cos(angle) - line.y() * Math.sin(angle);
        double y = line.x() * Math.sin(angle) + line.y() * Math.cos(angle);
        return new TextLine(line.text(), x, y, line.height(), 0);
    }
}
