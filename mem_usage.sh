#!/bin/bash

curl -s http://localhost:8080/q/metrics | awk '
/^#/ { next }
/^jvm_memory_(used|committed|max)_bytes\{/ {
    match($0, /area="[a-z]+"/); area = substr($0, RSTART + 6, RLENGTH - 7)
    kind = $0; sub(/^jvm_memory_/, "", kind); sub(/_bytes.*/, "", kind)
    if ($NF > 0) mem[area, kind] += $NF
}
/^jvm_buffer_memory_used_bytes\{/ { match($0, /id="[^"]+"/); buf[substr($0, RSTART + 4, RLENGTH - 5)] += $NF }
/^jvm_gc_live_data_size_bytes / { live = $NF }
/^jvm_threads_live_threads / { threads = $NF }
END {
    mb = 1024 * 1024
    printf "%-28s %10s %10s %10s\n", "", "belegt", "reserviert", "maximal"
    printf "%-28s %8.1f MB %8.1f MB %8.1f MB\n", "Heap", mem["heap","used"]/mb, mem["heap","committed"]/mb, mem["heap","max"]/mb
    printf "%-28s %8.1f MB %8.1f MB\n", "Non-Heap (Metaspace, Code)", mem["nonheap","used"]/mb, mem["nonheap","committed"]/mb
    for (b in buf) printf "%-28s %8.1f MB\n", "Buffer " b, buf[b]/mb
    printf "%-28s %8.1f MB\n", "Heap nach letzter Full-GC", live/mb
    printf "%-28s %8d\n", "Threads", threads
    printf "%-28s %8.1f MB  (+ Thread-Stacks, GC/JIT intern)\n", "JVM reserviert gesamt ca.", (mem["heap","committed"] + mem["nonheap","committed"] + buf["direct"])/mb
}'
