#!/bin/sh
# Apply the standalone translation isolation and instrument a disposable copy.
set -eu
mkdir -p target/runtime
sed -e 's/_._2.offer(item)/pair => IO(js.Dynamic.global.runtimeMark("offer")).void *> pair._2.offer(item)/' \
    -e '/else item match {/i\
        else { js.Dynamic.global.runtimeMark("take"); item match {
' -e '/else item match {/d' \
    -e 's/case Right(work) => IO(work.run())/case Right(work) => IO { work.run(); js.Dynamic.global.runtimeMark("local"); () }/' \
    -e 's/} \*> IO.cede/}} *> IO.cede/' \
    -e '/private\[fui\] def run(cmd:.*IO.defer {/a\
    js.Dynamic.global.runtimeMark("schedule")
' src/main/scala/marubinotto/fui/Runtime.scala >target/runtime/Runtime.scala
sh src/test/js/timeline.sh RuntimeProbe
