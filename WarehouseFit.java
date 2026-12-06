import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;

public class WarehouseFit {
    private static final String SLOTS = "slot_id\tzone\tvolume_l\tweight_kg";
    private static final String LOTS = "lot_id\tzones\tvolume_l\tweight_kg\tpriority";

    record Lot(String id, Set<String> zones, long volume, long weight, long priority) {}
    static final class Slot {
        final String id;
        final String zone;
        final long volume;
        final long weight;
        long freeVolume;
        long freeWeight;
        Slot(String id, String zone, long volume, long weight) {
            this.id = id; this.zone = zone;
            this.volume = freeVolume = volume;
            this.weight = freeWeight = weight;
        }
        boolean originallyFits(Lot lot) { return volume >= lot.volume() && weight >= lot.weight(); }
        boolean fits(Lot lot) { return freeVolume >= lot.volume() && freeWeight >= lot.weight(); }
        void place(Lot lot) { freeVolume -= lot.volume(); freeWeight -= lot.weight(); }
    }

    static String identifier(String s) {
        if (!s.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,79}")) {
            throw new IllegalArgumentException("invalid identifier: " + s);
        }
        return s;
    }

    static long amount(String s, long minimum, String field) {
        try {
            long n = Long.parseLong(s);
            if (n >= minimum && s.matches("[0-9]+")) return n;
        } catch (NumberFormatException ignored) {}
        throw new IllegalArgumentException(field + " must be an integer >= " + minimum);
    }

    static void readTsv(Path path, String header, int width, BiConsumer<String[],Set<String>> row) throws IOException {
        Set<String> ids = new HashSet<>();
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            if (!header.equals(reader.readLine())) {
                throw new IllegalArgumentException(path + ":1: expected header " + header);
            }
            String s;
            int line = 1;
            while ((s = reader.readLine()) != null) {
                ++line;
                if (s.isEmpty()) continue;
                try {
                    String[] columns = s.split("\t", -1);
                    if (columns.length != width) throw new IllegalArgumentException("expected " + width + " fields");
                    row.accept(columns, ids);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(path + ":" + line + ": " + e.getMessage());
                }
            }
        }
    }

    static String unique(String id, Set<String> ids) {
        identifier(id);
        if (!ids.add(id)) throw new IllegalArgumentException("duplicate identifier: " + id);
        return id;
    }

    static Set<String> zones(String input) {
        Set<String> out = new HashSet<>();
        for (String zone : input.split("\\|", -1)) {
            if (!out.add(identifier(zone))) throw new IllegalArgumentException("duplicate zone: " + zone);
        }
        return out;
    }

    static final Comparator<Slot> BEST = Comparator.comparingLong((Slot s) -> s.freeVolume)
            .thenComparingLong(s -> s.freeWeight).thenComparing(s -> s.id);

    record Candidate(Lot lot, List<Slot> eligible, boolean compatible) {}

    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println("Usage: java WarehouseFit.java SLOTS.tsv LOTS.tsv [--strict]");
            return;
        }
        if (args.length < 2 || args.length > 3 || (args.length == 3 && !args[2].equals("--strict"))) {
            System.err.println("Usage: java WarehouseFit.java SLOTS.tsv LOTS.tsv [--strict]");
            System.exit(2);
        }
        try {
            List<Slot> slots = new ArrayList<>();
            readTsv(Path.of(args[0]), SLOTS, 4, (c, ids) -> slots.add(new Slot(unique(c[0], ids),
                    identifier(c[1]), amount(c[2], 0, "volume_l"), amount(c[3], 0, "weight_kg"))));
            List<Lot> lots = new ArrayList<>();
            readTsv(Path.of(args[1]), LOTS, 5, (c, ids) -> lots.add(new Lot(unique(c[0], ids),
                    zones(c[1]), amount(c[2], 1, "volume_l"), amount(c[3], 1, "weight_kg"),
                    amount(c[4], 0, "priority"))));
            Map<String,List<Slot>> byZone = new HashMap<>();
            for (Slot s : slots) byZone.computeIfAbsent(s.zone, ignored -> new ArrayList<>()).add(s);
            List<Candidate> plan = new ArrayList<>();
            for (Lot l : lots) {
                List<Slot> eligible = new ArrayList<>();
                boolean compatible = false;
                for (String zone : l.zones()) {
                    for (Slot s : byZone.getOrDefault(zone, List.of())) {
                        compatible = true;
                        if (s.originallyFits(l)) eligible.add(s);
                    }
                }
                plan.add(new Candidate(l, eligible, compatible));
            }
            plan.sort(Comparator.comparingLong((Candidate c) -> c.lot().priority()).reversed()
                    .thenComparingInt(c -> c.eligible().size())
                    .thenComparing(Comparator.comparingLong((Candidate c) -> c.lot().volume()).reversed())
                    .thenComparing(Comparator.comparingLong((Candidate c) -> c.lot().weight()).reversed())
                    .thenComparing(c -> c.lot().id()));
            int unplaced = 0;
            System.out.println("lot_id\tslot_id\tstatus\treason\tfree_volume_l\tfree_weight_kg");
            for (Candidate c : plan) {
                Lot l = c.lot();
                Slot s = c.eligible().stream().filter(x -> x.fits(l)).min(BEST).orElse(null);
                if (s != null) {
                    s.place(l);
                    System.out.printf("%s\t%s\tplanned\t\t%d\t%d%n", l.id(), s.id, s.freeVolume, s.freeWeight);
                } else {
                    ++unplaced;
                    String reason = !c.compatible() ? "NO_COMPATIBLE_ZONE" :
                            c.eligible().isEmpty() ? "LOT_EXCEEDS_SLOT" : "NO_REMAINING_CAPACITY";
                    System.out.printf("%s\t\tunplaced\t%s\t\t%n", l.id(), reason);
                }
            }
            System.err.printf(Locale.ROOT, "planned=%d unplaced=%d%n", lots.size() - unplaced, unplaced);
            if (args.length == 3 && unplaced > 0) System.exit(1);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        }
    }
}
