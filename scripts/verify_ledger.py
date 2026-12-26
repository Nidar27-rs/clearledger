"""
Optional lightweight Python verification CLI for ClearLedger.
Logs in as the demo administrator, fetches the ledger invariant summary,
runs reconciliation, and prints a concise JSON/text audit report.
Uses only the Python standard library (zero extra pip installs required).
"""

import json
import os
import sys
import urllib.error
import urllib.request

BASE_URL = os.environ.get("CLEARLEDGER_API_URL", "http://localhost:8080/api")
ADMIN_EMAIL = os.environ.get("CLEARLEDGER_ADMIN_EMAIL", "admin@clearledger.bank")
ADMIN_PASSWORD = os.environ.get("CLEARLEDGER_ADMIN_PASSWORD", "Admin@2026!")


def request(path: str, method: str = "GET", body: dict | None = None, token: str | None = None):
    data = json.dumps(body).encode("utf-8") if body is not None else None
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(f"{BASE_URL}{path}", data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=15) as resp:
        return json.loads(resp.read().decode("utf-8"))


def main() -> int:
    try:
        auth = request("/auth/login", "POST", {"email": ADMIN_EMAIL, "password": ADMIN_PASSWORD})
        token = auth["token"]
        ledger = request("/ledger/summary", token=token)
        recon = request("/reconciliation/run", "POST", token=token)
        events = request("/events/summary", token=token)

        print("=== CLEARLEDGER AUDIT VERIFICATION REPORT ===")
        print(f"Ledger Balanced : {ledger['balanced']} (Debits={ledger['totalDebits']}, Credits={ledger['totalCredits']})")
        print(f"Journal Entries : {ledger['totalEntries']}")
        print(f"Reconciliation  : {recon['status']} ({recon['reportReference']})")
        print(f"Summary         : {recon['summary']}")
        print(f"Event Pipeline  : {events['processedEvents']}/{events['totalEvents']} processed via {events['transportMode']}")
        return 0 if ledger["balanced"] and recon["status"] != "FAILED" else 1
    except urllib.error.URLError as exc:
        print(f"Failed to reach ClearLedger backend at {BASE_URL}: {exc}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
