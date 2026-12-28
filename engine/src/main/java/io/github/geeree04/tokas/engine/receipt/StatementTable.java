package io.github.geeree04.tokas.engine.receipt;

import static io.github.geeree04.tokas.engine.receipt.RowText.words;

import io.github.geeree04.tokas.engine.Money;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the payments in the table of a statement, and checks them against the balances. Every
 * bank has its own table, so this looks for days, amounts and column names, not for places.
 */
final class StatementTable {

    /** Always with cents, so that a cheque number is not an amount. */
    private static final Pattern AMOUNT =
            Pattern.compile(
                    "(\\()?([-+])?(?:rs\\.?|mur)?([-+])?((?:\\d{1,3}(?:,\\d{3})+|\\d{1,9})[.,]\\d{2})"
                            + "(\\))?([-+]|cr|dr)?");

    private static final Pattern DAY_AT_START =
            Pattern.compile(
                    "(?:(?<y1>\\d{4})-(?<m1>\\d{2})-(?<d1>\\d{2})"
                            + "|(?<d2>\\d{1,2})([/.-])(?<m2>\\d{1,2})(?:\\5(?<y2>\\d{4}|\\d{2}))?"
                            + "|(?<d3>\\d{1,2})[ -]?(?<m3>[a-z]{3})[a-z]*\\.?"
                            + "(?:[ ,-]+(?<y3>\\d{4}|\\d{2})|(?<y4>\\d{2}|\\d{4}))?)(?=\\s|$)");
    private static final int OLDEST_STATEMENT = 10;

    private static final Pattern OUT =
            words("debits?", "withdrawals?", "withdrawn", "out", "retraits?");
    private static final Pattern IN =
            words("credits?", "deposits?", "lodgements?", "in", "depots?", "versements?");
    private static final Pattern BALANCE = words("balance", "solde");
    private static final Pattern DAY_COLUMN = words("date");

    private static final Pattern FORWARD =
            words("brought forward", "carried forward", "b/f", "c/f", "bal b/f", "report");
    private static final Pattern OPENING =
            words(
                    "opening balance", "starting balance", "previous balance", "solde initial",
                    "solde precedent", "ancien solde", "solde d'ouverture");
    private static final Pattern CLOSING =
            words(
                    "closing balance", "ending balance", "new balance", "solde final",
                    "nouveau solde", "solde de cloture");
    private static final Pattern TOTAL = words("totals?", "totaux", "sub-?total");

    private static final int MOST_EXTRA_ROWS = 2;
    private static final double NEXT_ROW = 2.5;

    /** One row of the table. A row with only a balance checks the sums up to there. */
    private static final class Row {
        final LocalDate day;
        final boolean hasOwnDay;
        final StringBuilder text = new StringBuilder();
        long amount;
        /** -1 for money out, 1 for money in, and 0 when the row does not say it. */
        int written;
        /** The same, or what the balances say. */
        int sign;
        Long balance;

        Row(LocalDate day, boolean hasOwnDay) {
            this.day = day;
            this.hasOwnDay = hasOwnDay;
        }
    }

    private record Amount(long cents, int sign, double x) {}

    private final LocalDate today;
    private final LocalDate lastDay;
    private final List<Row> rows = new ArrayList<>();
    private Long opening;
    private Long closing;
    private double[] columns;
    private LocalDate newestDay;

    private StatementTable(List<List<TextLine>> pages, LocalDate today) {
        this.today = today;
        List<List<List<TextLine>>> pagesOfRows =
                pages.stream().map(Rows::pieces).collect(Collectors.toList());
        this.lastDay = lastDay(pagesOfRows);
        pagesOfRows.forEach(this::readPage);
    }

    /** Empty when this is not a statement. */
    static Optional<StatementTable> read(List<List<TextLine>> pages, LocalDate today) {
        StatementTable table = new StatementTable(pages, today);
        boolean payments = table.rows.stream().anyMatch(row -> row.amount != 0);
        boolean balances =
                table.opening != null || table.rows.stream().anyMatch(row -> row.balance != null);
        return payments && balances ? Optional.of(table) : Optional.empty();
    }

    /** Oldest first. Empty when the sums do not add up. */
    List<Statement.Movement> movements() {
        List<Row> own = rows.stream().filter(row -> row.hasOwnDay).collect(Collectors.toList());
        // A line under the table can look like a payment without a day. And some banks show the
        // newest payment first.
        for (List<Row> each : List.of(rows, own)) {
            List<Statement.Movement> found = addUp(each);
            if (found.isEmpty()) {
                List<Row> turned = new ArrayList<>(each);
                Collections.reverse(turned);
                found = addUp(turned);
            }
            if (!found.isEmpty()) {
                return found;
            }
        }
        return List.of();
    }

    /**
     * Goes from balance to balance. Every payment has to be between two that fit. Only when there
     * is no opening balance, the first balance has nothing to be compared with.
     */
    private List<Statement.Movement> addUp(List<Row> inOrder) {
        List<Statement.Movement> found = new ArrayList<>();
        List<Row> open = new ArrayList<>();
        Long before = opening;
        int checked = 0;
        List<Row> withEnd = new ArrayList<>(inOrder);
        if (closing != null) {
            Row end = new Row(today, true);
            end.balance = closing;
            withEnd.add(end);
        }
        for (Row row : withEnd) {
            row.sign = row.written;
            if (row.amount != 0) {
                open.add(row);
            }
            if (row.balance == null) {
                continue;
            }
            if (before == null) {
                if (open.stream().anyMatch(each -> each.sign == 0)) {
                    return List.of();
                }
                before = row.balance - sum(open);
            } else if (!findSign(open, row.balance - before)
                    || before + sum(open) != row.balance) {
                return List.of();
            } else if (!open.isEmpty()) {
                checked++;
            }
            for (Row each : open) {
                before += each.sign * each.amount;
                found.add(
                        new Statement.Movement(
                                each.day,
                                new Money(each.sign * each.amount),
                                new Money(before),
                                each.text.toString().strip()));
            }
            open.clear();
        }
        return open.isEmpty() && checked > 0 ? found : List.of();
    }

    /** One payment without a sign is clear from the balances. Two are not. */
    private static boolean findSign(List<Row> open, long change) {
        List<Row> unknown =
                open.stream().filter(row -> row.sign == 0).collect(Collectors.toList());
        if (unknown.isEmpty()) {
            return true;
        }
        long rest = change - sum(open);
        Row row = unknown.get(0);
        if (unknown.size() > 1 || Math.abs(rest) != row.amount) {
            return false;
        }
        row.sign = Long.signum(rest);
        return true;
    }

    private static long sum(List<Row> rows) {
        return rows.stream().mapToLong(row -> row.sign * row.amount).sum();
    }

    private void readPage(List<List<TextLine>> page) {
        Row last = null;
        int extra = 0;
        double y = 0;
        for (List<TextLine> pieces : page) {
            String plain = plain(pieces);
            List<Amount> amounts = new ArrayList<>();
            String text = takeAmounts(pieces, amounts);
            boolean near = pieces.get(0).y() - y <= pieces.get(0).height() * NEXT_ROW;
            y = pieces.get(0).y();
            if (amounts.isEmpty() && isHeader(plain)) {
                columns = columns(pieces);
                last = null;
            } else if (readBalances(plain, amounts)) {
                last = null;
            } else if (amounts.isEmpty()) {
                if (last != null && near && extra < MOST_EXTRA_ROWS) {
                    last.text.append(' ').append(text);
                    extra++;
                } else {
                    last = null;
                }
            } else {
                Optional<Row> row = payment(plain, text, amounts);
                row.ifPresent(rows::add);
                last = row.orElse(null);
                extra = 0;
            }
        }
    }

    private Optional<Row> payment(String plain, String text, List<Amount> amounts) {
        Matcher start = DAY_AT_START.matcher(plain);
        LocalDate day = start.lookingAt() ? day(start) : null;
        if (day == null && (newestDay == null || TOTAL.matcher(plain).find())) {
            return Optional.empty();
        }
        // Some banks write the day only once for several payments.
        Row row = new Row(day != null ? day : newestDay, day != null);
        newestDay = row.day;
        row.text.append(day != null ? withoutDays(text) : text);
        if (columns != null) {
            fromColumns(row, amounts);
        } else {
            fromOrder(row, amounts);
        }
        return Optional.of(row);
    }

    private void fromColumns(Row row, List<Amount> amounts) {
        for (Amount amount : amounts) {
            int column = 0;
            for (int i = 1; i < columns.length; i++) {
                if (Math.abs(columns[i] - amount.x()) < Math.abs(columns[column] - amount.x())) {
                    column = i;
                }
            }
            if (column == 2) {
                row.balance = amount.sign() < 0 ? -amount.cents() : amount.cents();
            } else if (amount.cents() != 0) {
                row.amount = amount.cents();
                // A minus under "Debit" can mean money out or a correction. The balance knows.
                row.written = amount.sign() < 0 ? 0 : column == 0 ? -1 : 1;
            }
        }
    }

    /** Without column names the balance comes last. */
    private void fromOrder(Row row, List<Amount> amounts) {
        int count = amounts.size();
        if (count > 1) {
            Amount balance = amounts.get(count - 1);
            row.balance = balance.sign() < 0 ? -balance.cents() : balance.cents();
        }
        amounts.subList(0, Math.max(1, count - 1)).stream()
                .filter(amount -> amount.cents() != 0)
                .forEach(
                        amount -> {
                            row.amount = amount.cents();
                            row.written = amount.sign();
                        });
    }

    /** Rows that name a balance are not payments. */
    private boolean readBalances(String plain, List<Amount> amounts) {
        Matcher open = OPENING.matcher(plain);
        Matcher close = CLOSING.matcher(plain);
        boolean opens = open.find();
        boolean closes = close.find();
        if (opens || closes) {
            if (opens && closes && amounts.size() == 2) {
                boolean openingFirst = open.start() < close.start();
                opening = signed(amounts.get(openingFirst ? 0 : 1));
                closing = signed(amounts.get(openingFirst ? 1 : 0));
            } else if (opens != closes && !amounts.isEmpty()) {
                long balance = signed(amounts.get(amounts.size() - 1));
                if (closes) {
                    closing = balance;
                } else if (opening == null) {
                    opening = balance;
                }
            }
            return true;
        }
        if (FORWARD.matcher(plain).find() && !amounts.isEmpty()) {
            Row row = new Row(today, true);
            row.balance = signed(amounts.get(amounts.size() - 1));
            rows.add(row);
            return true;
        }
        return false;
    }

    private static long signed(Amount amount) {
        return amount.sign() < 0 ? -amount.cents() : amount.cents();
    }

    private static boolean isHeader(String plain) {
        return OUT.matcher(plain).find()
                && IN.matcher(plain).find()
                && (BALANCE.matcher(plain).find() || DAY_COLUMN.matcher(plain).find());
    }

    /** The places of money out, money in and the balance. */
    private static double[] columns(List<TextLine> pieces) {
        double[] found = {Double.NaN, Double.NaN, Double.NaN};
        for (TextLine piece : pieces) {
            String word = RowText.plain(piece.text());
            int column =
                    OUT.matcher(word).find()
                            ? 0
                            : IN.matcher(word).find() ? 1 : BALANCE.matcher(word).find() ? 2 : -1;
            if (column >= 0) {
                found[column] = piece.x();
            }
        }
        if (Double.isNaN(found[0]) || Double.isNaN(found[1])) {
            return null;
        }
        return Double.isNaN(found[2]) ? new double[] {found[0], found[1]} : found;
    }

    /** Fills the list, and gives back the words that are not amounts. */
    private static String takeAmounts(List<TextLine> pieces, List<Amount> amounts) {
        List<String> rest = new ArrayList<>();
        for (TextLine piece : pieces) {
            String word = RowText.plain(piece.text());
            Matcher matcher = AMOUNT.matcher(word);
            boolean marksLast = word.equals("cr") || word.equals("dr");
            if (matcher.matches()) {
                amounts.add(new Amount(cents(matcher.group(4)), sign(matcher), piece.x()));
            } else if (marksLast && !amounts.isEmpty()) {
                Amount last = amounts.remove(amounts.size() - 1);
                amounts.add(new Amount(last.cents(), word.equals("dr") ? -1 : 1, last.x()));
            } else if (!word.equals("rs") && !word.equals("mur")) {
                rest.add(piece.text().strip());
            }
        }
        return RowText.usualSpaces(String.join(" ", rest));
    }

    private static long cents(String amount) {
        return Long.parseLong(amount.replaceAll("[.,]", ""));
    }

    private static int sign(Matcher amount) {
        String signs =
                (amount.group(1) != null ? "-" : "")
                        + (amount.group(2) != null ? amount.group(2) : "")
                        + (amount.group(3) != null ? amount.group(3) : "")
                        + (amount.group(6) != null ? amount.group(6) : "");
        if (signs.contains("-") || signs.contains("dr")) {
            return -1;
        }
        return signs.contains("+") || signs.contains("cr") ? 1 : 0;
    }

    private static String plain(List<TextLine> pieces) {
        return RowText.plain(
                pieces.stream().map(TextLine::text).collect(Collectors.joining(" ")));
    }

    /** Many statements show two days, of the payment and of the booking. */
    private static String withoutDays(String text) {
        String rest = text;
        for (int i = 0; i < 2; i++) {
            Matcher start = DAY_AT_START.matcher(RowText.plain(rest));
            if (!start.lookingAt()) {
                break;
            }
            rest = rest.substring(Math.min(rest.length(), start.end())).strip();
        }
        return rest;
    }

    private LocalDate day(Matcher found) {
        String year = first(found, "y1", "y2", "y3", "y4");
        String month = first(found, "m1", "m2");
        try {
            int number =
                    month != null
                            ? Integer.parseInt(month)
                            : RowText.MONTHS.indexOf(found.group("m3")) + 1;
            int day = Integer.parseInt(first(found, "d1", "d2", "d3"));
            if (year != null) {
                int full = Integer.parseInt(year) + (year.length() == 2 ? 2000 : 0);
                if (full > today.getYear() - OLDEST_STATEMENT && full <= today.getYear()) {
                    return LocalDate.of(full, number, day);
                }
            }
            // No year, or a number that belongs to the next word.
            LocalDate thisYear = LocalDate.of(lastDay.getYear(), number, day);
            return thisYear.isAfter(lastDay) ? thisYear.minusYears(1) : thisYear;
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static String first(Matcher found, String... names) {
        for (String name : names) {
            if (found.group(name) != null) {
                return found.group(name);
            }
        }
        return null;
    }

    /** The newest day with a year, such as the end of the period. It gives the others a year. */
    private LocalDate lastDay(List<List<List<TextLine>>> pages) {
        return pages.stream()
                .flatMap(List::stream)
                .flatMap(row -> RowText.days(List.of(plain(row))).stream())
                .filter(day -> !day.isAfter(today))
                .filter(day -> day.isAfter(today.minusYears(OLDEST_STATEMENT)))
                .max(LocalDate::compareTo)
                .orElse(today);
    }
}
