# Large-Scale Benchmark Results

Generated from recorded runs at 2026-12-14T07:02:10.401249900Z. Only completed runs with reconciled balances are included in the comparison. No unmeasured values are filled in.

| Run | Workers | Client threads | Operations | Fingerprint | Successes | Business rejected | Duplicate | Executor rejected | Unexpected | Uncertain | Elapsed ms | Success TPS | Attempted TPS | Avg ms | P95 ms | P99 ms | Integrity |
|---|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
|1a991d75bbde|1|40|100|0b1d9cc747664359fe6f791e9d43355d19e26247bfd6c5772269bc568fd88d80|100|0|0|0|0|0|2732|36.593|36.593|849.105|1236.818|1260.297|reconciled|
|8e06acf7b1f9|1|40|1000|39d2977a6b4c588ebd27807c498bd7ff73cd72b3c1d34253f6458cc60202efe1|1000|0|0|0|0|0|11326|88.291|88.291|447.567|1017.050|1145.282|reconciled|
|97272b2723cb|1|40|50000|02dd378a4cbe17ef08e43068a903b587f71ec80f0d048bbb472c5c39971805a1|50000|0|0|0|0|0|351827|142.115|142.115|281.322|399.885|494.602|reconciled|
|8e65986cd50a|5|40|50000|02dd378a4cbe17ef08e43068a903b587f71ec80f0d048bbb472c5c39971805a1|50000|0|0|0|0|0|257532|194.150|194.150|205.888|363.551|822.327|reconciled|
|9afc87616ee5|10|40|50000|02dd378a4cbe17ef08e43068a903b587f71ec80f0d048bbb472c5c39971805a1|50000|0|0|0|0|0|243264|205.538|205.538|194.485|585.207|886.767|reconciled|
|2bb6ec28bd3e|20|40|50000|02dd378a4cbe17ef08e43068a903b587f71ec80f0d048bbb472c5c39971805a1|50000|0|0|0|0|0|260316|192.074|192.074|208.123|728.735|1234.013|reconciled|

## Scaling comparison

Comparison key: operation count and workload fingerprint. Speedup is successful TPS relative to the 1-worker run; efficiency is speedup divided by worker count. These values are omitted until a matching baseline exists.

| Run | Workers | Speedup | Parallel efficiency | Average latency change |
|---|---:|---:|---:|---:|
|8e06acf7b1f9|1|1.000|100.000%|0.000%|

## Scaling comparison

Comparison key: operation count and workload fingerprint. Speedup is successful TPS relative to the 1-worker run; efficiency is speedup divided by worker count. These values are omitted until a matching baseline exists.

| Run | Workers | Speedup | Parallel efficiency | Average latency change |
|---|---:|---:|---:|---:|
|97272b2723cb|1|1.000|100.000%|0.000%|
|8e65986cd50a|5|1.366|27.323%|-26.814%|
|9afc87616ee5|10|1.446|14.463%|-30.867%|
|2bb6ec28bd3e|20|1.352|6.758%|-26.020%|

## Scaling comparison

Comparison key: operation count and workload fingerprint. Speedup is successful TPS relative to the 1-worker run; efficiency is speedup divided by worker count. These values are omitted until a matching baseline exists.

| Run | Workers | Speedup | Parallel efficiency | Average latency change |
|---|---:|---:|---:|---:|
|1a991d75bbde|1|1.000|100.000%|0.000%|
