# Prototype outcomes (judge-facing)

Status: **measured prototype evidence**
Updated: 2026-07-28

Evidence class labels used below:

- `measured prototype` — computed from the local Docker Postgres/API workload
- `pilot target` — aspirational, not measured here
- `not yet measured` — available as ops diagnostics only

Do not present these numbers as production Lloyds throughput, industry settlement reductions, or actuarial pricing improvements.

## Five judge-facing measurements

| # | Metric | Definition | Evidence class | Source |
|---|---|---|---|---|
| 1 | Observation → decision latency | Average `finalized_at - created_at` for finalized `submit_observation` operations | measured prototype | `GET /api/v1/operations/metrics` → `observationToDecisionAverageMilliseconds` |
| 2 | Decision → settlement latency | Average time from `THRESHOLD_MET` or `REVIEW_APPROVED` to finalized `CLAIM_SETTLED` settlement | measured prototype | `decisionToSettlementAverageMilliseconds` |
| 3 | Straight-through rate | Distinct policies with automatic `THRESHOLD_MET` ÷ distinct policies with an automatic observation decision | measured prototype | `straightThroughRateBasisPoints` / `straightThroughEligibleClaims` / `uniqueObservationClaims` |
| 4 | Duplicate suppression | Count of `DUPLICATE_EVENT`, `REVIEWER_ALREADY_VOTED`, and `DUPLICATE_PAYOUT` results | measured prototype | `duplicateRejections` |
| 5 | Manual steps removed (straight-through claim path) | Comparable manual customer submissions/workforce handoffs before minus after | measured prototype (documented count, not runtime telemetry) | table below |

Deterministic capture command (destructively resets local synthetic data):

```powershell
py -3 scripts/smartgi.py judge-evidence --prepare --confirm-local-reset
```

Artifacts: `docs/evidence/judge-evidence.json` and `docs/evidence/judge-evidence.md`. Omitting `--prepare` captures a clearly labelled snapshot of existing state and is not the reproducible judge run.

## Manual steps removed (measurement 5)

| Count | Traditional manual claim path | Prototype straight-through claim path |
|---:|---|---|
| Customer submissions | 2: submit FNOL; upload evidence | 0 |
| Manual workforce handoffs | 3: assign adjuster; manually adjudicate; chase/instruct payment | 1: payout operator initiates approved payment |
| **Total manual touchpoints** | **5** | **1** |

**Manual touchpoints removed: 4** (`5 - 1`). The weather oracle submission, configured-rule decision, payout outcome, and settlement recording are automated prototype steps. Quote, onboarding, and purchase are excluded because they are policy-acquisition stages, not claim-path replacements. Exception paths use maker-checker review and are not counted as straight-through.

## Explicit non-claims

| Topic | Label |
|---|---|
| Review completion SLA | not yet measured |
| Pending operation depth as a business KPI | not yet measured (ops diagnostic only) |
| Carbon reduction % | not yet measured |
| Risk-based / actuarial pricing improvement | not claimed — quote is a deterministic prototype formula |
| Industry “84-day” or similar settlement claims | do not use without a cited source |

## Product reuse proof

Four active catalog products share the same quote, purchase, observation, review, payout, and settlement machinery. Only the trigger threshold, benefit band, and rule version differ:

| Product | Trigger | Maximum benefit |
|---|---:|---:|
| `weather-income-shield@1` (Standard) | 50 mm | ₹1,00,000 |
| `weather-income-shield-enhanced@1` (Enhanced) | 40 mm | ₹2,00,000 |
| `weather-income-shield-comprehensive@1` (Comprehensive) | 30 mm | ₹3,00,000 |
| `home-flood-event-cover@1` | 80 mm | ₹1,00,000 |

`home-flood-event-cover@1` is parametric rain/flood **event** cover, not physical damage assessment. It demonstrates that the pipeline generalises beyond income protection without code change.

## Related proofs

- Exception path E2E: `apps/web/tests/e2e/exception-flow.spec.ts`
- Integrity/data boundary: `GET /api/v1/operations/policies/{id}/integrity` + auditor UI
- Screenshots: `docs/evidence/web/`
