package io.github.geeree04.tokas.engine;

/** What an entry does to the month. */
public enum EntryKind {
    /** Money that arrived, such as a salary. */
    INCOME,
    /** Money that is gone. */
    EXPENSE,
    /** Money put aside. It is not spent, but it is no longer there to spend. */
    TO_SAVINGS,
    /** Money taken back out of savings, so it can be spent again. */
    FROM_SAVINGS,
    /** Cash from the ATM. It only changes place: it is spent when something is paid with it. */
    TO_CASH
}
