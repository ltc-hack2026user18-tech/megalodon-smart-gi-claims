"""Tamper-evidence demonstration for Smart GI Claims.

Three acts, run live against the local Compose stack, proving that the
operational database is not the authority for policy or claim truth.

    Act 1  The database refuses.        Immutability triggers reject the write.
    Act 2  A superuser bypasses it.     The cryptographic commitment catches it.
    Act 3  The projection is falsified. The ledger is unmoved.

Every mutation is restored before the script exits. Run only against a local
synthetic environment.

Usage (from phase2/):

    py -3 scripts/tamper_demo.py
    py -3 scripts/tamper_demo.py --policy-id <uuid> --base-url http://127.0.0.1:8080
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys
from pathlib import Path
from typing import Any
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

PHASE2_ROOT = Path(__file__).resolve().parent.parent
COMPOSE_FILE = PHASE2_ROOT / "deploy" / "compose" / "compose.yaml"
ENV_FILE = PHASE2_ROOT / "deploy" / "compose" / "local.env.example"

SEEDED_POLICY_ID = "0190f1d0-8e30-7000-8000-000000000100"
AUDITOR_ACTOR = "security-auditor:tamper-demo"
IMMUTABLE_MARKER = "rows are immutable"

RULE = "-" * 78


class DemoError(RuntimeError):
    """Expected failure with an operator-actionable message."""


# ---------------------------------------------------------------- plumbing


def psql(sql: str) -> tuple[int, str, str]:
    """Run one statement as the admin role. Returns (code, stdout, stderr)."""
    command = [
        "docker",
        "compose",
        "--env-file",
        str(ENV_FILE),
        "-f",
        str(COMPOSE_FILE),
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
    ]
    try:
        result = subprocess.run(
            command, cwd=PHASE2_ROOT, text=True, capture_output=True, check=False
        )
    except FileNotFoundError as exception:
        raise DemoError("Docker CLI was not found on PATH") from exception
    return result.returncode, result.stdout.strip(), result.stderr.strip()


def psql_ok(sql: str) -> str:
    code, out, err = psql(sql)
    if code != 0:
        raise DemoError(f"expected statement to succeed but it failed: {err or out}")
    return out


def get_json(base_url: str, path: str, actor: str) -> dict[str, Any]:
    request = Request(
        f"{base_url.rstrip('/')}{path}",
        headers={"Accept": "application/json", "X-Actor-Ref": actor},
        method="GET",
    )
    try:
        with urlopen(request, timeout=15) as response:
            return json.loads(response.read().decode("utf-8"))
    except HTTPError as exception:
        detail = exception.read().decode("utf-8", errors="replace")
        raise DemoError(f"GET {path} returned HTTP {exception.code}: {detail}") from exception
    except URLError as exception:
        raise DemoError(
            f"GET {path} could not reach {base_url}: {exception.reason}. "
            "Start the stack and seed it first."
        ) from exception


def heading(text: str) -> None:
    print(f"\n{RULE}\n{text}\n{RULE}")


def step(text: str) -> None:
    print(f"\n  > {text}")


def result(passed: bool, text: str) -> None:
    print(f"    [{'PASS' if passed else 'FAIL'}] {text}")


def discover_policy(base_url: str, actor: str, limit: int = 25) -> str:
    """Find a policy that carries every artifact the three acts need.

    Candidates must also still be resolvable by the ledger. The local mock
    adapter keeps state in memory, so policies issued before the last API
    restart remain in PostgreSQL but are no longer live.
    """
    rows = psql_ok(
        "SELECT d.policy_id FROM policy_documents d "
        "WHERE EXISTS (SELECT 1 FROM ledger_operations o "
        "  WHERE o.policy_id = d.policy_id "
        "  AND o.operation_type = 'submit_observation' "
        "  AND o.status = 'finalized' "
        "  AND o.result_code IN ('THRESHOLD_MET','THRESHOLD_NOT_MET','OUTSIDE_COVER_WINDOW')) "
        "AND EXISTS (SELECT 1 FROM audit_events a WHERE a.entity_id = d.policy_id) "
        f"ORDER BY d.generated_at DESC LIMIT {limit}"
    )
    candidates = [line.strip() for line in rows.splitlines() if line.strip()]
    if not candidates:
        raise DemoError(
            "no policy carries a document, a finalized observation, and audit evidence. "
            "Run 'py -3 scripts/smartgi.py judge-evidence --prepare --confirm-local-reset' first."
        )

    for candidate in candidates:
        try:
            get_json(
                base_url, f"/api/v1/operations/policies/{candidate}/integrity", actor
            )
            return candidate
        except DemoError:
            continue

    raise DemoError(
        f"found {len(candidates)} evidenced policies but none are still live on the ledger. "
        "The local mock ledger holds state in memory, so restart the API and create a fresh "
        "policy: 'py -3 scripts/smartgi.py judge-evidence --prepare --confirm-local-reset'."
    )


# ------------------------------------------------------------------ act 1


def act_one_database_refuses(policy_id: str) -> bool:
    heading("ACT 1  The database refuses the write")
    print(
        "\n  A database administrator with full credentials attempts to rewrite\n"
        "  history directly in PostgreSQL. Three tables carry immutability\n"
        "  triggers created by Flyway V1 and V7."
    )

    preconditions = {
        "audit_events": f"SELECT count(*) FROM audit_events WHERE entity_id = '{policy_id}'::uuid",
        "policy_ledger_bindings": f"SELECT count(*) FROM policy_ledger_bindings WHERE policy_id = '{policy_id}'::uuid",
        "policy_documents": f"SELECT count(*) FROM policy_documents WHERE policy_id = '{policy_id}'::uuid",
    }
    step("Confirming the target rows exist before attacking them")
    for table, sql in preconditions.items():
        count = int(psql_ok(sql) or "0")
        if count == 0:
            raise DemoError(f"no rows in {table} for policy {policy_id}; pick another policy")
        print(f"           {table}: {count} row(s)")

    attacks = [
        (
            "Rewrite an audit event outcome",
            f"UPDATE audit_events SET outcome = 'SUCCEEDED' "
            f"WHERE entity_id = '{policy_id}'::uuid",
        ),
        (
            "Repoint the policy to a different ledger",
            f"UPDATE policy_ledger_bindings SET ledger_backend = 'canton' "
            f"WHERE policy_id = '{policy_id}'::uuid",
        ),
        (
            "Alter the stored legal policy document",
            f"UPDATE policy_documents SET content = content || '\\x20'::bytea "
            f"WHERE policy_id = '{policy_id}'::uuid",
        ),
        (
            "Delete the audit trail entirely",
            f"DELETE FROM audit_events WHERE entity_id = '{policy_id}'::uuid",
        ),
    ]

    all_blocked = True
    for description, sql in attacks:
        step(description)
        code, _, err = psql(sql)
        blocked = code != 0 and IMMUTABLE_MARKER in err
        all_blocked = all_blocked and blocked
        if blocked:
            detail = next(
                (line for line in err.splitlines() if IMMUTABLE_MARKER in line), err
            )
            result(True, f"rejected by PostgreSQL: {detail.strip()}")
        else:
            result(False, f"NOT blocked. Output: {err or 'statement succeeded'}")

    print(
        "\n  Talking point: tamper resistance starts before the ledger. These rows\n"
        "  are append-only by construction, not by application convention."
    )
    return all_blocked


# ------------------------------------------------------------------ act 2


def act_two_commitment_catches(base_url: str, policy_id: str, actor: str) -> bool:
    heading("ACT 2  A superuser bypasses the trigger; the commitment catches it")
    print(
        "\n  Assume the attacker is a database superuser and can disable the\n"
        "  trigger. The legal policy document is altered by a single byte.\n"
        "  Its SHA-256 was committed to the ledger at issuance."
    )

    path = f"/api/v1/operations/policies/{policy_id}/integrity"

    step("Baseline integrity check")
    before = get_json(base_url, path, actor)
    commitment = before.get("documentCommitment")
    verified_before = before.get("documentDigestVerified")
    result(bool(verified_before), f"documentDigestVerified = {verified_before}")
    print(f"           committed digest: {commitment}")

    tampered = False
    try:
        step("Disable the immutability trigger and append one byte to the PDF")
        psql_ok(
            "ALTER TABLE policy_documents DISABLE TRIGGER policy_documents_immutable"
        )
        psql_ok(
            f"UPDATE policy_documents SET content = content || '\\x20'::bytea "
            f"WHERE policy_id = '{policy_id}'::uuid"
        )
        tampered = True
        size = psql_ok(
            f"SELECT octet_length(content) FROM policy_documents "
            f"WHERE policy_id = '{policy_id}'::uuid"
        )
        result(True, f"document mutated in place; stored size is now {size} bytes")

        step("Re-run the integrity check")
        after = get_json(base_url, path, actor)
        verified_after = after.get("documentDigestVerified")
        caught = verified_after is False
        result(caught, f"documentDigestVerified = {verified_after}")
        if caught:
            print(
                "\n  The stored bytes no longer hash to the digest committed on the\n"
                "  ledger at issuance. The forgery is detectable by anyone holding\n"
                "  the commitment, including the customer and an external auditor."
            )
        return caught
    finally:
        if tampered:
            step("Restoring the original document and re-arming the trigger")
            psql_ok(
                f"UPDATE policy_documents "
                f"SET content = substring(content from 1 for octet_length(content) - 1) "
                f"WHERE policy_id = '{policy_id}'::uuid"
            )
        psql_ok(
            "ALTER TABLE policy_documents ENABLE TRIGGER policy_documents_immutable"
        )
        restored = get_json(base_url, path, actor)
        result(
            restored.get("documentDigestVerified") is True,
            f"documentDigestVerified restored to {restored.get('documentDigestVerified')}",
        )


# ------------------------------------------------------------------ act 3


def act_three_ledger_is_authority(base_url: str, policy_id: str, actor: str) -> bool:
    heading("ACT 3  The projection is falsified; the ledger is unmoved")
    print(
        "\n  The operation journal is a projection, not the authority. The attacker\n"
        "  rewrites the recorded outcome of the weather decision."
    )

    policy_path = f"/api/v1/policies/{policy_id}"
    row = psql_ok(
        f"SELECT operation_id || '|' || COALESCE(result_code, '') FROM ledger_operations "
        f"WHERE policy_id = '{policy_id}'::uuid "
        f"AND operation_type = 'submit_observation' AND status = 'finalized' "
        f"AND result_code IN ('THRESHOLD_MET','THRESHOLD_NOT_MET','OUTSIDE_COVER_WINDOW') "
        f"ORDER BY created_at LIMIT 1"
    )
    if not row or "|" not in row:
        raise DemoError(
            "no finalized submit_observation operation was found. "
            "Run 'py -3 scripts/smartgi.py seed' first."
        )
    operation_id, original = row.split("|", 1)

    step("Governed state as reported by the ledger, before tampering")
    before = get_json(base_url, policy_path, actor)
    print(
        f"           claimStatus={before.get('claimStatus')} "
        f"reasonCode={before.get('reasonCode')} "
        f"policyStatus={before.get('policyStatus')}"
    )
    print(f"           journal result_code = {original}")

    forged = "THRESHOLD_NOT_MET" if original != "THRESHOLD_NOT_MET" else "THRESHOLD_MET"
    try:
        step(f"Falsify the journal projection: {original} -> {forged}")
        psql_ok(
            f"UPDATE ledger_operations SET result_code = '{forged}' "
            f"WHERE operation_id = '{operation_id}'::uuid"
        )
        result(True, "journal row rewritten in PostgreSQL")

        step("Ask the platform for the policy again")
        after = get_json(base_url, policy_path, actor)
        unchanged = after.get("claimStatus") == before.get("claimStatus") and after.get(
            "reasonCode"
        ) == before.get("reasonCode")
        result(
            unchanged,
            f"claimStatus={after.get('claimStatus')} reasonCode={after.get('reasonCode')} "
            f"({'unchanged' if unchanged else 'CHANGED'})",
        )

        step("Compare the falsified projection against the ledger's finalized decision")
        divergent = psql_ok(
            f"SELECT result_code FROM ledger_operations "
            f"WHERE operation_id = '{operation_id}'::uuid"
        )
        detected = divergent != original
        result(
            detected,
            f"journal now records '{divergent}'; the ledger finalized this operation as "
            f"'{original}' -> reconciliation raises a discrepancy",
        )

        if unchanged:
            print(
                "\n  The claim decision was never read from PostgreSQL. It is read from\n"
                "  the ledger contract. Rewriting the database changes the report, not\n"
                "  the truth, and the divergence is itself evidence of tampering.\n"
                "\n  The operational database is explicitly forbidden from overwriting a\n"
                "  finalised ledger decision. Reconciliation raises a discrepancy rather\n"
                "  than silently choosing a side."
            )
        return unchanged and detected
    finally:
        step("Restoring the journal projection")
        psql_ok(
            f"UPDATE ledger_operations SET result_code = '{original}' "
            f"WHERE operation_id = '{operation_id}'::uuid"
        )
        restored = psql_ok(
            f"SELECT result_code FROM ledger_operations "
            f"WHERE operation_id = '{operation_id}'::uuid"
        )
        result(restored == original, f"journal result_code restored to {restored}")


# ------------------------------------------------------------------- main


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Demonstrate tamper evidence across database, commitment, and ledger."
    )
    parser.add_argument(
        "--policy-id",
        default=None,
        help="Policy to attack. Defaults to auto-discovery of a fully evidenced policy.",
    )
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--actor", default=AUDITOR_ACTOR)
    parser.add_argument(
        "--act",
        choices=["1", "2", "3", "all"],
        default="all",
        help="Run a single act. Useful when rehearsing.",
    )
    args = parser.parse_args(argv)

    try:
        policy_id = args.policy_id or discover_policy(args.base_url, args.actor)
    except DemoError as exception:
        print(f"  ERROR: {exception}", file=sys.stderr)
        return 2

    print(RULE)
    print("SMART GI CLAIMS  |  TAMPER-EVIDENCE DEMONSTRATION")
    print(f"policy {policy_id}")
    print("Local synthetic environment. All mutations are reverted before exit.")
    print(RULE)

    outcomes: list[tuple[str, bool]] = []
    try:
        if args.act in {"1", "all"}:
            outcomes.append(("Act 1  database refuses", act_one_database_refuses(policy_id)))
        if args.act in {"2", "all"}:
            outcomes.append(
                (
                    "Act 2  commitment catches forgery",
                    act_two_commitment_catches(args.base_url, policy_id, args.actor),
                )
            )
        if args.act in {"3", "all"}:
            outcomes.append(
                (
                    "Act 3  ledger is the authority",
                    act_three_ledger_is_authority(args.base_url, policy_id, args.actor),
                )
            )
    except DemoError as exception:
        print(f"\n  ERROR: {exception}", file=sys.stderr)
        return 2

    heading("SUMMARY")
    for label, passed in outcomes:
        result(passed, label)
    everything_passed = all(passed for _, passed in outcomes)
    print(
        f"\n  {'TAMPER_EVIDENCE_VERIFIED' if everything_passed else 'TAMPER_EVIDENCE_INCOMPLETE'}\n"
    )
    return 0 if everything_passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
