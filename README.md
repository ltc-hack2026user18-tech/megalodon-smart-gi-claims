# Smart GI Claims

Hackathon submission package focused on working code, runnable demo flow, and measurable evidence.

## What is included

- Implementation code under `apps`, `packages`, and `contracts`
- Runtime and local execution assets under `deploy`
- Automation and verification scripts under `scripts`
- Test suites under `tests`
- Minimal external documentation under `docs`

## Required submission docs

| Document | Purpose |
|---|---|
| [`docs/stack-and-tools.md`](docs/stack-and-tools.md) | Technology stack used to build the solution |
| [`docs/prototype-outcomes.md`](docs/prototype-outcomes.md) | Outcome summary and measured KPIs |
| [`docs/demo-script.md`](docs/demo-script.md) | End-to-end demo flow |
| [`docs/business-case.md`](docs/business-case.md) | Problem context and viability summary |
| [`docs/accessibility-report.md`](docs/accessibility-report.md) | Accessibility evidence |
| [`docs/web-evidence.md`](docs/web-evidence.md) | Frontend quality evidence |
| [`docs/resilience-report.md`](docs/resilience-report.md) | Reliability and burst test evidence |
| [`docs/evidence/judge-evidence.md`](docs/evidence/judge-evidence.md) | Final verification snapshot |

## Run locally

Prerequisite: Docker Desktop or Docker Engine with Compose v2.

```text
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml up --detach --build --wait
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml ps
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml exec -T api curl --fail --silent http://localhost:8080/api/v1/platform
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml --profile test run --rm test
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml down
```

API endpoint: `http://localhost:8080`
