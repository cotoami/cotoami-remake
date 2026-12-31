#!/bin/sh
set -eu
unset LOAD_TRACE COST_TRACE VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
dir=$1
mode=$2
mkdir "$dir"
run(){
  name=$1
  shift
  sh src/test/js/timeline-run.sh "$@" >"$dir/$name.log"
  gzip "$dir/$name.log"
}
case $mode in
  baseline)
    sh src/test/js/runtime-link.sh
    sh src/test/js/runtime-sets.sh "$dir/raw"
    node src/test/js/runtime-report.mjs "$dir/raw" >"$dir/report.csv"
    ;;
  load)
    LOAD_TRACE=1 sh src/test/js/runtime-link.sh
    run screen load 0 counter1,counter10,counter50,counter100,mixed50,branch,input8,input16,input33,compete,stop 0 1
    run 1 load 0 counter50,mixed50 10 100
    run 2 load 0 mixed50,counter50 10 100
    run 3 load 0 counter50,mixed50 10 100
    node src/test/js/load-report.mjs "$dir" >"$dir/report.csv"
    ;;
  cost)
    export COST_TRACE=1; sh src/test/js/runtime-link.sh
    sh src/test/js/runtime-sets.sh "$dir/raw"
    node src/test/js/runtime-report.mjs "$dir/raw" >"$dir/report.csv"
    ;;
  *) exit 1 ;;
esac
