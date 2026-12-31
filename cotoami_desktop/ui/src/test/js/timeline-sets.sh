#!/bin/sh
set -eu
mkdir -p target/sets
run() {
  sh src/test/js/timeline-run.sh "$@" > "target/sets/$1-$2-$3.log"
}
run viewer 3 react,host,direct 0 1
for n in 20 200 1000; do
  run counts "$n" react,host,direct 0 1
done
for order in react,host,direct host,direct,react direct,react,host; do
  run warm 20 "$order" 10 100
  run warm 200 "$order" 2 8
  run warm 1000 "$order" 1 2
done
