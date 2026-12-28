package io.github.geeree04.tokas.engine;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Everything the dashboard shows about one month. This is the only place that does the sums.
 *
 * <p>{@code left = moneyIn - spent - saved}
 *
 * @param saved can be below zero when more was taken out of savings than put in
 * @param left can be below zero when more was spent than came in
 * @param byCategory largest first; categories without expenses are left out
 * @param entries newest day first, and the latest edit first within a day
 */
public record MonthSummary(
        YearMonth month,
        Money moneyIn,
        Money spent,
        Money saved,
        Money left,
        List<CategoryTotal> byCategory,
        List<Entry> entries) {

    public record CategoryTotal(Category category, Money total) {}

    private static final Comparator<Entry> NEWEST_FIRST =
            Comparator.comparing(Entry::day)
                    .thenComparing(Entry::changedAt)
                    .thenComparing(Entry::id)
                    .reversed();

    private static final Comparator<CategoryTotal> LARGEST_FIRST =
            Comparator.comparing(CategoryTotal::total)
                    .reversed()
                    .thenComparing(CategoryTotal::category);

    public MonthSummary {
        byCategory = List.copyOf(byCategory);
        entries = List.copyOf(entries);
    }

    /** Adds up one month. Entries from other months may be in the list and are ignored. */
    public static MonthSummary of(YearMonth month, Collection<Entry> all) {
        List<Entry> entries = new ArrayList<>();
        Map<Category, Money> totals = new EnumMap<>(Category.class);
        Money moneyIn = Money.ZERO;
        Money spent = Money.ZERO;
        Money saved = Money.ZERO;

        for (Entry entry : all) {
            if (!YearMonth.from(entry.day()).equals(month)) {
                continue;
            }
            entries.add(entry);
            switch (entry.kind()) {
                case INCOME -> moneyIn = moneyIn.plus(entry.amount());
                case TO_SAVINGS -> saved = saved.plus(entry.amount());
                case FROM_SAVINGS -> saved = saved.minus(entry.amount());
                case TO_CASH -> {}
                case EXPENSE -> {
                    spent = spent.plus(entry.amount());
                    totals.merge(entry.category(), entry.amount(), Money::plus);
                }
            }
        }

        entries.sort(NEWEST_FIRST);
        List<CategoryTotal> byCategory = new ArrayList<>();
        totals.forEach((category, total) -> byCategory.add(new CategoryTotal(category, total)));
        byCategory.sort(LARGEST_FIRST);

        Money left = moneyIn.minus(spent).minus(saved);
        return new MonthSummary(month, moneyIn, spent, saved, left, byCategory, entries);
    }

    /** What was not spent, whether it was put into savings or not. Can be below zero. */
    public Money kept() {
        return moneyIn.minus(spent);
    }

    /** What was spent on one category; zero when there is nothing. */
    public Money spentOn(Category category) {
        return byCategory.stream()
                .filter(each -> each.category() == category)
                .map(CategoryTotal::total)
                .findFirst()
                .orElse(Money.ZERO);
    }

    /** Days until the month ends, today included. Empty when today is in another month. */
    public OptionalInt daysToGo(LocalDate today) {
        if (!YearMonth.from(today).equals(month)) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(month.lengthOfMonth() - today.getDayOfMonth() + 1);
    }

    /**
     * What can be spent each day until the month ends, rounded down to whole rupees. It is zero
     * when nothing is left, and also when today is in another month.
     */
    public Money leftPerDay(LocalDate today) {
        OptionalInt days = daysToGo(today);
        if (days.isEmpty() || left.isNegative()) {
            return Money.ZERO;
        }
        return Money.rupees(left.wholeRupees() / days.getAsInt());
    }
}
