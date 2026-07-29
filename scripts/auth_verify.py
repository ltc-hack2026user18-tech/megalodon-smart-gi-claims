"""Authorization verification for the publicly reachable demonstration profile.

Development mode trusts an `X-Actor-Ref` request header. That is convenient
locally and unacceptable on an internet-reachable service, because any caller
could assert any role.

This script proves the deployed profile refuses that, and that the same
authorization vocabulary still works when a properly signed session is
presented.

Usage:

    py -3 scripts/auth_verify.py --base-url http://127.0.0.1:8090 --passcode reboot2026
"""

from __future__ import annotations

import argparse
import json
import sys
from typing import Any
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

RULE = "-" * 78

PRIVILEGED_PATHS = [
    ("operations metrics", "/api/v1/operations/metrics"),
    ("operations work queue", "/api/v1/operations/work-items"),
]

PUBLIC_PATHS = [
    ("platform status", "/api/v1/platform"),
    ("product catalogue", "/api/v1/products"),
    ("demo persona list", "/api/v1/demo/personas"),
]


class VerificationError(RuntimeError):
    """A check could not be executed."""


def call(
    base_url: str,
    path: str,
    *,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    body: dict[str, Any] | None = None,
) -> tuple[int, str]:
    payload = None
    request_headers = {"Accept": "application/json", **(headers or {})}
    if body is not None:
        payload = json.dumps(body).encode("utf-8")
        request_headers["Content-Type"] = "application/json"
    request = Request(
        f"{base_url.rstrip('/')}{path}",
        data=payload,
        headers=request_headers,
        method=method,
    )
    try:
        with urlopen(request, timeout=15) as response:
            return response.status, response.read().decode("utf-8")
    except HTTPError as exception:
        return exception.code, exception.read().decode("utf-8", errors="replace")
    except URLError as exception:
        raise VerificationError(f"could not reach {base_url}: {exception.reason}") from exception


def check(label: str, passed: bool, detail: str) -> bool:
    print(f"  [{'PASS' if passed else 'FAIL'}] {label:<46} {detail}")
    return passed


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8090")
    parser.add_argument("--passcode", required=True)
    parser.add_argument("--persona", default="security-auditor")
    args = parser.parse_args(argv)

    print(RULE)
    print("SMART GI CLAIMS  |  DEMONSTRATION AUTHORIZATION VERIFICATION")
    print(f"target {args.base_url}")
    print(RULE)

    results: list[bool] = []
    try:
        print("\nAnonymous callers must not reach privileged operations")
        for label, path in PRIVILEGED_PATHS:
            status, _ = call(args.base_url, path)
            results.append(
                check(f"anonymous {label}", status == 401, f"HTTP {status}, expected 401")
            )

        print("\nA forged identity header must not grant authority")
        for label, path in PRIVILEGED_PATHS:
            status, _ = call(
                args.base_url, path, headers={"X-Actor-Ref": "security-auditor:audit"}
            )
            results.append(
                check(
                    f"header attack on {label}",
                    status == 401,
                    f"HTTP {status}, expected 401",
                )
            )
        status, _ = call(
            args.base_url,
            "/api/v1/policies",
            headers={"X-Actor-Ref": "platform-admin:admin"},
        )
        results.append(
            check("header attack on policy portfolio", status == 401, f"HTTP {status}, expected 401")
        )

        print("\nPublic surfaces remain reachable")
        for label, path in PUBLIC_PATHS:
            status, _ = call(args.base_url, path)
            results.append(check(label, status == 200, f"HTTP {status}, expected 200"))

        print("\nSession issuance is guarded")
        status, _ = call(
            args.base_url,
            "/api/v1/demo/sessions",
            method="POST",
            body={"personaId": args.persona, "passcode": "not-the-passcode"},
        )
        results.append(
            check("wrong passcode rejected", status == 403, f"HTTP {status}, expected 403")
        )
        status, _ = call(
            args.base_url,
            "/api/v1/demo/sessions",
            method="POST",
            body={"personaId": "root", "passcode": args.passcode},
        )
        results.append(
            check("unknown persona rejected", status == 403, f"HTTP {status}, expected 403")
        )

        print("\nA signed session grants exactly the server-assigned authority")
        status, payload = call(
            args.base_url,
            "/api/v1/demo/sessions",
            method="POST",
            body={"personaId": args.persona, "passcode": args.passcode},
        )
        if status != 201:
            results.append(check("session issued", False, f"HTTP {status}, expected 201"))
            raise VerificationError(f"could not obtain a session: HTTP {status} {payload}")
        session = json.loads(payload)
        token = session["token"]
        results.append(
            check(
                "session issued",
                True,
                f"actor {session['actorRef']} roles {session['roles']}",
            )
        )
        authorization = {"Authorization": f"Bearer {token}"}
        for label, path in PRIVILEGED_PATHS:
            status, _ = call(args.base_url, path, headers=authorization)
            results.append(
                check(f"signed {label}", status == 200, f"HTTP {status}, expected 200")
            )

        print("\nTampered and malformed tokens are refused")
        tampered = token[:-4] + ("aaaa" if not token.endswith("aaaa") else "bbbb")
        status, _ = call(
            args.base_url,
            PRIVILEGED_PATHS[0][1],
            headers={"Authorization": f"Bearer {tampered}"},
        )
        results.append(
            check("tampered signature refused", status == 401, f"HTTP {status}, expected 401")
        )
        status, _ = call(
            args.base_url,
            PRIVILEGED_PATHS[0][1],
            headers={"Authorization": "Bearer not-a-token"},
        )
        results.append(
            check("malformed token refused", status == 401, f"HTTP {status}, expected 401")
        )

        print("\nRoles are scoped, not universal")
        status, payload = call(
            args.base_url,
            "/api/v1/demo/sessions",
            method="POST",
            body={"personaId": "meera", "passcode": args.passcode},
        )
        customer_token = json.loads(payload)["token"]
        status, _ = call(
            args.base_url,
            "/api/v1/operations/metrics",
            headers={"Authorization": f"Bearer {customer_token}"},
        )
        results.append(
            check(
                "customer refused operations metrics",
                status == 403,
                f"HTTP {status}, expected 403",
            )
        )
    except VerificationError as exception:
        print(f"\n  ERROR: {exception}", file=sys.stderr)
        return 2

    print(f"\n{RULE}")
    passed = sum(1 for result in results if result)
    everything = passed == len(results)
    print(f"  {passed}/{len(results)} checks passed")
    print(f"  {'AUTHORIZATION_VERIFIED' if everything else 'AUTHORIZATION_INCOMPLETE'}\n")
    return 0 if everything else 1


if __name__ == "__main__":
    raise SystemExit(main())
