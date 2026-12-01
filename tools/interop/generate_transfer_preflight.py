"""Reproduce public pre-TLS fixtures with the pinned actual Desktop codec; no vault I/O."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import subprocess
import sys

DESKTOP_COMMIT = "d625a70723850668a8edebf556b0d4741e8937d4"
FILES = (
    "src/desktop_2fa/transfer/protocol/codec.py",
    "src/desktop_2fa/transfer/protocol/messages.py",
)


def generate(source: Path) -> bytes:
    revision = subprocess.check_output(["git", "-C", str(source), "rev-parse", "HEAD"], text=True).strip()
    changes = subprocess.check_output(["git", "-C", str(source), "status", "--porcelain",
                                       "--untracked-files=all"], text=True).strip()
    if revision != DESKTOP_COMMIT or changes:
        raise ValueError("Expected clean pinned Desktop source")
    sys.path.insert(0, str(source / "src"))
    from desktop_2fa.transfer.protocol.messages import encode_message, parse_preflight

    sid = "0123456789abcdef" * 2
    wid = "fedcba9876543210" * 2
    profile = "D2FA-SPAKE2-BSSL1"
    # Public parser fixture only, not a valid-PAKE/authentication claim.
    point = base64.b64encode(bytes(range(1, 33))).decode("ascii")
    cases = [
        ("start_manual", "watch", "START", {"profile": profile, "expected_sid": None, "wid": wid}),
        ("start_discovery", "watch", "START", {"profile": profile, "expected_sid": sid, "wid": wid}),
        ("challenge", "desktop", "CHALLENGE", {"profile": profile, "sid": sid, "wid": wid}),
        ("pake_a", "watch", "PAKE_A", {"sid": sid, "wid": wid, "message": point}),
        ("pake_b", "desktop", "PAKE_B", {"sid": sid, "wid": wid, "message": point}),
        ("resume", "watch", "RESUME", {"profile": profile, "sid": sid, "wid": wid}),
        ("resume_ok", "desktop", "RESUME_OK", {"profile": profile, "sid": sid, "wid": wid}),
    ]
    messages = []
    for name, sender, kind, fields in cases:
        payload = encode_message({"v": 1, "type": kind, **fields}, sender=sender, preflight=True)
        if parse_preflight(payload, sender=sender).kind != kind:
            raise ValueError("Synthetic startup fixture rejected")
        messages.append({"name": name, "sender": sender, "payload_utf8": payload.decode("utf-8")})
    # Hash Git blobs so Windows checkout line endings do not change provenance.
    hashes = {name: hashlib.sha256(subprocess.check_output(
        ["git", "-C", str(source), "show", f"{revision}:{name}"])).hexdigest() for name in FILES}
    return (json.dumps({"desktop_commit": revision,
                       "source_sha256": hashes,
                       "messages": messages}, ensure_ascii=True, indent=2) + "\n").encode("utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--desktop-source", required=True, type=Path)
    parser.add_argument("--check", action="store_true", help="Compare without modifying the fixture")
    args = parser.parse_args()
    fixture = Path(__file__).resolve().parents[2] / "app/src/test/resources/transfer-v1/preflight-desktop.json"
    expected = generate(args.desktop_source.resolve())
    if args.check:
        if fixture.read_text(encoding="utf-8").encode("utf-8") != expected:
            raise ValueError("Pinned startup fixture differs")
        print("PASS: seven public startup fixtures match the pinned actual Desktop codec")
    else:
        fixture.parent.mkdir(parents=True, exist_ok=True)
        fixture.write_bytes(expected)
        print("Generated seven public synthetic startup fixtures")


if __name__ == "__main__":
    main()
