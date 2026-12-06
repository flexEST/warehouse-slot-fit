#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
t=$(mktemp -d)
trap 'rm -rf "$t"' EXIT

java WarehouseFit.java examples/slots.tsv examples/lots.tsv >"$t/actual" 2>"$t/summary"
cmp examples/expected.tsv "$t/actual"
grep -Fx 'planned=3 unplaced=3' "$t/summary"
code=0
java WarehouseFit.java examples/slots.tsv examples/lots.tsv --strict >"$t/strict" 2>"$t/summary" || code=$?
[ "$code" = 1 ]
cmp "$t/actual" "$t/strict"

reverse_tsv() { head -n1 "$1"; tail -n+2 "$1" | tac; }
reverse_tsv examples/slots.tsv >"$t/slots"
reverse_tsv examples/lots.tsv >"$t/lots"
java WarehouseFit.java "$t/slots" "$t/lots" >"$t/reversed" 2>"$t/summary"
cmp "$t/actual" "$t/reversed"

head -n1 examples/slots.tsv >"$t/tied-slots"
printf 'B\tzone\t10\t10\nA\tzone\t10\t10\nC\tzone\t10\t11\n' >>"$t/tied-slots"
head -n1 examples/lots.tsv >"$t/tied-lots"
printf 'bulk\tzone\t10\t11\t1\nalpha\tzone\t10\t10\t0\n' >>"$t/tied-lots"
java WarehouseFit.java "$t/tied-slots" "$t/tied-lots" --strict >"$t/tie" 2>"$t/summary"
grep -Fx "$(printf 'bulk\tC\tplanned\t\t0\t0')" "$t/tie"
grep -Fx "$(printf 'alpha\tA\tplanned\t\t0\t0')" "$t/tie"
grep -Fx 'planned=2 unplaced=0' "$t/summary"

code=0
{ cat examples/lots.tsv; tail -n1 examples/lots.tsv; } >"$t/duplicate"
java WarehouseFit.java examples/slots.tsv "$t/duplicate" >"$t/invalid" 2>"$t/error" || code=$?
[ "$code" = 2 ]
[ ! -s "$t/invalid" ]
grep -F 'duplicate identifier: cream' "$t/error"

code=0
{ head -n1 examples/lots.tsv; printf 'bad\tambient|\t1\t1\t0\n'; } >"$t/bad-zone"
java WarehouseFit.java examples/slots.tsv "$t/bad-zone" >"$t/invalid" 2>"$t/error" || code=$?
[ "$code" = 2 ]
[ ! -s "$t/invalid" ]
grep -F 'invalid identifier:' "$t/error"

code=0
{ head -n1 examples/slots.tsv; printf 'bad\tambient\t1\t9223372036854775808\n'; } >"$t/bad-capacity"
java WarehouseFit.java "$t/bad-capacity" examples/lots.tsv >"$t/invalid" 2>"$t/error" || code=$?
[ "$code" = 2 ]
grep -F 'weight_kg must be an integer >= 0' "$t/error"
echo 'PASS: demo, strict mode, input reordering, exact fit and ties, duplicate IDs, invalid zones, and overflow rejection'
