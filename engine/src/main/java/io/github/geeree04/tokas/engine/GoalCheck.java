package io.github.geeree04.tokas.engine;

import java.util.Collection;

/**
 * Compares a month with the goal: an amount to keep, that is, not to spend.
 *
 * <p>{@code room = money in - spent - bills still to come - goal}
 *
 * @param room what can still be spent without missing the goal; below zero when it is missed
 */
public record GoalCheck(State state, Money goal, Money room, Money billsToCome) {

    public enum State {
        /** No money came in yet this month, so there is nothing to compare with. */
        WAITING,
        ON_TRACK,
        /** The goal can still be reached, but less than a tenth of the money in is left for it. */
        CLOSE,
        MISSED
    }

    private static final int CLOSE_SHARE = 10;

    public static GoalCheck of(MonthSummary month, Money goal, Collection<Entry> stillToCome) {
        Money bills =
                stillToCome.stream().map(Entry::amount).reduce(Money.ZERO, Money::plus);
        Money room = month.kept().minus(bills).minus(goal);
        return new GoalCheck(stateOf(month.moneyIn(), room), goal, room, bills);
    }

    private static State stateOf(Money moneyIn, Money room) {
        if (moneyIn.cents() == 0) {
            return State.WAITING;
        }
        if (room.isNegative()) {
            return State.MISSED;
        }
        return room.cents() < moneyIn.cents() / CLOSE_SHARE ? State.CLOSE : State.ON_TRACK;
    }
}
