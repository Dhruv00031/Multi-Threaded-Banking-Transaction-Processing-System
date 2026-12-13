# Large-Scale Benchmark Results

Generated from recorded runs at 2026-12-13T16:57:51.358802200Z. Only completed runs with reconciled balances are included in the comparison. No unmeasured values are filled in.

| Run | Workers | Client threads | Operations | Fingerprint | Successes | Business rejected | Duplicate | Executor rejected | Unexpected | Uncertain | Elapsed ms | Success TPS | Attempted TPS | Avg ms | P95 ms | P99 ms | Integrity |
|---|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
|1a991d75bbde|1|40|100|0b1d9cc747664359fe6f791e9d43355d19e26247bfd6c5772269bc568fd88d80|100|0|0|0|0|0|2732|36.593|36.593|849.105|1236.818|1260.297|reconciled|

## Scaling comparison

Comparison key: operation count and workload fingerprint. Speedup is successful TPS relative to the 1-worker run; efficiency is speedup divided by worker count. These values are omitted until a matching baseline exists.

| Run | Workers | Speedup | Parallel efficiency | Average latency change |
|---|---:|---:|---:|---:|
|1a991d75bbde|1|1.000|100.000%|0.000%|
