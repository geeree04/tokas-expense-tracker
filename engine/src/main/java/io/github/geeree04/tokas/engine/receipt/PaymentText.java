package io.github.geeree04.tokas.engine.receipt;

import io.github.geeree04.tokas.engine.inbox.Draft;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Text that may show a payment, wherever it comes from. */
public final class PaymentText {

    private PaymentText() {}

    /** Empty when it is neither a Juice confirmation nor a receipt. */
    public static Optional<Draft> read(Collection<TextLine> lines, LocalDate today, Instant now) {
        return JuicePayment.read(lines, today)
                .map(payment -> payment.toDraft(today, now))
                .or(() -> Receipt.read(lines, today).map(receipt -> receipt.toDraft(today, now)));
    }

    /** Text that was shared as text, and so has no places. */
    public static List<TextLine> lines(String text) {
        List<TextLine> lines = new ArrayList<>();
        for (String row : text.split("\\R")) {
            lines.add(new TextLine(row, 0, lines.size() * 10, 8, 0));
        }
        return lines;
    }
}
