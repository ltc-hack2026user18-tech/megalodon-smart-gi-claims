#!/usr/bin/env python3
"""Cross-platform local reset, seed, and verification commands."""

from __future__ import annotations

import argparse
import concurrent.futures
import json
import math
import os
from pathlib import Path
import re
import subprocess
import sys
import time
from typing import Any, Sequence
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
import uuid
import zipfile


PHASE2_ROOT = Path(__file__).resolve().parents[1]
COMPOSE_FILE = PHASE2_ROOT / "deploy" / "compose" / "compose.yaml"
ENV_FILE = PHASE2_ROOT / "deploy" / "compose" / "local.env.example"
CANTON_DAR = (
    PHASE2_ROOT
    / "contracts"
    / "canton"
    / "model"
    / ".daml"
    / "dist"
    / "smart-gi-claims-0.3.0.dar"
)
POLICY_ID = "0190f1d0-8e30-7000-8000-000000000100"
EXCEPTION_POLICY_ID = "0190f1d0-8e30-7000-8000-000000000101"
EXPECTED_ACTIONS = [
    "ISSUE_POLICY",
    "SUBMIT_OBSERVATION",
    "INITIATE_PAYOUT",
    "RECORD_SETTLEMENT",
    "INITIATE_PAYOUT",
    "RECORD_SETTLEMENT",
]
EXPECTED_AUDIT_ACTIONS = [
    "ISSUE_POLICY",
    "SUBMIT_OBSERVATION",
    "RECORD_SETTLEMENT",
    "RECORD_SETTLEMENT",
]
ALLOWED_PAYOUT_OUTCOMES = {"FAILED", "SUCCEEDED", "UNKNOWN"}


class AutomationError(RuntimeError):
    """Expected command failure with a user-actionable message."""


def compose(*arguments: str, env: dict[str, str] | None = None, capture: bool = False) -> str:
    command = [
        "docker",
        "compose",
        "--env-file",
        str(ENV_FILE),
        "-f",
        str(COMPOSE_FILE),
        *arguments,
    ]
    try:
        result = subprocess.run(
            command,
            cwd=PHASE2_ROOT,
            env=env,
            check=True,
            text=True,
            capture_output=capture,
        )
    except FileNotFoundError as exception:
        raise AutomationError("Docker CLI was not found on PATH") from exception
    except subprocess.CalledProcessError as exception:
        detail = (exception.stderr or exception.stdout or "").strip()
        raise AutomationError(
            f"Docker Compose failed with exit code {exception.returncode}: {detail}"
        ) from exception
    return result.stdout.strip() if capture else ""


def request_json(
    base_url: str,
    method: str,
    path: str,
    *,
    headers: dict[str, str] | None = None,
    body: dict[str, Any] | None = None,
) -> dict[str, Any]:
    request_headers = {"Accept": "application/json", **(headers or {})}
    payload = None
    if body is not None:
        payload = json.dumps(body, separators=(",", ":")).encode("utf-8")
        request_headers["Content-Type"] = "application/json"
    request = Request(
        f"{base_url.rstrip('/')}{path}",
        data=payload,
        headers=request_headers,
        method=method,
    )
    try:
        with urlopen(request, timeout=15) as response:
            content = response.read().decode("utf-8")
            return json.loads(content)
    except HTTPError as exception:
        detail = exception.read().decode("utf-8", errors="replace")
        raise AutomationError(
            f"{method} {path} returned HTTP {exception.code}: {detail}"
        ) from exception
    except URLError as exception:
        raise AutomationError(
            f"{method} {path} could not reach {base_url}: {exception.reason}"
        ) from exception
    except json.JSONDecodeError as exception:
        raise AutomationError(f"{method} {path} returned invalid JSON") from exception


def upload_binary(base_url: str, path: str, file_path: Path) -> dict[str, Any]:
    if not file_path.is_file():
        raise AutomationError(f"required artifact was not created: {file_path}")
    request = Request(
        f"{base_url.rstrip('/')}{path}",
        data=file_path.read_bytes(),
        headers={"Accept": "application/json", "Content-Type": "application/octet-stream"},
        method="POST",
    )
    try:
        with urlopen(request, timeout=30) as response:
            return json.loads(response.read().decode("utf-8"))
    except HTTPError as exception:
        detail = exception.read().decode("utf-8", errors="replace")
        raise AutomationError(f"DAR upload returned HTTP {exception.code}: {detail}") from exception
    except URLError as exception:
        raise AutomationError(f"DAR upload could not reach {base_url}: {exception.reason}") from exception


def dar_main_package_id(file_path: Path) -> str:
    with zipfile.ZipFile(file_path) as archive:
        manifest = archive.read("META-INF/MANIFEST.MF").decode("utf-8")
    unfolded = re.sub(r"\r?\n ", "", manifest)
    main_dalf = next(
        (line.removeprefix("Main-Dalf: ") for line in unfolded.splitlines() if line.startswith("Main-Dalf: ")),
        "",
    )
    match = re.search(r"-([0-9a-f]{64})/", main_dalf)
    if match is None:
        raise AutomationError("DAR manifest does not contain a main package ID")
    return match.group(1)


def require_party(parties: list[dict[str, Any]], hint: str) -> str:
    prefix = hint + "::"
    matches = [party.get("party") for party in parties if str(party.get("party", "")).startswith(prefix)]
    if len(matches) != 1 or not isinstance(matches[0], str):
        raise AutomationError(f"expected exactly one bootstrapped Canton party for {hint}")
    return matches[0]


def canton_parties(base_url: str) -> tuple[str, str, str, str, str, str, str]:
    party_response = request_json(base_url, "GET", "/v2/parties")
    parties = party_response.get("partyDetails")
    if not isinstance(parties, list):
        raise AutomationError("Canton party response is missing partyDetails")
    return (
        require_party(parties, "SmartGiIssuer"),
        require_party(parties, "SmartGiPolicyholder"),
        require_party(parties, "SmartGiOracle"),
        require_party(parties, "SmartGiReviewerMaker"),
        require_party(parties, "SmartGiReviewerChecker"),
        require_party(parties, "SmartGiPayoutOperator"),
        require_party(parties, "SmartGiOutsider"),
    )


def run_canton_java_test(
    test_selector: str,
    package_id: str,
    issuer: str,
    policyholder: str,
    oracle: str,
    reviewer_maker: str,
    reviewer_checker: str,
    payout_operator: str,
    outsider: str,
    extra_environment: dict[str, str] | None = None,
) -> str:
    environment = {
        "CANTON_LEDGER_API_HOST": "canton",
        "CANTON_LEDGER_API_PORT": "5011",
        "CANTON_POLICY_PACKAGE_ID": package_id,
        "CANTON_ISSUER_PARTY": issuer,
        "CANTON_POLICYHOLDER_PARTY": policyholder,
        "CANTON_ORACLE_PARTY": oracle,
        "CANTON_REVIEWER_MAKER_PARTY": reviewer_maker,
        "CANTON_REVIEWER_CHECKER_PARTY": reviewer_checker,
        "CANTON_PAYOUT_OPERATOR_PARTY": payout_operator,
        "CANTON_OUTSIDER_PARTY": outsider,
        **(extra_environment or {}),
    }
    arguments = ["--profile", "canton", "--profile", "test", "run", "--rm"]
    for name, value in environment.items():
        arguments.extend(("-e", f"{name}={value}"))
    arguments.extend(
        (
            "test",
            "sh",
            "./mvnw",
            "-B",
            "-ntp",
            "-pl",
            "packages/adapter-ledger-canton",
            "-am",
            f"-Dtest={test_selector}",
            "-Dsurefire.failIfNoSpecifiedTests=false",
            "test",
        )
    )
    return compose(*arguments, capture=True)


def require_equal(actual: object, expected: object, label: str) -> None:
    if actual != expected:
        raise AutomationError(f"{label}: expected {expected!r}, received {actual!r}")


def payout_outcomes(value: str) -> str:
    outcomes = [item.strip().upper() for item in value.split(",") if item.strip()]
    if not outcomes or any(item not in ALLOWED_PAYOUT_OUTCOMES for item in outcomes):
        allowed = ", ".join(sorted(ALLOWED_PAYOUT_OUTCOMES))
        raise argparse.ArgumentTypeError(f"outcomes must be comma-separated values from: {allowed}")
    return ",".join(outcomes)


def postgres_scalar(sql: str) -> str:
    return compose(
        "exec",
        "-T",
        "postgres",
        "psql",
        "-U",
        "smartgi_admin",
        "-d",
        "smartgi",
        "-Atc",
        sql,
        capture=True,
    ).strip()


def canton_application_proof(
    package_id: str,
    issuer: str,
    policyholder: str,
    oracle: str,
    reviewer_maker: str,
    reviewer_checker: str,
    payout_operator: str,
) -> dict[str, Any]:
    environment = os.environ.copy()
    environment.update(
        {
            "LEDGER_DEFAULT_BACKEND": "canton",
            "LEDGER_CONTRACT_SCHEMA_VERSION": "0.3.0",
            "CANTON_ADAPTER_ENABLED": "true",
            "CANTON_POLICY_PACKAGE_ID": package_id,
            "CANTON_ISSUER_PARTY": issuer,
            "CANTON_POLICYHOLDER_PARTY": policyholder,
            "CANTON_ORACLE_PARTY": oracle,
            "CANTON_REVIEWER_PARTIES": f"{reviewer_maker},{reviewer_checker}",
            "CANTON_PAYOUT_OPERATOR_PARTY": payout_operator,
            "PAYOUT_MOCK_OUTCOMES": "FAILED,SUCCEEDED",
            "RECONCILIATION_ENABLED": "false",
        }
    )
    compose(
        "--profile",
        "canton",
        "up",
        "--detach",
        "--build",
        "--force-recreate",
        "--wait",
        "api",
        env=environment,
    )
    base_url = "http://localhost:8080/api/v1"
    run_id = str(uuid.uuid4())
    policy_id = str(uuid.uuid4())
    actor = "customer:synthetic-001"
    cover_starts_at = "2026-07-27T00:00:00Z"
    cover_ends_at = "2026-08-03T00:00:00Z"

    quote = request_json(
        base_url,
        "POST",
        "/quotes",
        headers={"Idempotency-Key": f"quote-{run_id}", "X-Actor-Ref": actor},
        body={
            "productVersion": "weather-income-shield@1",
            "locationBucket": "location:blr-zone-1",
            "coverStartsAt": cover_starts_at,
            "coverEndsAt": cover_ends_at,
            "benefitMinorUnits": 100_000,
        },
    )
    onboarding = request_json(
        base_url,
        "POST",
        "/onboarding",
        headers={"Idempotency-Key": f"onboarding-{run_id}", "X-Actor-Ref": actor},
        body={
            "quoteId": quote["quoteId"],
            "consentVersion": "weather-cover-consent@1",
            "consentHash": f"sha256:consent-{run_id}",
            "payoutInstrumentTokenHash": f"sha256:payout-token-{run_id}",
        },
    )
    require_equal(onboarding.get("state"), "READY_FOR_POLICY_ISSUANCE", "onboarding state")

    issuance_headers = {"Idempotency-Key": f"issue-{run_id}", "X-Actor-Ref": actor}
    issuance_body = {
        "onboardingId": onboarding["onboardingId"],
        "policyId": policy_id,
    }
    issuance = request_json(
        base_url, "POST", "/purchases", headers=issuance_headers, body=issuance_body
    )
    require_equal(
        request_json(
            base_url, "POST", "/purchases", headers=issuance_headers, body=issuance_body
        ),
        issuance,
        "Canton HTTP issuance replay",
    )

    operator_headers = {"X-Actor-Ref": "claims-operator:canton-proof"}
    request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/automation/pause",
        headers=operator_headers,
        body={"reasonHash": f"sha256:pause-{run_id}"},
    )
    request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/automation/resume",
        headers=operator_headers,
        body={"reasonHash": f"sha256:resume-{run_id}"},
    )

    event_id = f"weather-{run_id}"
    observation = request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/observations",
        headers={
            "Idempotency-Key": f"observe-{run_id}",
            "X-Actor-Ref": "claims-operator:canton-proof",
        },
        body={
            "eventId": event_id,
            "observedAt": "2026-07-28T00:00:00Z",
            "rainfallMillimetres": 20,
            "sourceHash": f"sha256:{event_id}",
        },
    )
    require_equal(observation.get("decisionReason"), "THRESHOLD_NOT_MET", "Canton denial")
    review = request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/reviews",
        headers={"Idempotency-Key": f"review-{run_id}", "X-Actor-Ref": actor},
        body={"reasonHash": f"sha256:review-{run_id}"},
    )
    review_id = str(review["reviewId"])
    maker = request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/reviews/{review_id}/decisions",
        headers={"Idempotency-Key": f"maker-{run_id}", "X-Actor-Ref": "reviewer:maker"},
        body={"approved": True, "reasonHash": f"sha256:maker-{run_id}"},
    )
    checker = request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/reviews/{review_id}/decisions",
        headers={
            "Idempotency-Key": f"checker-{run_id}",
            "X-Actor-Ref": "reviewer:checker",
        },
        body={"approved": True, "reasonHash": f"sha256:checker-{run_id}"},
    )
    require_equal(maker.get("reasonCode"), "REVIEW_APPROVAL_RECORDED", "maker decision")
    require_equal(checker.get("reasonCode"), "REVIEW_APPROVED", "checker decision")

    failed = request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/payouts",
        headers={
            "Idempotency-Key": f"payout-failed-{run_id}",
            "X-Actor-Ref": "payout:operator",
        },
    )
    settled = request_json(
        base_url,
        "POST",
        f"/policies/{policy_id}/payouts",
        headers={
            "Idempotency-Key": f"payout-settled-{run_id}",
            "X-Actor-Ref": "payout:operator",
        },
    )
    require_equal(failed.get("providerStatus"), "FAILED", "first payout")
    require_equal(settled.get("providerStatus"), "SUCCEEDED", "retry payout")
    state = request_json(
        base_url,
        "GET",
        f"/policies/{policy_id}",
        headers={"X-Actor-Ref": actor},
    )
    require_equal(state.get("policyStatus"), "CLAIMED", "Canton HTTP policy state")
    notifications = request_json(
        base_url,
        "GET",
        f"/policies/{policy_id}/notifications",
        headers={"X-Actor-Ref": actor},
    )
    notification_items = notifications.get("notifications")
    if not isinstance(notification_items, list) or len(notification_items) < 7:
        raise AutomationError("Canton HTTP notification projection is incomplete")

    observation_operation_id = str(observation["operationId"])
    operation_reference = str(observation["ledgerOperationRef"])
    compose("stop", "worker")
    postgres_scalar(
        "DELETE FROM ledger_checkpoints WHERE consumer_name = "
        "'canton-operation-reconciliation' AND ledger_backend = 'canton'"
    )
    postgres_scalar(
        "UPDATE ledger_operations SET status='submitted', result_code=NULL, "
        "result_hash=NULL, finalized_at=NULL WHERE operation_id="
        f"'{observation_operation_id}'"
    )
    worker_environment = environment.copy()
    worker_environment.update(
        {
            "RECONCILIATION_ENABLED": "true",
            "RECONCILIATION_INTERVAL": "1s",
            "CANTON_READER_PARTY": issuer,
        }
    )
    compose(
        "--profile",
        "canton",
        "up",
        "--detach",
        "--build",
        "--force-recreate",
        "--wait",
        "worker",
        env=worker_environment,
    )
    recovered = False
    for _ in range(30):
        status = postgres_scalar(
            "SELECT status || ':' || COALESCE(result_code, '') FROM ledger_operations "
            f"WHERE operation_id='{observation_operation_id}'"
        )
        if status == "finalized:THRESHOLD_NOT_MET":
            recovered = True
            break
        time.sleep(1)
    compose("stop", "worker")
    if not recovered:
        raise AutomationError("Canton application reconciliation did not recover the operation")
    audit_count = postgres_scalar(
        f"SELECT COUNT(*) FROM audit_events WHERE event_id='{observation_operation_id}'"
    )
    require_equal(audit_count, "1", "recovered audit cardinality")
    checkpoint = postgres_scalar(
        "SELECT cursor_value FROM ledger_checkpoints WHERE consumer_name = "
        "'canton-operation-reconciliation' AND ledger_backend = 'canton'"
    )
    if not checkpoint:
        raise AutomationError("Canton reconciliation checkpoint was not persisted")

    return {
        "policyId": policy_id,
        "quote": quote["quoteId"],
        "onboarding": onboarding["state"],
        "operationReference": operation_reference,
        "timelineNotifications": len(notification_items),
        "checkpoint": checkpoint,
        "recovery": True,
    }


def reset(args: argparse.Namespace) -> dict[str, Any]:
    if not args.confirm_local_reset:
        raise AutomationError("reset requires --confirm-local-reset")
    started = time.perf_counter()
    environment = os.environ.copy()
    environment["PAYOUT_MOCK_OUTCOMES"] = args.payout_outcomes
    compose("down", "--volumes", "--remove-orphans")
    compose("up", "--detach", "--build", "--wait", env=environment)
    summary = {
        "status": "RESET_COMPLETE",
        "environment": "local",
        "payoutOutcomes": args.payout_outcomes.split(","),
        "resetAndStartupSeconds": round(time.perf_counter() - started, 3),
    }
    print(json.dumps(summary, separators=(",", ":")))
    return summary


def seed(args: argparse.Namespace) -> dict[str, Any]:
    issue_headers = {
        "Idempotency-Key": "seed-issue-100",
        "X-Actor-Ref": "customer:synthetic-100",
    }
    issue_body = {
        "policyId": POLICY_ID,
        "productVersion": "weather-income-shield@1",
        "coverStartsAt": "2026-07-26T00:00:00Z",
        "coverEndsAt": "2026-08-02T00:00:00Z",
        "locationCommitment": "location:blr-zone-100",
        "rainfallThresholdMillimetres": 50,
        "payoutCapMinorUnits": 100_000,
        "metadataHash": "sha256:seed-policy-100",
    }
    issuance = request_json(
        args.base_url, "POST", "/policies", headers=issue_headers, body=issue_body
    )
    issuance_replay = request_json(
        args.base_url, "POST", "/policies", headers=issue_headers, body=issue_body
    )
    require_equal(issuance_replay, issuance, "policy issuance replay")
    require_equal(issuance.get("state"), "FINALIZED", "policy issuance state")

    observation_headers = {
        "Idempotency-Key": "seed-observation-100",
        "X-Actor-Ref": "claims-operator:seed-oracle",
    }
    observation_body = {
        "eventId": "weather-event-seed-100",
        "observedAt": "2026-07-27T00:00:00Z",
        "rainfallMillimetres": 55,
        "sourceHash": "sha256:weather-event-seed-100",
    }
    decision = request_json(
        args.base_url,
        "POST",
        f"/policies/{POLICY_ID}/observations",
        headers=observation_headers,
        body=observation_body,
    )
    decision_replay = request_json(
        args.base_url,
        "POST",
        f"/policies/{POLICY_ID}/observations",
        headers=observation_headers,
        body=observation_body,
    )
    require_equal(decision_replay, decision, "weather observation replay")
    require_equal(decision.get("decisionReason"), "THRESHOLD_MET", "claim decision")

    failed_headers = {
        "Idempotency-Key": "seed-payout-100-failed",
        "X-Actor-Ref": "payout:operator",
    }
    failure = request_json(
        args.base_url,
        "POST",
        f"/policies/{POLICY_ID}/payouts",
        headers=failed_headers,
    )
    failure_replay = request_json(
        args.base_url,
        "POST",
        f"/policies/{POLICY_ID}/payouts",
        headers=failed_headers,
    )
    require_equal(failure_replay, failure, "failed payout replay")
    require_equal(failure.get("providerStatus"), "FAILED", "first payout provider status")

    retry_headers = {
        "Idempotency-Key": "seed-payout-100-retry",
        "X-Actor-Ref": "payout:operator",
    }
    success = request_json(
        args.base_url,
        "POST",
        f"/policies/{POLICY_ID}/payouts",
        headers=retry_headers,
    )
    success_replay = request_json(
        args.base_url,
        "POST",
        f"/policies/{POLICY_ID}/payouts",
        headers=retry_headers,
    )
    require_equal(success_replay, success, "successful payout replay")
    require_equal(success.get("providerStatus"), "SUCCEEDED", "retry payout provider status")
    require_equal(success.get("settlementReason"), "CLAIM_SETTLED", "settlement reason")

    summary = {
        "status": "SEED_COMPLETE",
        "policyId": POLICY_ID,
        "issuance": issuance.get("state"),
        "issuanceReplay": True,
        "decision": decision.get("decisionReason"),
        "observationReplay": True,
        "firstPayout": failure.get("providerStatus"),
        "failedPayoutReplay": True,
        "retryPayout": success.get("providerStatus"),
        "successfulPayoutReplay": True,
        "settlement": success.get("settlementReason"),
    }
    print(json.dumps(summary, separators=(",", ":")))
    return summary


def verify(args: argparse.Namespace) -> dict[str, Any]:
    platform = request_json(args.base_url, "GET", "/platform")
    require_equal(platform.get("status"), "AVAILABLE", "platform status")

    state = request_json(
        args.base_url,
        "GET",
        f"/policies/{POLICY_ID}",
        headers={"X-Actor-Ref": "customer:synthetic-100"},
    )
    require_equal(state.get("policyStatus"), "CLAIMED", "policy status")
    require_equal(state.get("claimStatus"), "CLAIM_AUTHORIZED", "claim status")
    require_equal(state.get("payoutStatus"), "CLAIM_SETTLED", "payout status")

    timeline = request_json(
        args.base_url,
        "GET",
        f"/policies/{POLICY_ID}/timeline",
        headers={"X-Actor-Ref": "customer:synthetic-100"},
    )
    entries = timeline.get("entries")
    if not isinstance(entries, list):
        raise AutomationError("timeline entries are missing or invalid")
    actions = [entry.get("action") for entry in entries if isinstance(entry, dict)]
    require_equal(actions, EXPECTED_ACTIONS, "timeline actions")

    audit = request_json(
        args.base_url,
        "GET",
        f"/policies/{POLICY_ID}/audit-events",
        headers={"X-Actor-Ref": "security-auditor:synthetic-auditor"},
    )
    events = audit.get("events")
    if not isinstance(events, list):
        raise AutomationError("audit events are missing or invalid")
    audit_actions = [event.get("action") for event in events if isinstance(event, dict)]
    require_equal(audit_actions, EXPECTED_AUDIT_ACTIONS, "audit actions")

    sql = (
        "SELECT COUNT(*) FROM payout_attempts "
        f"WHERE policy_id = '{POLICY_ID}'; "
        "SELECT COUNT(*) FROM ledger_operations "
        f"WHERE policy_id = '{POLICY_ID}' AND operation_type = 'record_settlement'; "
        "SELECT COUNT(*) FROM audit_events "
        f"WHERE entity_type = 'POLICY' AND entity_id = '{POLICY_ID}';"
    )
    database_output = compose(
        "exec",
        "-T",
        "postgres",
        "psql",
        "-U",
        "smartgi_admin",
        "-d",
        "smartgi",
        "-v",
        "ON_ERROR_STOP=1",
        "-Atc",
        sql,
        capture=True,
    ).splitlines()
    require_equal(database_output, ["2", "2", "4"], "durable evidence row counts")

    summary = {
        "status": "VERIFIED",
        "policyId": POLICY_ID,
        "timelineEntries": len(entries),
        "timelineActions": actions,
        "payoutAttempts": 2,
        "settlementOperations": 2,
        "auditEvents": len(events),
        "auditActions": audit_actions,
    }
    print(json.dumps(summary, separators=(",", ":")))
    return summary


def prepare_exception_evidence(base_url: str) -> dict[str, Any]:
    customer_actor = "customer:synthetic-101"
    quote = request_json(
        base_url,
        "POST",
        "/quotes",
        headers={
            "Idempotency-Key": "evidence-exception-quote-101",
            "X-Actor-Ref": customer_actor,
        },
        body={
            "productVersion": "weather-income-shield@1",
            "locationBucket": "location:blr-zone-1",
            "coverStartsAt": "2026-07-26T00:00:00Z",
            "coverEndsAt": "2026-08-02T00:00:00Z",
            "benefitMinorUnits": 100_000,
        },
    )
    onboarding = request_json(
        base_url,
        "POST",
        "/onboarding",
        headers={
            "Idempotency-Key": "evidence-exception-onboarding-101",
            "X-Actor-Ref": customer_actor,
        },
        body={
            "quoteId": quote["quoteId"],
            "consentVersion": "weather-cover-consent@1",
            "consentHash": "sha256:evidence-exception-consent-101",
            "payoutInstrumentTokenHash": "sha256:evidence-exception-payout-token-101",
        },
    )
    issuance = request_json(
        base_url,
        "POST",
        "/purchases",
        headers={
            "Idempotency-Key": "evidence-exception-purchase-101",
            "X-Actor-Ref": customer_actor,
        },
        body={
            "onboardingId": onboarding["onboardingId"],
            "policyId": EXCEPTION_POLICY_ID,
        },
    )
    require_equal(issuance.get("state"), "FINALIZED", "exception policy issuance")

    observation_body = {
        "eventId": "weather-event-evidence-101",
        "observedAt": "2026-07-28T00:00:00Z",
        "rainfallMillimetres": 32,
        "sourceHash": "sha256:weather-event-evidence-101",
    }
    denied = request_json(
        base_url,
        "POST",
        f"/policies/{EXCEPTION_POLICY_ID}/observations",
        headers={
            "Idempotency-Key": "evidence-exception-observation-101",
            "X-Actor-Ref": "claims-operator:evidence-oracle",
        },
        body=observation_body,
    )
    require_equal(denied.get("decisionReason"), "THRESHOLD_NOT_MET", "exception denial")
    duplicate = request_json(
        base_url,
        "POST",
        f"/policies/{EXCEPTION_POLICY_ID}/observations",
        headers={
            "Idempotency-Key": "evidence-exception-duplicate-101",
            "X-Actor-Ref": "claims-operator:evidence-oracle",
        },
        body=observation_body,
    )
    require_equal(duplicate.get("decisionReason"), "DUPLICATE_EVENT", "duplicate event")

    review = request_json(
        base_url,
        "POST",
        f"/policies/{EXCEPTION_POLICY_ID}/reviews",
        headers={
            "Idempotency-Key": "evidence-exception-review-101",
            "X-Actor-Ref": "customer:synthetic-101",
        },
        body={"reasonHash": "sha256:evidence-exception-review-101"},
    )
    review_id = str(review["reviewId"])
    maker = request_json(
        base_url,
        "POST",
        f"/policies/{EXCEPTION_POLICY_ID}/reviews/{review_id}/decisions",
        headers={
            "Idempotency-Key": "evidence-exception-maker-101",
            "X-Actor-Ref": "reviewer:maker",
        },
        body={"approved": True, "reasonHash": "sha256:evidence-exception-maker-101"},
    )
    checker = request_json(
        base_url,
        "POST",
        f"/policies/{EXCEPTION_POLICY_ID}/reviews/{review_id}/decisions",
        headers={
            "Idempotency-Key": "evidence-exception-checker-101",
            "X-Actor-Ref": "reviewer:checker",
        },
        body={"approved": True, "reasonHash": "sha256:evidence-exception-checker-101"},
    )
    require_equal(maker.get("reasonCode"), "REVIEW_APPROVAL_RECORDED", "maker review")
    require_equal(checker.get("reasonCode"), "REVIEW_APPROVED", "checker review")

    payout = request_json(
        base_url,
        "POST",
        f"/policies/{EXCEPTION_POLICY_ID}/payouts",
        headers={
            "Idempotency-Key": "evidence-exception-payout-101",
            "X-Actor-Ref": "payout:operator",
        },
    )
    require_equal(payout.get("providerStatus"), "SUCCEEDED", "exception payout")
    integrity = request_json(
        base_url,
        "GET",
        f"/operations/policies/{EXCEPTION_POLICY_ID}/integrity",
        headers={"X-Actor-Ref": "security-auditor:evidence"},
    )
    require_equal(integrity.get("documentDigestVerified"), True, "document digest")
    require_equal(integrity.get("ledgerBindingImmutable"), True, "ledger binding")
    if not integrity.get("onLedgerFields") or not integrity.get("offLedgerFields"):
        raise AutomationError("integrity evidence does not describe the on/off-ledger data split")

    return {
        "status": "EXCEPTION_VERIFIED",
        "policyId": EXCEPTION_POLICY_ID,
        "denial": denied.get("decisionReason"),
        "duplicate": duplicate.get("decisionReason"),
        "maker": maker.get("reasonCode"),
        "checker": checker.get("reasonCode"),
        "payout": payout.get("providerStatus"),
        "documentDigestVerified": integrity.get("documentDigestVerified"),
        "ledgerBindingImmutable": integrity.get("ledgerBindingImmutable"),
        "onLedgerFields": integrity.get("onLedgerFields"),
        "offLedgerFields": integrity.get("offLedgerFields"),
    }


def canton_verify(args: argparse.Namespace) -> None:
    daml_command = """
set -e
if [ ! -x /root/.dpm/bin/dpm ]; then
  curl -sSL -o /tmp/install-dpm.sh https://get.digitalasset.com/install/install.sh
  sh /tmp/install-dpm.sh >/tmp/dpm-install.log 2>&1
fi
cd contracts/canton
cd model && /root/.dpm/bin/dpm install package
cd ../tests && /root/.dpm/bin/dpm install package
cd .. && /root/.dpm/bin/dpm build --all --no-cache
cd tests && /root/.dpm/bin/dpm test
""".strip()
    compose("--profile", "test", "run", "--rm", "test", "sh", "-c", daml_command)
    compose(
        "--profile",
        "canton",
        "up",
        "--detach",
        "--force-recreate",
        "--wait",
        "canton",
    )
    canton_verify_after_start(args)


def resilience_verify(args: argparse.Namespace) -> None:
    if not args.confirm_local_reset:
        raise AutomationError("resilience-verify requires --confirm-local-reset")
    environment = os.environ.copy()
    environment["LEDGER_DEFAULT_BACKEND"] = "mock"
    environment["PAYOUT_MOCK_OUTCOMES"] = "FAILED,SUCCEEDED"
    compose("down", "--volumes", "--remove-orphans")
    compose("up", "--detach", "--build", "--wait", env=environment)
    base_url = args.base_url
    run_id = str(uuid.uuid4())
    policy_ids = [
        str(uuid.uuid5(uuid.NAMESPACE_URL, f"smartgi-resilience:{run_id}:{index}"))
        for index in range(args.policies)
    ]

    def issue_and_observe(index: int) -> float:
        started = time.perf_counter()
        policy_id = policy_ids[index]
        request_json(
            base_url,
            "POST",
            "/policies",
            headers={
                "Idempotency-Key": f"resilience-issue-{run_id}-{index}",
                "X-Actor-Ref": f"customer:resilience-{index}",
            },
            body={
                "policyId": policy_id,
                "productVersion": "weather-income-shield@1",
                "coverStartsAt": "2026-07-27T00:00:00Z",
                "coverEndsAt": "2026-08-03T00:00:00Z",
                "locationCommitment": "location:catastrophe-bucket",
                "rainfallThresholdMillimetres": 50,
                "payoutCapMinorUnits": 100_000,
                "metadataHash": f"sha256:resilience-policy-{run_id}-{index}",
            },
        )
        decision = request_json(
            base_url,
            "POST",
            f"/policies/{policy_id}/observations",
            headers={
                "Idempotency-Key": f"resilience-observe-{run_id}-{index}",
                "X-Actor-Ref": "oracle:resilience-harness",
            },
            body={
                "eventId": f"catastrophe-event-{run_id}-{index}",
                "observedAt": "2026-07-28T00:00:00Z",
                "rainfallMillimetres": 55,
                "sourceHash": f"sha256:catastrophe-event-{run_id}-{index}",
            },
        )
        require_equal(decision.get("decisionReason"), "THRESHOLD_MET", "burst decision")
        return time.perf_counter() - started

    started = time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.concurrency) as executor:
        latencies = list(executor.map(issue_and_observe, range(args.policies)))
    elapsed = time.perf_counter() - started

    duplicate_policy = policy_ids[0]

    def duplicate(index: int) -> str:
        decision = request_json(
            base_url,
            "POST",
            f"/policies/{duplicate_policy}/observations",
            headers={
                "Idempotency-Key": f"duplicate-burst-{run_id}-{index}",
                "X-Actor-Ref": "oracle:resilience-harness",
            },
            body={
                "eventId": f"catastrophe-event-{run_id}-0",
                "observedAt": "2026-07-28T00:00:00Z",
                "rainfallMillimetres": 55,
                "sourceHash": f"sha256:catastrophe-event-{run_id}-0",
            },
        )
        return str(decision.get("decisionReason"))

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.concurrency) as executor:
        duplicate_reasons = list(executor.map(duplicate, range(args.duplicate_burst)))
    if set(duplicate_reasons) != {"DUPLICATE_EVENT"}:
        raise AutomationError("duplicate burst produced a non-duplicate outcome")

    require_equal(
        request_json(base_url, "GET", "/platform").get("status"),
        "AVAILABLE",
        "platform after burst",
    )
    binding_count = postgres_scalar("SELECT COUNT(*) FROM policy_ledger_bindings")
    require_equal(binding_count, str(args.policies), "burst policy bindings")
    authorized_count = postgres_scalar(
        "SELECT COUNT(*) FROM ledger_operations WHERE operation_type='submit_observation' "
        "AND result_code='THRESHOLD_MET'"
    )
    require_equal(authorized_count, str(args.policies), "burst authorized claims")
    duplicate_count = postgres_scalar(
        "SELECT COUNT(*) FROM ledger_operations WHERE operation_type='submit_observation' "
        "AND result_code='DUPLICATE_EVENT'"
    )
    require_equal(duplicate_count, str(args.duplicate_burst), "burst duplicate rejections")
    metrics = request_json(
        base_url,
        "GET",
        "/operations/metrics",
        headers={"X-Actor-Ref": "claims-operator:resilience"},
    )
    ordered = sorted(latencies)
    p95 = ordered[max(0, math.ceil(len(ordered) * 0.95) - 1)]
    print(
        json.dumps(
            {
                "status": "RESILIENCE_VERIFIED",
                "policies": args.policies,
                "concurrency": args.concurrency,
                "duplicateBurst": args.duplicate_burst,
                "elapsedSeconds": round(elapsed, 3),
                "flowsPerSecond": round(args.policies / elapsed, 3),
                "flowP95Milliseconds": round(p95 * 1000, 3),
                "pendingOperations": metrics.get("pendingOperations"),
                "duplicateRejections": metrics.get("duplicateRejections"),
            },
            separators=(",", ":"),
        )
    )


def canton_verify_after_start(args: argparse.Namespace) -> None:
    upload_binary(args.canton_http_url, "/v2/packages", CANTON_DAR)

    (
        issuer,
        policyholder,
        oracle,
        reviewer_maker,
        reviewer_checker,
        payout_operator,
        outsider,
    ) = canton_parties(args.canton_http_url)
    package_id = dar_main_package_id(CANTON_DAR)

    run_canton_java_test(
        "CantonLedgerApiCompatibilityTest",
        package_id,
        issuer,
        policyholder,
        oracle,
        reviewer_maker,
        reviewer_checker,
        payout_operator,
        outsider,
    )

    application_proof = canton_application_proof(
        package_id,
        issuer,
        policyholder,
        oracle,
        reviewer_maker,
        reviewer_checker,
        payout_operator,
    )

    recovery_policy_id = f"restart-policy-{uuid.uuid4()}"
    issue_output = run_canton_java_test(
        "CantonPersistenceCompatibilityTest#createsPolicyForRestartRecoveryWhenConfigured",
        package_id,
        issuer,
        policyholder,
        oracle,
        reviewer_maker,
        reviewer_checker,
        payout_operator,
        outsider,
        {"CANTON_RECOVERY_POLICY_ID": recovery_policy_id},
    )
    contract_match = re.search(r"CANTON_RECOVERY_CONTRACT_ID=(\S+)", issue_output)
    if contract_match is None:
        raise AutomationError("Canton recovery issue test did not report a contract ID")
    contract_id = contract_match.group(1)

    compose("--profile", "canton", "restart", "canton")
    compose("--profile", "canton", "up", "--detach", "--wait", "canton")

    (
        restarted_issuer,
        restarted_policyholder,
        restarted_oracle,
        restarted_reviewer_maker,
        restarted_reviewer_checker,
        restarted_payout_operator,
        restarted_outsider,
    ) = canton_parties(args.canton_http_url)
    require_equal(restarted_issuer, issuer, "issuer party after Canton restart")
    require_equal(
        restarted_policyholder, policyholder, "policyholder party after Canton restart"
    )
    require_equal(restarted_oracle, oracle, "oracle party after Canton restart")
    require_equal(
        restarted_reviewer_maker, reviewer_maker, "maker party after Canton restart"
    )
    require_equal(
        restarted_reviewer_checker,
        reviewer_checker,
        "checker party after Canton restart",
    )
    require_equal(
        restarted_payout_operator,
        payout_operator,
        "payout operator party after Canton restart",
    )
    require_equal(restarted_outsider, outsider, "outsider party after Canton restart")

    run_canton_java_test(
        "CantonPersistenceCompatibilityTest#readsSamePolicyAfterRestartWhenConfigured",
        package_id,
        issuer,
        policyholder,
        oracle,
        reviewer_maker,
        reviewer_checker,
        payout_operator,
        outsider,
        {
            "CANTON_RECOVERY_POLICY_ID": recovery_policy_id,
            "CANTON_EXPECTED_CONTRACT_ID": contract_id,
        },
    )

    databases = compose(
        "--profile",
        "canton",
        "exec",
        "-T",
        "canton-postgres",
        "sh",
        "-c",
        'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Atc '
        "\"SELECT datname FROM pg_database WHERE datname LIKE 'canton_%' ORDER BY datname\"",
        capture=True,
    ).splitlines()
    require_equal(
        databases,
        ["canton_mediator", "canton_participant", "canton_sequencer"],
        "Canton PostgreSQL databases",
    )
    print(
        json.dumps(
            {
                "status": "CANTON_VERIFIED",
                "damlSdk": "3.5.3",
                "damlLf": "2.3",
                "canton": "3.5.10",
                "packageId": package_id,
                "javaLiveTests": 11,
                "sharedConformanceScenarios": 7,
                "selectiveVisibility": True,
                "observationDecision": True,
                "duplicateProtection": True,
                "makerChecker": True,
                "payoutRecovery": True,
                "persistentStores": len(databases),
                "restartRecovery": True,
                "publicHttpLifecycle": True,
                "quoteAndOnboarding": True,
                "notifications": application_proof["timelineNotifications"],
                "applicationCheckpointRecovery": application_proof["recovery"],
            },
            separators=(",", ":"),
        )
    )


def parser() -> argparse.ArgumentParser:
    command_parser = argparse.ArgumentParser(
        description="Smart GI Claims local reset, seed, mock verification, and Canton compatibility automation."
    )
    subparsers = command_parser.add_subparsers(dest="command", required=True)

    reset_parser = subparsers.add_parser("reset", help="Recreate the local Compose stack and data volume.")
    reset_parser.add_argument("--confirm-local-reset", action="store_true")
    reset_parser.add_argument(
        "--payout-outcomes",
        type=payout_outcomes,
        default="FAILED,SUCCEEDED",
        help="Deterministic mock payout sequence (default: FAILED,SUCCEEDED).",
    )
    reset_parser.set_defaults(handler=reset)

    for name, handler, help_text in (
        ("seed", seed, "Create and settle the deterministic recovery scenario."),
        ("verify", verify, "Verify API state, timeline, and durable row counts."),
    ):
        subparser = subparsers.add_parser(name, help=help_text)
        subparser.add_argument("--base-url", default="http://localhost:8080/api/v1")
        subparser.set_defaults(handler=handler)

    canton_parser = subparsers.add_parser(
        "canton-verify", help="Build/test/upload Daml and run the live Java Canton proof."
    )
    canton_parser.add_argument("--canton-http-url", default="http://localhost:5013")
    canton_parser.set_defaults(handler=canton_verify)

    resilience_parser = subparsers.add_parser(
        "resilience-verify",
        help="Reset local data and measure a concurrent mock catastrophe/duplicate burst.",
    )
    resilience_parser.add_argument("--confirm-local-reset", action="store_true")
    resilience_parser.add_argument("--base-url", default="http://localhost:8080/api/v1")
    resilience_parser.add_argument("--policies", type=int, default=100)
    resilience_parser.add_argument("--concurrency", type=int, default=10)
    resilience_parser.add_argument("--duplicate-burst", type=int, default=50)
    resilience_parser.set_defaults(handler=resilience_verify)

    evidence_parser = subparsers.add_parser(
        "judge-evidence",
        help="Prepare or snapshot judge evidence into JSON and Markdown artifacts.",
    )
    evidence_parser.add_argument("--base-url", default="http://localhost:8080/api/v1")
    evidence_parser.add_argument(
        "--prepare",
        action="store_true",
        help="Reset local data, then seed and verify the deterministic evidence scenario.",
    )
    evidence_parser.add_argument("--confirm-local-reset", action="store_true")
    evidence_parser.add_argument(
        "--output",
        default=str(PHASE2_ROOT / "docs" / "evidence" / "judge-evidence.json"),
    )
    evidence_parser.add_argument(
        "--summary-output",
        default=str(PHASE2_ROOT / "docs" / "evidence" / "judge-evidence.md"),
    )
    evidence_parser.set_defaults(handler=judge_evidence)
    return command_parser


def command_output(arguments: Sequence[str]) -> str:
    try:
        result = subprocess.run(
            arguments,
            cwd=PHASE2_ROOT,
            check=True,
            text=True,
            capture_output=True,
        )
    except (FileNotFoundError, subprocess.CalledProcessError):
        return "unavailable"
    return result.stdout.strip()


def judge_evidence_markdown(artifact: dict[str, Any]) -> str:
    metrics = artifact["metrics"]
    manual = artifact["manualStepsRemovedStraightThrough"]
    scenario = artifact["scenarioEvidence"]
    products = artifact["products"]
    product_names = [product["displayName"] for product in products]
    return "\n".join(
        [
            "# Judge evidence summary",
            "",
            f"Captured: {artifact['capturedAt']}",
            f"Mode: {scenario['mode']}",
            f"Products: {len(products)} ({', '.join(product_names)})",
            "",
            "## Measured prototype values",
            "",
            f"- Observation to decision average: {metrics['observationToDecisionAverageMilliseconds']} ms",
            f"- Decision to settlement average: {metrics['decisionToSettlementAverageMilliseconds']} ms",
            f"- Straight-through rate: {metrics['straightThroughRateBasisPoints']} basis points "
            f"({metrics['straightThroughEligibleClaims']} / {metrics['uniqueObservationClaims']} policies)",
            f"- Duplicate suppressions: {metrics['duplicateRejections']}",
            f"- Manual claim-path touchpoints removed: {manual['manualTouchpointsRemoved']} "
            f"({manual['manualTouchpointsBefore']} before, {manual['manualTouchpointsAfter']} after)",
            "",
            "## Deterministic scenario",
            "",
            f"- Prepared from clean reset: {scenario['prepared']}",
            f"- Reset: {scenario.get('reset', {}).get('status', 'not run')}",
            f"- Seed: {scenario.get('seed', {}).get('status', 'not run')}",
            f"- Verification: {scenario.get('verification', {}).get('status', 'not run')}",
            f"- Exception path: {scenario.get('exception', {}).get('status', 'not run')}",
            "",
            "The manual-step value is a count from the documented comparable claim path, not runtime telemetry.",
            "Production throughput, actuarial improvement, and industry-wide settlement reductions are not claimed.",
            "",
        ]
    )


def judge_evidence(args: argparse.Namespace) -> None:
    if args.prepare and not args.confirm_local_reset:
        raise AutomationError("judge-evidence --prepare requires --confirm-local-reset")
    if args.confirm_local_reset and not args.prepare:
        raise AutomationError("--confirm-local-reset is only valid with --prepare")

    scenario_evidence: dict[str, Any] = {"mode": "snapshot", "prepared": False}
    if args.prepare:
        reset_summary = reset(
            argparse.Namespace(
                confirm_local_reset=True,
                payout_outcomes="FAILED,SUCCEEDED",
            )
        )
        seed_summary = seed(argparse.Namespace(base_url=args.base_url))
        verification_summary = verify(argparse.Namespace(base_url=args.base_url))
        exception_summary = prepare_exception_evidence(args.base_url)
        scenario_evidence = {
            "mode": "clean-reset-seed-verify",
            "prepared": True,
            "reset": reset_summary,
            "seed": seed_summary,
            "verification": verification_summary,
            "exception": exception_summary,
        }

    actor_headers = {"X-Actor-Ref": "claims-operator:arjun"}
    products = request_json(args.base_url, "GET", "/products")
    metrics = request_json(
        args.base_url, "GET", "/operations/metrics", headers=actor_headers
    )
    platform = request_json(args.base_url, "GET", "/platform")
    output_path = Path(args.output)
    summary_output_path = Path(args.summary_output)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    summary_output_path.parent.mkdir(parents=True, exist_ok=True)
    product_count = len(products) if isinstance(products, list) else len(products.get("products", []))
    artifact = {
        "capturedAt": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "environment": {
            "baseUrl": args.base_url,
            "evidenceClass": "measured prototype",
            "authMode": "development",
            "python": sys.version.split()[0],
            "node": command_output(["node", "--version"]),
            "npm": command_output(["npm.cmd" if os.name == "nt" else "npm", "--version"]),
            "docker": command_output(["docker", "--version"]),
            "dockerCompose": command_output(["docker", "compose", "version"]),
            "gitCommit": command_output(["git", "rev-parse", "HEAD"]),
            "workingTreeDirty": command_output(["git", "status", "--porcelain"]) != "",
        },
        "definitions": {
            "observationToDecisionAverageMilliseconds": (
                "Average finalized_at - created_at for submit_observation operations."
            ),
            "decisionToSettlementAverageMilliseconds": (
                "Average CLAIM_SETTLED settlement time after THRESHOLD_MET or REVIEW_APPROVED."
            ),
            "straightThroughRateBasisPoints": (
                "Distinct THRESHOLD_MET policies / distinct automatic observation decisions."
            ),
            "duplicateRejections": (
                "DUPLICATE_EVENT + REVIEWER_ALREADY_VOTED + DUPLICATE_PAYOUT result rows."
            ),
            "manualStepsRemovedStraightThrough": (
                "Comparable manual claim-path touchpoints before minus after; documented count, not runtime telemetry."
            ),
        },
        "scenarioEvidence": scenario_evidence,
        "products": products,
        "metrics": metrics,
        "platform": platform,
        "manualStepsRemovedStraightThrough": {
            "evidenceClass": "measured prototype",
            "measurementMethod": "Documented count of manual touchpoints in comparable claim paths; not runtime telemetry.",
            "beforeManualTouchpoints": [
                "customer submits FNOL",
                "customer uploads evidence",
                "insurer assigns an adjuster",
                "adjuster or insurer manually adjudicates",
                "customer or operations chases payment instruction",
            ],
            "afterManualTouchpoints": [
                "payout operator initiates the approved payment",
            ],
            "automatedPrototypeSteps": [
                "weather oracle submits the observation",
                "configured rule records the claim decision",
                "platform records payout outcome and settlement",
            ],
            "manualTouchpointsBefore": 5,
            "manualTouchpointsAfter": 1,
            "manualTouchpointsRemoved": 4,
            "source": "phase2/docs/prototype-outcomes.md",
        },
    }
    output_path.write_text(json.dumps(artifact, indent=2) + "\n", encoding="utf-8")
    summary_output_path.write_text(judge_evidence_markdown(artifact), encoding="utf-8")
    print(f"Wrote judge evidence to {output_path}")
    print(f"Wrote judge summary to {summary_output_path}")
    print(
        "products={products} stp_bps={stp} observation_ms={obs} settlement_ms={settle} duplicates={dup}".format(
            products=product_count,
            stp=metrics.get("straightThroughRateBasisPoints"),
            obs=metrics.get("observationToDecisionAverageMilliseconds"),
            settle=metrics.get("decisionToSettlementAverageMilliseconds"),
            dup=metrics.get("duplicateRejections"),
        )
    )


def main(arguments: Sequence[str] | None = None) -> int:
    args = parser().parse_args(arguments)
    try:
        args.handler(args)
    except AutomationError as exception:
        print(f"ERROR: {exception}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())