#!/bin/sh
set -eu
out=$1
mkdir "$out"
run() {
  file=$1
  shift
  sh src/test/js/timeline-run.sh "$@" >"$out/$file.log"
  gzip "$out/$file.log"
}
lanes=direct-eager,runtime-eager,direct-nested,runtime-nested
run counter runtime 0 runtime-counter 0 1
for n in 20 200; do
  run screen-$n runtime "$n" "$lanes" 1 2
  run count-$n runtime-count "$n" "$lanes" 0 1
done
for set in 1 2 3; do
  case "$set" in
    2) lanes=runtime-nested,direct-nested,runtime-eager,direct-eager ;;
    3) lanes=direct-nested,runtime-nested,direct-eager,runtime-eager ;;
  esac
  for n in 20 200; do
    run "$set-$n" runtime "$n" "$lanes" 10 100
  done
done
