# Warehouse Slot Fit

Test whether a stock arrival fits the available warehouse slots **before** writing a placement plan. This offline Java CLI assigns whole lots while respecting both volume and weight limits and explains each rejected lot.

## Run the demo

Requires Java 21. No build, dependencies, or network access.

```sh
java WarehouseFit.java examples/slots.tsv examples/lots.tsv
```

The demo preserves the cold slot for a chilled-only lot, fits a flexible lot in an ambient slot, and places a heavy water shipment. It leaves three lots unplaced for three different reasons: no matching zone, too large for any compatible slot, and no capacity left after other placements. The report uses TSV on stdout; counts go to stderr.

```sh
java WarehouseFit.java examples/slots.tsv examples/lots.tsv --strict > plan.tsv
sh tests/cli.sh
```

Exit codes: **0** for a completed plan (including unplaced lots in normal mode); **1** in strict mode if any lot remains unplaced (the full TSV is still written); **2** for invalid input, unreadable files, or bad arguments.

## Inputs and output

Two UTF-8, tab-separated files with exact headers, no quotes or embedded tabs. Empty lines after the header are ignored.

| File | Columns | Rules |
| --- | --- | --- |
| Slots | `slot_id`, `zone`, `volume_l`, `weight_kg` | Unique slot ID, one zone, nonnegative free volume and weight. Enter the capacity still available, not the slot's full rated capacity. |
| Lots | `lot_id`, `zones`, `volume_l`, `weight_kg`, `priority` | Unique lot ID, one or more allowed zones separated by a pipe, positive **total** volume and weight for the whole lot, nonnegative priority (larger goes first). |

IDs and zones are case-sensitive, with up to 80 letters, digits, dots, underscores, or hyphens; the first character must be a letter or digit. All quantities are whole units within Java's signed 64-bit integer range. To represent fractional quantities, scale the slot and lot numbers together.

Each output row names a lot and its assigned slot or an unplaced reason. On a planned row, the reported free volume and weight are the amount left in that slot **after this placement**. No source files are modified.

## Placement rule

Lots are ordered by descending priority, then by the number of originally fitting slots (fewest first), descending volume, descending weight, and identifier. Each lot picks the fitting slot with the least free volume, then the least free weight, then the smallest slot identifier. Both capacities must be sufficient. Input order does not matter.

- `NO_COMPATIBLE_ZONE`: No slot is in a zone the lot allows.
- `LOT_EXCEEDS_SLOT`: A matching zone exists, but no matching slot could ever fit the whole lot.
- `NO_REMAINING_CAPACITY`: A matching slot could have fit before other assignments, but none fits now.

This is a deterministic planning heuristic, not an optimal packing solver. It does not model geometry, stacking, aisle clearance, or special handling; review assignments before moving stock.

MIT licensed.
