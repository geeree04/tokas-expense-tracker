package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.CashCount;
import io.github.geeree04.tokas.engine.Money;
import java.time.LocalDate;

/** Settings are kept as text, in the database and in the file for other devices. */
final class SettingText {

    private SettingText() {}

    /** An empty text and not a missing one, so that a sync can see when it was taken away. */
    static String of(Money goal) {
        return goal == null ? "" : Long.toString(goal.cents());
    }

    static Money money(String text) {
        return new Money(Long.parseLong(text));
    }

    static String of(CashCount count) {
        return count.amount().cents() + " " + count.day() + " " + count.movedThatDay().cents();
    }

    static CashCount cashCount(String text) {
        String[] parts = text.split(" ");
        return new CashCount(money(parts[0]), LocalDate.parse(parts[1]), money(parts[2]));
    }
}
