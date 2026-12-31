#!/bin/sh
set -eu
out=$1
build=$2
mkdir "$out"
git rev-parse HEAD >"$out/revision"
run(){
  name=$1
  shift
  test ! -e "$out/$name.log.gz"
  {
    cat "$build/bundle.js"
    printf '\n;window.config=["%s",%s,"%s",%s,%s];\n' "$@"
    printf 'document.head.appendChild(document.createElement("style")).textContent=`'
    cat "$build/flow.css"
    printf '`;\n'
    cat src/test/js/delivery-run.js
  } >target/delivery-run.js
  swift src/test/swift/BrowserProbe.swift target/delivery-run.js timeline >"$out/$name.log"
  gzip "$out/$name.log"
}
case "$3" in
  screen)
    for n in 20 200 1000; do
      run "$n" primary "$n" react,eager,nested,project,explicit 0 1
      run "mixed-$n" mixed "$n" explicit 0 3
    done
    run stop stop 20 explicit 0 1 ;;
  clean|work)
    for n in 20 200; do run "$n" "$3" "$n" eager,nested,project,explicit 1 3; done ;;
  sets)
    for i in 1 2 3; do
      order=react,explicit
      sizes='20 200'
      if [ "$i" = 2 ]; then order=explicit,react; sizes='200 20'; fi
      for n in $sizes; do
        run "$i-$n" primary "$n" "$order" 10 100
        run "mixed-$i-$n" mixed "$n" explicit 10 100
      done
    done ;;
  *) exit 1 ;;
esac
