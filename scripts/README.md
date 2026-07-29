# Automation Scripts

`smartgi.py` is a dependency-free Python 3.10+ command shared by Windows, macOS, and Linux. It invokes Docker Compose without a shell, uses only synthetic data, and emits machine-readable JSON on success.

From `phase2/`, run the complete deterministic payout-recovery scenario:

Windows:

```powershell
py -3 scripts/smartgi.py reset --confirm-local-reset
py -3 scripts/smartgi.py seed
py -3 scripts/smartgi.py verify
py -3 scripts/smartgi.py canton-verify
py -3 scripts/smartgi.py resilience-verify --confirm-local-reset --policies 20 --concurrency 5 --duplicate-burst 10
```

macOS/Linux:

```sh
python3 scripts/smartgi.py reset --confirm-local-reset
python3 scripts/smartgi.py seed
python3 scripts/smartgi.py verify
python3 scripts/smartgi.py canton-verify
python3 scripts/smartgi.py resilience-verify --confirm-local-reset --policies 20 --concurrency 5 --duplicate-burst 10
```

`reset` destroys only the documented local Compose volumes, rebuilds the stack, and defaults the mock provider to `FAILED,SUCCEEDED`. It refuses to run without `--confirm-local-reset`. Override the deterministic provider sequence with `--payout-outcomes`, using values from `FAILED`, `SUCCEEDED`, and `UNKNOWN`.

`seed` proves exact replay for issuance, observation, failed payout, and successful retry. `verify` checks platform/policy state, the six-entry chronological timeline, privileged four-event audit export, two payout attempts, and two settlement journal operations.

`canton-verify` installs the pinned SDK, force-builds/tests Daml, recreates the pinned one-participant Canton process over three PostgreSQL stores, uploads the DAR, and discovers opaque IDs. It runs 11 live Java checks and seven shared conformance scenarios, then proves quote -> onboarding -> purchase, automation pause/resume, denial -> review -> maker/checker, payout failure/retry, notification history, application checkpoint recovery, selective visibility, and exact Canton restart recovery.

`resilience-verify` performs a guarded destructive reset, executes configurable concurrent synthetic policy/claim flows, sends a duplicate-event burst, checks API health and database cardinality, and emits elapsed throughput, p95 latency, pending depth, and duplicate rejection counts. Results are local evidence only, not production capacity.