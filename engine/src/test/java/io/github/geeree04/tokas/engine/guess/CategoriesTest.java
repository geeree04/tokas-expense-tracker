package io.github.geeree04.tokas.engine.guess;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CategoriesTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 10);
    private static final Instant NOW = Instant.parse("2027-02-10T05:00:00Z");
    private static final CategoryModel SAYS_OTHER = text -> Optional.of(Category.OTHER);

    @Test
    void theWordListComesBeforeTheModel() {
        Categories categories = new Categories(List.of(), SAYS_OTHER);
        assertEquals(Optional.of(Category.TRANSPORT), categories.of("bus home", TODAY));
        assertEquals(Optional.of(Category.OTHER), categories.of("Corner shop", TODAY));
        assertEquals(
                Optional.empty(),
                new Categories(List.of(), CategoryModel.NONE).of("Corner shop", TODAY));
    }

    @Test
    void oneCorrectionIsEnough() {
        List<Entry> entries =
                List.of(
                        spent("Corner shop", Category.SHOPPING, NOW),
                        spent("Corner Shop 12", Category.FOOD, NOW.plusSeconds(1)),
                        spent("Party bus", Category.GOING_OUT, NOW),
                        spent("", Category.BILLS, NOW));
        Categories categories = new Categories(entries, SAYS_OTHER);
        assertEquals(Optional.of(Category.FOOD), categories.of("CORNER SHOP", TODAY));
        assertEquals(Optional.of(Category.GOING_OUT), categories.of("party bus", TODAY));
        assertEquals(Optional.of(Category.OTHER), categories.of("", TODAY));
    }

    @Test
    void draftsAreFilledIn() {
        Categories learned =
                new Categories(List.of(spent("Party bus", Category.GOING_OUT, NOW)), SAYS_OTHER);
        assertEquals(Category.OTHER, learned.fill(draft(null, "Corner shop")).category());
        assertEquals(Category.FOOD, learned.fill(draft(Category.FOOD, "Corner shop")).category());
        assertEquals(
                Category.GOING_OUT, learned.fill(draft(Category.TRANSPORT, "Party bus")).category());
        // Without words there is nothing to go by.
        assertEquals(null, learned.fill(draft(null, "")).category());
    }

    private static Entry spent(String note, Category category, Instant changed) {
        return Entry.expense(Money.rupees(40), TODAY, category, PaidWith.CASH, note, changed);
    }

    private static Draft draft(Category category, String note) {
        return new Draft(
                Draft.idFor(Source.RECEIPT, note), Source.RECEIPT, EntryKind.EXPENSE,
                Money.rupees(40), TODAY, category, PaidWith.CASH, note, NOW);
    }
}
