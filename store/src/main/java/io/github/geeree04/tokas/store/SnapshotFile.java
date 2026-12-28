package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A {@link Snapshot} as a file: one line for each thing, with tabs between its parts, and packed
 * with gzip, which also notices damage. The first line has the version, and the last line says
 * that nothing is missing.
 */
public final class SnapshotFile {

    /** Raised whenever an older app could not understand a new file. */
    static final int VERSION = 1;

    private static final String FIRST = "ToKas";
    private static final String LAST = "end";

    private SnapshotFile() {}

    public static byte[] write(Snapshot snapshot) {
        List<String> lines = new ArrayList<>();
        snapshot.entries().values().forEach(entry -> lines.add(line(entry)));
        snapshot.bills().values().forEach(bill -> lines.add(line(bill)));
        snapshot.deletedEntries().forEach((id, at) -> lines.add(line("no-entry", id, millis(at))));
        snapshot.deletedBills().forEach((id, at) -> lines.add(line("no-bill", id, millis(at))));
        snapshot.settings()
                .forEach(
                        (name, setting) ->
                                lines.add(
                                        line(
                                                "setting", name, setting.value(),
                                                millis(setting.changedAt()))));
        snapshot.answers()
                .forEach(
                        (id, answer) ->
                                lines.add(line("answer", id, answer.open(), millis(answer.at()))));
        snapshot.seenBy()
                .forEach(
                        (id, sources) ->
                                sources.forEach(source -> lines.add(line("seen", id, source))));
        // Always in the same order, so that the same content is the same file.
        lines.sort(null);
        lines.add(0, line(FIRST, VERSION));
        lines.add(line(LAST, lines.size() - 1));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /**
     * @throws StoreException {@code TOO_NEW} for a file of a newer app, and {@code FAILED} for one
     *     that is damaged
     */
    public static Snapshot read(byte[] file) {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(file))) {
            // readAllBytes() is missing on phones before Android 13.
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int length = in.read(part); length >= 0; length = in.read(part)) {
                bytes.write(part, 0, length);
            }
            return read(new String(bytes.toByteArray(), StandardCharsets.UTF_8).split("\n"));
        } catch (IOException | IllegalArgumentException | DateTimeException
                | IndexOutOfBoundsException | ArithmeticException e) {
            throw damaged(e);
        }
    }

    private static Snapshot read(String[] lines) {
        String[] first = parts(lines[0]);
        if (!first[0].equals(FIRST)) {
            throw damaged(null);
        }
        if (Integer.parseInt(first[1]) > VERSION) {
            throw new StoreException(
                    StoreException.Reason.TOO_NEW, "Another device has a newer ToKas", null);
        }
        String[] last = parts(lines[lines.length - 1]);
        if (!last[0].equals(LAST) || Integer.parseInt(last[1]) != lines.length - 2) {
            throw damaged(null);
        }
        Map<UUID, Entry> entries = new HashMap<>();
        Map<UUID, Instant> deletedEntries = new HashMap<>();
        Map<UUID, RegularBill> bills = new HashMap<>();
        Map<UUID, Instant> deletedBills = new HashMap<>();
        Map<String, Snapshot.Setting> settings = new HashMap<>();
        Map<UUID, Snapshot.Answer> answers = new HashMap<>();
        Map<UUID, Set<Source>> seenBy = new HashMap<>();
        for (int i = 1; i < lines.length - 1; i++) {
            String[] parts = parts(lines[i]);
            switch (parts[0]) {
                case "entry" -> entries.put(id(parts), entry(parts));
                case "bill" -> bills.put(id(parts), bill(parts));
                case "no-entry" -> deletedEntries.put(id(parts), instant(parts[2]));
                case "no-bill" -> deletedBills.put(id(parts), instant(parts[2]));
                case "setting" ->
                        settings.put(
                                parts[1], new Snapshot.Setting(parts[2], instant(parts[3])));
                case "answer" ->
                        answers.put(
                                id(parts),
                                new Snapshot.Answer(
                                        Boolean.parseBoolean(parts[2]), instant(parts[3])));
                case "seen" ->
                        seenBy.computeIfAbsent(id(parts), id -> EnumSet.noneOf(Source.class))
                                .add(Source.valueOf(parts[2]));
                default -> throw damaged(null);
            }
        }
        return new Snapshot(
                entries, deletedEntries, bills, deletedBills, settings, answers, seenBy);
    }

    private static String line(Entry entry) {
        return line(
                "entry",
                entry.id(),
                entry.kind(),
                entry.amount().cents(),
                entry.day(),
                entry.category() == null ? "" : entry.category(),
                entry.paidWith(),
                entry.note(),
                millis(entry.changedAt()));
    }

    private static Entry entry(String[] parts) {
        return new Entry(
                id(parts),
                EntryKind.valueOf(parts[2]),
                new Money(Long.parseLong(parts[3])),
                LocalDate.parse(parts[4]),
                parts[5].isEmpty() ? null : Category.valueOf(parts[5]),
                PaidWith.valueOf(parts[6]),
                parts[7],
                instant(parts[8]));
    }

    private static String line(RegularBill bill) {
        return line(
                "bill",
                bill.id(),
                bill.name(),
                bill.amount().cents(),
                bill.category(),
                bill.paidWith(),
                bill.dayOfMonth(),
                bill.first(),
                millis(bill.changedAt()));
    }

    private static RegularBill bill(String[] parts) {
        return new RegularBill(
                id(parts),
                parts[2],
                new Money(Long.parseLong(parts[3])),
                Category.valueOf(parts[4]),
                PaidWith.valueOf(parts[5]),
                Integer.parseInt(parts[6]),
                YearMonth.parse(parts[7]),
                instant(parts[8]));
    }

    private static UUID id(String[] parts) {
        return UUID.fromString(parts[1]);
    }

    private static long millis(Instant at) {
        return at.toEpochMilli();
    }

    private static Instant instant(String millis) {
        return Instant.ofEpochMilli(Long.parseLong(millis));
    }

    private static String line(Object... parts) {
        StringBuilder line = new StringBuilder();
        for (Object part : parts) {
            if (line.length() > 0) {
                line.append('\t');
            }
            line.append(
                    part.toString()
                            .replace("\\", "\\\\")
                            .replace("\t", "\\t")
                            .replace("\n", "\\n"));
        }
        return line.toString();
    }

    private static String[] parts(String line) {
        // With a limit below zero, empty parts at the end are kept.
        String[] parts = line.split("\t", -1);
        for (int i = 0; i < parts.length; i++) {
            parts[i] = plain(parts[i]);
        }
        return parts;
    }

    private static String plain(String part) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c == '\\') {
                i++;
                c = part.charAt(i) == 't' ? '\t' : part.charAt(i) == 'n' ? '\n' : '\\';
            }
            text.append(c);
        }
        return text.toString();
    }

    private static StoreException damaged(Exception cause) {
        return new StoreException(
                StoreException.Reason.FAILED, "The file of another device is damaged", cause);
    }
}
