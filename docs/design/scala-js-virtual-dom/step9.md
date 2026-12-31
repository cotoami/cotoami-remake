# Step 9 — runtime integration

Baseline scala-js-virtual-dom 16b476a1, clean, renderer evidence through
5da25685. Targeted suite 132/18 passed before edits. Main constructs
Program explicitly, browser/App infers parameters and MeasuredProgram
copies it. Preserve those forms and Runtime[M,A] via aliases. Introduce
ProgramOf[M,A,V], a stable callable dispatch with local enqueue and a
Resource renderer per exclusive host. One sequential callback dispatcher,
one FIFO (order at offer, including direct fiber producers), one consumer
with cede per item. Disconnect callbacks before cancellation and unmount last.

Init/store/view/render/subscriptions precede loop start and initial command
scheduling. Startup offers may race initial effects. Ordinary updates store,
build and return from render before scheduling independent commands and
reconciling streams. Only VDOM guarantees synchronous commit. Local work
bypasses application phases. Acquisition errors unwind, fatal consumer
errors close admission and signal the owner (run reports and propagates),
effect errors report and continue. No retry after partial mutation.

Plan: characterize React, test recording and actual roots, then screen
optimized links and rotate direct/runtime eager and nested select/edit
sets. Compare event to synchronous return and observable DOM separately
from React requests and frame callbacks. Repeat regression entries last.
