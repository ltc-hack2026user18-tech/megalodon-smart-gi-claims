# Smart GI Claims Demo Guide

This guide is for external reviewers who want to run and inspect the prototype quickly.

## Quick setup

Run from the repository root:

```powershell
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml up --detach --build --wait
docker compose --env-file deploy/compose/local.env.example -f deploy/compose/compose.yaml ps
```

Web app (separate terminal):

```powershell
npm --prefix apps/web install
npm --prefix apps/web run dev
```

Open `http://127.0.0.1:5173`.

## Demo flow (5 to 7 minutes)

1. Create a quote and proceed through purchase using synthetic inputs.
2. Open the policy view and show timeline, status, and PDF access.
3. Trigger a weather observation and show automatic decision behavior.
4. Show exception handling with review and final settlement path.
5. Show evidence outputs under `docs/evidence/`.

## Verification commands

Run from repository root:

```powershell
py -3 scripts/smartgi.py judge-evidence --prepare --confirm-local-reset
py -3 scripts/smartgi.py verify
py -3 scripts/tamper_demo.py
```

## Evidence to check

- `docs/evidence/judge-evidence.md`
- `docs/evidence/judge-evidence.json`
- `docs/evidence/web/` screenshots and fallback walkthrough video

## Scope note

- Synthetic data only.
- This package is a prototype submission, not production software.
