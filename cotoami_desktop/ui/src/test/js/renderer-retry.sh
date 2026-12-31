#!/bin/sh
# Repeat only sets that started without focus. Keep each failed attempt.
set -eu
from=$1
to=$2
case "$3" in
  FollowBaseline|TimelineProbe) entry=$3 ;;
  *) exit 1 ;;
esac
mkdir "$to"
sed '/^    out.push(\[mode,n/i\
    for(let attempt=0;!document.hasFocus() && attempt<120;attempt++) await tick()
' src/test/js/timeline-run.js >target/foreground.js
sed "s/^entry=TimelineProbe$/entry=$entry/;s|src/test/js/timeline-run.js|target/foreground.js|" src/test/js/timeline-run.sh >target/foreground.sh
for path in "$from"/*.log; do
  grep -q '^events=\[\[[^]]*,false\]' "$path" || continue
  name=${path##*/}
  mode=${name%%-*}
  case "$mode" in warm|normal|extended) ;; *) exit 1 ;; esac
  rest=${name#*-}
  n=${rest%%-*}
  lanes=${rest#*-}
  warm=10
  trials=100
  if [ "$n" = 1000 ]; then warm=1; trials=2; fi
  sh target/foreground.sh "$mode" "$n" "${lanes%.log}" "$warm" "$trials" > "$to/$name"
done
