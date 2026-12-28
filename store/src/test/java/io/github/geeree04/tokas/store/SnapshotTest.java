package io.github.geeree04.tokas.store;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import org.junit.Test;

public class SnapshotTest {

    private static final Instant START = Instant.parse("2027-02-01T08:00:00Z");
    private static final LocalDate DAY = LocalDate.of(2027, 2, 1);

    /** With few ids and few times, two devices often change the same thing at the same time. */
    @Test
    public void theOrderOfMergingNeverMatters() {
        Random random = new Random(19);
        for (int i = 0; i < 2_000; i++) {
            Snapshot a = snapshot(random);
            Snapshot b = snapshot(random);
            Snapshot c = snapshot(random);
            assertEquals(a, a.mergedWith(a));
            assertEquals(a, a.mergedWith(Snapshot.EMPTY));
            assertEquals(a.mergedWith(b), b.mergedWith(a));
            assertEquals(a.mergedWith(b).mergedWith(c), a.mergedWith(b.mergedWith(c)));
            assertEquals(a.mergedWith(b), a.mergedWith(b).mergedWith(b));
        }
    }

    /**
     * Three devices are used at random, are often offline, and each clock is wrong by some seconds.
     * Once everybody has seen everybody, they are the same.
     */
    @Test
    public void devicesThatMeetAtRandomEndUpTheSame() {
        for (int seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            List<InMemoryStore> devices =
                    List.of(new InMemoryStore(), new InMemoryStore(), new InMemoryStore());
            for (int step = 0; step < 60; step++) {
                InMemoryStore device = devices.get(random.nextInt(3));
                Instant now = START.plusSeconds(step + random.nextInt(20));
                UUID id = id(random.nextInt(6));
                switch (random.nextInt(6)) {
                    case 0, 1 -> device.save(entry(id, random.nextInt(900) + 1, now));
                    case 2 -> device.delete(id, now);
                    case 3 -> device.saveBill(bill(id, random.nextInt(900) + 1, now));
                    case 4 -> device.deleteBill(id, now);
                    default -> device.takeIn(devices.get(random.nextInt(3)).snapshot());
                }
            }
            Snapshot all = Snapshot.EMPTY;
            for (InMemoryStore device : devices) {
                all = all.mergedWith(device.snapshot());
            }
            for (InMemoryStore device : devices) {
                device.takeIn(all);
                assertEquals("" + seed, all, device.snapshot());
            }
        }
    }

    @Test
    public void aFileBringsEverythingBack() {
        Random random = new Random(7);
        for (int i = 0; i < 300; i++) {
            Snapshot snapshot = snapshot(random);
            byte[] file = SnapshotFile.write(snapshot);
            assertEquals(snapshot, SnapshotFile.read(file));
            assertArrayEquals(file, SnapshotFile.write(SnapshotFile.read(file)));
        }
        assertEquals(Snapshot.EMPTY, SnapshotFile.read(SnapshotFile.write(Snapshot.EMPTY)));
    }

    @Test
    public void aDamagedFileIsRefused() {
        Random random = new Random(5);
        byte[] file = SnapshotFile.write(snapshot(random));
        for (int length = 0; length < file.length; length++) {
            byte[] cut = Arrays.copyOf(file, length);
            assertThrows(StoreException.class, () -> SnapshotFile.read(cut));
        }
        for (int i = 0; i < 2_000; i++) {
            byte[] damaged = file.clone();
            damaged[random.nextInt(file.length)] ^= (byte) (1 + random.nextInt(255));
            Snapshot read;
            try {
                read = SnapshotFile.read(damaged);
            } catch (StoreException e) {
                continue;
            }
            // Only parts of the packing that carry nothing, such as its time, may change.
            assertEquals(SnapshotFile.read(file), read);
        }
        StoreException wrong =
                assertThrows(
                        StoreException.class, () -> SnapshotFile.read(packed("ToKas\t1\nend\t1")));
        assertEquals(StoreException.Reason.FAILED, wrong.reason());
    }

    @Test
    public void aFileOfANewerAppIsNotGuessed() {
        StoreException newer =
                assertThrows(
                        StoreException.class,
                        () -> SnapshotFile.read(packed("ToKas\t2\nsurprise\nend\t1")));
        assertEquals(StoreException.Reason.TOO_NEW, newer.reason());
    }

    private static byte[] packed(String text) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    private static Snapshot snapshot(Random random) {
        Map<UUID, Entry> entries = new HashMap<>();
        Map<UUID, Instant> deletedEntries = new HashMap<>();
        Map<UUID, RegularBill> bills = new HashMap<>();
        Map<UUID, Instant> deletedBills = new HashMap<>();
        Map<String, Snapshot.Setting> settings = new HashMap<>();
        Map<UUID, Snapshot.Answer> answers = new HashMap<>();
        Map<UUID, Set<Source>> seenBy = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            Instant at = START.plusMillis(random.nextInt(3));
            int amount = 1 + random.nextInt(3);
            // An id is there or deleted, never both.
            switch (random.nextInt(3)) {
                case 0 -> entries.put(id(i), entry(id(i), amount, at));
                case 1 -> deletedEntries.put(id(i), at);
                default -> { }
            }
            switch (random.nextInt(3)) {
                case 0 -> bills.put(id(i), bill(id(i), amount, at));
                case 1 -> deletedBills.put(id(i), at);
                default -> { }
            }
            if (random.nextBoolean()) {
                answers.put(id(i), new Snapshot.Answer(random.nextBoolean(), at));
                seenBy.put(
                        id(i), EnumSet.of(Source.values()[random.nextInt(Source.values().length)]));
            }
        }
        if (random.nextBoolean()) {
            String value = random.nextBoolean() ? "" : "800000";
            settings.put(
                    "goal", new Snapshot.Setting(value, START.plusMillis(random.nextInt(3))));
        }
        return new Snapshot(
                entries, deletedEntries, bills, deletedBills, settings, answers, seenBy);
    }

    private static UUID id(int number) {
        return new UUID(0, number);
    }

    private static Entry entry(UUID id, int rupees, Instant at) {
        List<String> notes = List.of("", "Tab\there", "Two\nlines", "C:\\n", "é 🍜");
        return new Entry(
                id, EntryKind.EXPENSE, Money.rupees(rupees), DAY, Category.FOOD, PaidWith.CASH,
                notes.get(rupees % notes.size()), at);
    }

    private static RegularBill bill(UUID id, int rupees, Instant at) {
        return new RegularBill(
                id, "Internet", Money.rupees(rupees), Category.BILLS, PaidWith.BANK, 5,
                YearMonth.of(2027, 1), at);
    }
}
