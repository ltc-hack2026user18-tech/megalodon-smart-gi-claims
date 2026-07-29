# Local Resilience and Burst Evidence

Status: **Measured synthetic evidence; not production capacity**

Last run: 2026-07-29

## Environment

- Windows host with Docker Desktop Linux engine.
- Java 21/Maven 3.9.11 container build.
- Spring Boot API and worker run as UID/GID `10001:10001`.
- PostgreSQL 16.9 application database.
- Deterministic mock ledger and payout provider.
- Clean local volumes created by the guarded command.

## Reproducible Command

```powershell
py -3 scripts/smartgi.py resilience-verify --confirm-local-reset --policies 100 --concurrency 10 --duplicate-burst 50
```

These are the command's documented defaults. It is intentionally destructive to documented local Compose volumes and refuses to run without the confirmation flag.

## Measured Result

```json
{"status":"RESILIENCE_VERIFIED","policies":100,"concurrency":10,"duplicateBurst":50,"elapsedSeconds":1.428,"flowsPerSecond":70.007,"flowP95Milliseconds":939.513,"pendingOperations":0,"duplicateRejections":50}
```

Each flow issued one synthetic policy and finalized one threshold-met observation. The follow-up burst submitted the same event fifty times with distinct idempotency keys.

Verified invariants:

- 100 immutable policy bindings.
- 100 finalized `THRESHOLD_MET` observations.
- 50 terminal `DUPLICATE_EVENT` rejections.
- API remained available after the burst.
- No prepared, submitted, or unknown operations remained.
- Database cardinality matched requested policy and duplicate counts.

### Comparison with the earlier reduced-load run

| | 2026-07-27 | 2026-07-29 |
|---|---:|---:|
| Policies | 20 | **100** |
| Concurrency | 5 | **10** |
| Throughput (flows/s) | 15.111 | **70.007** |
| p95 latency (ms) | 1135.856 | **939.513** |
| Pending operations | 0 | 0 |
| Duplicate rejections | 10/10 | **50/50** |

Throughput scaled roughly linearly with concurrency and p95 fell, so the bottleneck at this size is client-side concurrency rather than server saturation. That is a correctness and headroom observation, not a capacity claim.

### Harness authorization defect found and fixed

The 2026-07-27 figures could not be reproduced on 2026-07-29: the harness submitted observations without an actor reference, and the `OracleSubmissionAccessAuthorizer` introduced after that run correctly rejected them with `403`. The harness now presents an authorized `oracle:` actor. The earlier numbers were measured before trusted-ingress authorization existed and are superseded by the table above.

## Recovery Evidence

Separate live Canton evidence deliberately returned one committed observation to application state `SUBMITTED`. The bounded worker restored `FINALIZED` / `THRESHOLD_NOT_MET`, advanced its durable cursor, and retained exactly one audit event. `canton-verify` now automates that proof together with the public Canton-backed lifecycle.

## Interpretation

This demonstrates bounded local concurrency, deterministic duplicate suppression, and recovery semantics. It does not establish catastrophe-scale production capacity. Production promotion still requires representative target-environment load/soak testing, provider quotas, autoscaling/backpressure measurements, agreed SLO/error budgets, and zonal/dependency failure exercises.
