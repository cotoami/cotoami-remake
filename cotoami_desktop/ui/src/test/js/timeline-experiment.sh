#!/bin/sh
set -eu
mkdir -p target/experiment
run() {
  sh src/test/js/timeline-run.sh "$@" > "target/experiment/$1-$2-$3.log"
}
lanes=host-body,direct-body,host-row,direct-row
run viewer 3 "$lanes" 0 1
for n in 20 200 1000; do
  run counts "$n" "$lanes" 0 1
done
for order in "$lanes" direct-row,host-row,direct-body,host-body host-row,direct-body,direct-row,host-body; do
  run warm 20 "$order" 10 100
  run warm 200 "$order" 2 8
  run warm 1000 "$order" 1 2
done
