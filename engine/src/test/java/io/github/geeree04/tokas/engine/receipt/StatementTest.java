package io.github.geeree04.tokas.engine.receipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.guess.Categories;
import io.github.geeree04.tokas.engine.guess.CategoryModel;
import io.github.geeree04.tokas.engine.inbox.Draft;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** All statements are made up, and so are the banks, shops and names. */
class StatementTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 10);
    private static final Instant NOW = Instant.parse("2027-02-10T05:00:00Z");

    private static final Categories LIST = new Categories(List.of(), CategoryModel.NONE);

    private static final String USUAL = """
            MADE-UP BANK                      Statement of account
            Ana Example                       Period: 01/01/2027 to 31/01/2027
            Date        Details                              Debit       Credit      Balance
                        Opening balance                                              1,000.00
            04/01/2027  SALARY EXAMPLE LTD                               40,000.00  41,000.00
            05/01/2027  POS PURCHASE CORNER SUPERMARKET   1,285.50                  39,714.50
                        CARD 0000 REF 998877
            05/01/2027  JUICE TRANSFER ANA EXAMPLE          350.00                  39,364.50
            06/01/2027  ATM WITHDRAWAL EXAMPLE ROAD       2,000.00                  37,364.50
            06/01/2027  JUICE BUS TICKET                     40.00                  37,324.50
            06/01/2027  JUICE BUS TICKET                     40.00                  37,284.50
            20/01/2027  TRANSFER TO SAVINGS ACCOUNT       5,000.00                  32,284.50
            31/01/2027  SERVICE CHARGE                       25.00                  32,259.50
                        Total                             8,740.50   40,000.00
                        Closing balance                                             32,259.50
            Interest rate 0.50 for this account
            """;

    @Test
    void everyPaymentIsRead() {
        Statement statement = read(USUAL);
        assertTrue(statement.addsUp());
        assertEquals(
                List.of(
                        "2027-01-04 Rs 40,000", "2027-01-05 -Rs 1,285.50", "2027-01-05 -Rs 350",
                        "2027-01-06 -Rs 2,000", "2027-01-06 -Rs 40", "2027-01-06 -Rs 40",
                        "2027-01-20 -Rs 5,000", "2027-01-31 -Rs 25"),
                brief(statement));
    }

    @Test
    void theTotalsAreThoseOfTheStatement() {
        List<Draft> drafts = read(USUAL).toDrafts(LIST, NOW);
        Money in = Money.ZERO;
        Money out = Money.ZERO;
        for (Draft draft : drafts) {
            boolean income = draft.kind() == EntryKind.INCOME;
            in = income ? in.plus(draft.amount()) : in;
            out = income ? out : out.plus(draft.amount());
        }
        assertEquals("Rs 40,000", in.format());
        assertEquals("Rs 8,740.50", out.format());
    }

    @Test
    void paymentsBecomeDrafts() {
        List<Draft> drafts = read(USUAL).toDrafts(LIST, NOW);
        assertEquals(
                List.of(
                        "INCOME null BANK Salary",
                        "EXPENSE FOOD CARD Corner supermarket",
                        "EXPENSE null JUICE ",
                        "TO_CASH null BANK ",
                        "EXPENSE TRANSPORT JUICE ",
                        "EXPENSE TRANSPORT JUICE ",
                        "TO_SAVINGS null BANK ",
                        "EXPENSE BILLS BANK Bank fees"),
                drafts.stream()
                        .map(
                                each ->
                                        each.kind() + " " + each.category() + " "
                                                + each.paidWith() + " " + each.note())
                        .collect(Collectors.toList()));
        assertFalse(drafts.toString().toLowerCase().contains("ana"));
        assertEquals(Category.BILLS, drafts.get(7).category());
        assertEquals(PaidWith.CARD, drafts.get(1).paidWith());
    }

    @Test
    void readingItTwiceGivesTheSameIds() {
        List<Draft> once = read(USUAL).toDrafts(LIST, NOW);
        assertEquals(once, read(USUAL).toDrafts(LIST, NOW));
        assertEquals(once.size(), once.stream().map(Draft::id).distinct().count());
    }

    /** A statement of half the month shows the same payments again. */
    @Test
    void overlappingStatementsAgree() {
        String later = USUAL.lines()
                .filter(row -> !row.contains("SALARY") && !row.contains("Total"))
                .map(row -> row.contains("Opening") ? row.replace(" 1,000.00", "41,000.00") : row)
                .collect(Collectors.joining("\n"));
        List<Draft> all = read(USUAL).toDrafts(LIST, NOW);
        assertEquals(all.subList(1, all.size()), read(later).toDrafts(LIST, NOW));
    }

    @Test
    void theNewestCanComeFirst() {
        String turned = """
                Date        Details                              Debit       Credit      Balance
                06/01/2027  JUICE BUS TICKET                     40.00                  37,324.50
                06/01/2027  ATM WITHDRAWAL EXAMPLE ROAD       2,000.00                  37,364.50
                05/01/2027  JUICE TRANSFER ANA EXAMPLE          350.00                  39,364.50
                04/01/2027  SALARY EXAMPLE LTD                               40,000.00  39,714.50
                """;
        assertEquals(
                List.of(
                        "2027-01-04 Rs 40,000", "2027-01-05 -Rs 350", "2027-01-06 -Rs 2,000",
                        "2027-01-06 -Rs 40"),
                brief(read(turned)));
    }

    @Test
    void otherTablesAreReadToo() {
        List<String> expected = List.of("2026-12-30 -Rs 350", "2027-01-02 Rs 500", "2027-01-02 -Rs 60");
        // No column names, no year in the rows, and the day written once.
        assertEquals(expected, brief(read("""
                Statement from 28 Dec 2026 to 05 Jan 2027
                Balance brought forward    1,000.00
                30 Dec  Taxi                 350.00    650.00
                02 Jan  Refund               500.00  1,150.00
                        Lunch                 60.00  1,090.00
                """)));
        // Signs, two days in a row, and a balance only once a day.
        assertEquals(expected, brief(read("""
                Ancien solde                                 1000,00
                30/12/26  31/12/26  Taxi            350,00-  650,00
                02/01/27  02/01/27  Remboursement   500,00+
                02/01/27  02/01/27  Dejeuner         60,00-  1090,00
                """)));
        // An account below zero.
        assertEquals(expected, brief(read("""
                Date        Details      Withdrawals   Deposits    Balance
                Opening balance                                   100.00
                2026-12-30  Taxi              350.00              250.00 DR
                2027-01-02  Refund                       500.00   250.00 CR
                2027-01-02  Lunch              60.00              190.00 CR
                """)));
    }

    @Test
    void eachPageHasItsOwnHeader() {
        List<List<TextLine>> pages = List.of(
                words("""
                        Date        Details      Debit      Credit    Balance
                        Opening balance                                100.00
                        05/01/2027  Taxi         50.00                  50.00
                        Carried forward                                 50.00
                        """),
                words("""
                        Date      Details                 Debit      Credit    Balance
                        Brought forward                                          50.00
                        06/01/2027  Lunch                 20.00                  30.00
                        """));
        assertEquals(
                List.of("2027-01-05 -Rs 50", "2027-01-06 -Rs 20"),
                brief(Statement.read(pages, TODAY).orElseThrow()));
    }

    @Test
    void cashThatWasPutInIsNotNewMoney() {
        Statement statement = read("""
                Opening balance          100.00
                05/01/2027  CASH DEPOSIT        500.00   600.00
                06/01/2027  POS CORNER SHOP     100.00   500.00
                """);
        assertEquals(2, statement.movements().size());
        assertEquals(1, statement.toDrafts(LIST, NOW).size());
    }

    @Test
    void whatIsNotAStatementIsLeftAlone() {
        for (String text : List.of(
                "", "Happy birthday", "Corner shop\n28/12/2026\nBread 45.50\nTotal 45.50",
                "MCB Juice\nPayment successful\nAmount: Rs 350.00\nDate: 28/12/2026")) {
            assertEquals(Optional.empty(), Statement.read(List.of(words(text)), TODAY), text);
        }
    }

    /** Whatever is wrong in one place, no wrong payment comes out: all of it is refused. */
    @Test
    void aDamagedStatementIsRefused() {
        List<String> right = brief(read(USUAL));
        List<String> rows = USUAL.lines().collect(Collectors.toList());
        Random random = new Random(1);
        int refused = 0;
        for (int i = 0; i < 3_000; i++) {
            List<String> damaged = new ArrayList<>(rows);
            int row = 4 + random.nextInt(8);
            if (random.nextInt(4) == 0) {
                damaged.remove(row);
            } else {
                damaged.set(row, withOtherDigit(damaged.get(row), random));
            }
            if (damaged.equals(rows)) {
                continue;
            }
            Statement read = read(String.join("\n", damaged));
            assertTrue(!read.addsUp() || brief(read).equals(right), String.join("\n", damaged));
            refused += read.addsUp() ? 0 : 1;
        }
        assertTrue(refused > 2_000, refused + " were refused");
    }

    private static String withOtherDigit(String row, Random random) {
        Matcher amounts = Pattern.compile("\\d(?=[\\d,]*\\.\\d\\d)|(?<=\\.\\d?)\\d").matcher(row);
        List<Integer> places = new ArrayList<>();
        while (amounts.find()) {
            places.add(amounts.start());
        }
        if (places.isEmpty()) {
            return row;
        }
        int place = places.get(random.nextInt(places.size()));
        return row.substring(0, place) + random.nextInt(10) + row.substring(place + 1);
    }

    private static List<String> brief(Statement statement) {
        return statement.movements().stream()
                .map(each -> each.day() + " " + each.change().format())
                .collect(Collectors.toList());
    }

    private static Statement read(String text) {
        return Statement.read(List.of(words(text)), TODAY).orElseThrow();
    }

    /** Every word at the place where it stands in the text. */
    private static List<TextLine> words(String page) {
        List<TextLine> words = new ArrayList<>();
        List<String> rows = page.lines().collect(Collectors.toList());
        for (int row = 0; row < rows.size(); row++) {
            Matcher word = Pattern.compile("\\S+").matcher(rows.get(row));
            while (word.find()) {
                double middle = (word.start() + word.end()) * 3.0;
                words.add(new TextLine(word.group(), middle, row * 12.0, 10, 0));
            }
        }
        return words;
    }
}
