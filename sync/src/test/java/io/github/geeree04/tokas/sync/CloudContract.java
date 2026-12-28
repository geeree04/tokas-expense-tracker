package io.github.geeree04.tokas.sync;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.store.InMemoryStore;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** What the stand-in and the real way to Google Drive both have to do. */
abstract class CloudContract {

    abstract Cloud cloud();

    @Test
    void itStartsEmpty() {
        assertEquals(List.of(), cloud().list());
    }

    @Test
    void whatIsWrittenComesBack() {
        byte[] first = new byte[256];
        for (int i = 0; i < first.length; i++) {
            first[i] = (byte) i;
        }
        cloud().create("device-a", first);
        cloud().create("device-b", new byte[0]);
        List<Cloud.CloudFile> files = cloud().list();
        assertEquals(
                List.of("device-a", "device-b"),
                files.stream().map(Cloud.CloudFile::name).sorted().collect(Collectors.toList()));
        String id =
                files.stream()
                        .filter(file -> file.name().equals("device-a"))
                        .findFirst()
                        .orElseThrow()
                        .id();
        assertArrayEquals(first, cloud().read(id));

        byte[] second = "é 🍜\r\n--".getBytes(StandardCharsets.UTF_8);
        cloud().replace(id, second);
        assertArrayEquals(second, cloud().read(id));
        assertEquals(files, cloud().list());
    }

    @Test
    void twoDevicesEndUpTheSame() {
        try (InMemoryStore phone = new InMemoryStore();
                InMemoryStore laptop = new InMemoryStore()) {
            Sync phoneSync = new Sync(phone, cloud(), UUID.randomUUID());
            Sync laptopSync = new Sync(laptop, cloud(), UUID.randomUUID());
            phone.save(expense(40));
            laptop.save(expense(60));
            phoneSync.run();
            laptopSync.run();
            phoneSync.run();
            assertEquals(2, phone.all().size());
            assertEquals(phone.snapshot(), laptop.snapshot());
        }
    }

    static Entry expense(long rupees) {
        return Entry.expense(
                Money.rupees(rupees), LocalDate.of(2027, 2, 1), Category.FOOD, PaidWith.CASH,
                "Lunch", Instant.parse("2027-02-01T08:00:00Z"));
    }
}
