package io.github.geeree04.tokas.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.RegularBills;
import io.github.geeree04.tokas.store.InMemoryStore;
import io.github.geeree04.tokas.store.Snapshot;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

/** Runs the contract with the stand-in, and adds what only a stand-in can do: break. */
class SyncTest extends CloudContract {

    private final InMemoryCloud cloud = new InMemoryCloud();

    private static final class Device {
        final InMemoryStore store = new InMemoryStore();
        final Sync sync;

        Device(Cloud cloud) {
            sync = new Sync(store, cloud, UUID.randomUUID());
        }
    }

    @Override
    Cloud cloud() {
        return cloud;
    }

    @Test
    void aNewPhoneGetsEverythingBack() {
        Device old = new Device(cloud);
        for (int i = 1; i <= 500; i++) {
            old.store.save(expense(i));
        }
        old.sync.run();

        Device fresh = new Device(cloud);
        assertTrue(fresh.sync.run());
        assertEquals(old.store.snapshot(), fresh.store.snapshot());
    }

    @Test
    void whatWasDeletedStaysDeleted() {
        Device phone = new Device(cloud);
        Device laptop = new Device(cloud);
        Entry lunch = expense(60);
        phone.store.save(lunch);
        phone.sync.run();
        laptop.sync.run();
        laptop.store.delete(lunch.id(), lunch.changedAt().plusSeconds(60));
        // The file of the phone still has the entry when the laptop reads it.
        laptop.sync.run();
        phone.sync.run();
        laptop.sync.run();
        assertEquals(List.of(), phone.store.all());
        assertEquals(List.of(), laptop.store.all());
    }

    /** Both devices add the rent by themselves. The one that does it later must not undo a change. */
    @Test
    void aBillThatAddsItselfNeverUndoesACorrection() {
        Instant start = Instant.parse("2027-01-20T08:00:00Z");
        RegularBill rent =
                new RegularBill(
                        UUID.randomUUID(), "Rent", Money.rupees(9_000), Category.BILLS,
                        PaidWith.BANK, 5, YearMonth.of(2027, 1), start);
        Device phone = new Device(cloud);
        Device laptop = new Device(cloud);
        phone.store.saveBill(rent);
        phone.sync.run();
        laptop.sync.run();

        LocalDate day = LocalDate.of(2027, 2, 5);
        List<Entry> added = RegularBills.due(phone.store.bills(), Set.of(), day);
        phone.store.saveAll(added);
        Entry january = added.get(0);
        Entry february = added.get(1);
        // Just after midnight in Mauritius, which is still the day before in universal time.
        Instant soon = Instant.parse("2027-02-04T20:01:00Z");
        phone.store.delete(january.id(), soon);
        Entry corrected =
                new Entry(
                        february.id(), EntryKind.EXPENSE, Money.rupees(9_500), day, Category.BILLS,
                        PaidWith.BANK, "Rent", soon);
        phone.store.save(corrected);
        laptop.store.saveAll(RegularBills.due(laptop.store.bills(), Set.of(), day.plusDays(3)));

        laptop.sync.run();
        phone.sync.run();
        laptop.sync.run();
        assertEquals(List.of(corrected), phone.store.all());
        assertEquals(List.of(corrected), laptop.store.all());
    }

    @Test
    void nothingIsWrittenWhenNothingChanged() {
        Device phone = new Device(cloud);
        Device laptop = new Device(cloud);
        phone.store.save(expense(40));
        phone.sync.run();
        laptop.sync.run();
        int writes = cloud.writes;
        assertFalse(phone.sync.run());
        assertFalse(laptop.sync.run());
        assertEquals(writes, cloud.writes);
    }

    /** The connection breaks at a random place, again and again. */
    @Test
    void aBrokenConnectionLosesNothing() {
        for (int seed = 0; seed < 300; seed++) {
            Random random = new Random(seed);
            InMemoryCloud shaky = new InMemoryCloud();
            List<Device> devices =
                    List.of(new Device(shaky), new Device(shaky), new Device(shaky));
            Set<Entry> all = new HashSet<>();
            for (int step = 0; step < 20; step++) {
                Device device = devices.get(random.nextInt(3));
                Entry entry = expense(1 + random.nextInt(900));
                device.store.save(entry);
                all.add(entry);
                shaky.breakAfter(random.nextInt(8));
                try {
                    device.sync.run();
                } catch (SyncException e) {
                    assertEquals(SyncException.Reason.OFFLINE, e.reason());
                }
            }
            shaky.breakAfter(Integer.MAX_VALUE);
            devices.forEach(device -> device.sync.run());
            devices.forEach(device -> device.sync.run());
            for (Device device : devices) {
                assertEquals(all, Set.copyOf(device.store.all()), "" + seed);
            }
        }
    }

    @Test
    void theDamagedFileOfOneDeviceDoesNotStopTheOthers() {
        Device phone = new Device(cloud);
        Device laptop = new Device(cloud);
        phone.store.save(expense(40));
        phone.sync.run();
        cloud.replace(cloud.list().get(0).id(), new byte[] {1, 2, 3});
        laptop.store.save(expense(60));
        laptop.sync.run();
        assertEquals(1, laptop.store.all().size());

        phone.sync.run();
        laptop.sync.run();
        assertEquals(2, laptop.store.all().size());
        assertEquals(phone.store.snapshot(), laptop.store.snapshot());
    }

    @Test
    void theFileOfANewerAppAsksForAnUpdateAndChangesNothing() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write("ToKas\t99\nend\t0".getBytes(StandardCharsets.UTF_8));
        }
        cloud.create("device-" + UUID.randomUUID(), bytes.toByteArray());
        Device phone = new Device(cloud);
        Snapshot before = phone.store.snapshot();
        int writes = cloud.writes;
        SyncException wrong = assertThrows(SyncException.class, phone.sync::run);
        assertEquals(SyncException.Reason.UPDATE_NEEDED, wrong.reason());
        assertEquals(before, phone.store.snapshot());
        assertEquals(writes, cloud.writes);
    }

    /** After a lost answer the file can be there twice. Drive allows that. */
    @Test
    void aFileThatIsThereTwiceDoesNoHarm() {
        Device phone = new Device(cloud);
        phone.store.save(expense(40));
        phone.sync.run();
        Cloud.CloudFile file = cloud.list().get(0);
        cloud.create(file.name(), cloud.read(file.id()));
        phone.store.save(expense(50));
        phone.sync.run();

        Device laptop = new Device(cloud);
        laptop.sync.run();
        assertEquals(2, laptop.store.all().size());
    }
}
