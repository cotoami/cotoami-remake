#!/bin/sh
# Run from Desktop UI. Keep builds, observer passes and warm samples separate.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
dir=${STEP8_DIR:-target/step8}
mkdir -p "$dir"
run() {
  test ! -e "$dir/$1-$2-$3.log" || exit 1
  sh src/test/js/timeline-run.sh "$@" > "$dir/$1-$2-$3.log"
}
a=react,host,direct
b=host-inner,direct-inner,host-outer,direct-outer
c=host-nested,direct-nested
d=react-project,host-project,direct-project
all=$a,$b,$c,$d
case "$1" in
  count)
    TIMELINE_PROFILE=1 VITE_RENDER_METRICS=1 sh src/test/js/timeline.sh
    run profile 200 "$all" 0 1
    for n in 20 200; do run profile-viewer "$n" "$all" 0 1; done
    ;;
  build)
    sh src/test/js/timeline.sh TimelineStandalone
    run viewer 3 direct 0 1
    run layout 20 direct 0 1
    sh src/test/js/timeline.sh
    run viewer 20 "$all" 0 1
    run layout 20 "$all" 0 1
    ;;
  sample)
    for order in "$a,$c,$d" "$c,$d,$a" "$d,$a,$c" "$b" direct-outer,host-inner,direct-inner,host-outer host-outer,direct-outer,host-inner,direct-inner; do
      run warm 20 "$order" 10 100
      run warm 200 "$order" 10 100
      run warm 1000 "$order" 1 2
    done
    ;;
  extended)
    for order in "react,$c,$d" "$c,$d,react" "$d,react,$c"; do
      for n in 20 200; do run extended "$n" "$order" 10 100; done
    done
    ;;
  normal)
    for order in "$a,$c,$d" "$c,$d,$a" "$d,$a,$c"; do
      for n in 20 200; do run normal "$n" "$order" 10 100; done
    done
    ;;
  *) exit 1 ;;
esac
