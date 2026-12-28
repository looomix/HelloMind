#!/usr/bin/env python3
"""Bootstrap binary assets that are not stored as text in the repository's first commit.

The repository is fully self-contained once these files exist. This helper only
downloads files that are missing, so it is a cheap no-op for developers and for
CI runs after the assets have been committed by the workflow bot.
"""
import os
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# target path (relative to repo root) -> public source URL
ASSETS = {
    "design/icon_master.png": "https://aka.doubaocdn.com/s/FmlmsUSVEX",
    "docs/screens/home.png": "https://aka.doubaocdn.com/s/iaNBB5NeTI",
    "docs/screens/editor.png": "https://aka.doubaocdn.com/s/L5pFfV3qCG",
    "docs/screens/templates.png": "https://aka.doubaocdn.com/s/qUmIdHMmls",
    "docs/screens/structures.png": "https://aka.doubaocdn.com/s/LNXEtOiBdi",
}


def main() -> int:
    ok = True
    for rel, url in ASSETS.items():
        dst = os.path.join(ROOT, rel)
        if os.path.exists(dst) and os.path.getsize(dst) > 0:
            print("exists:", rel)
            continue
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "HelloMind-bootstrap"})
            with urllib.request.urlopen(req, timeout=60) as r, open(dst, "wb") as f:
                data = r.read()
                f.write(data)
            print("downloaded:", rel, len(data), "bytes")
            if len(data) < 1024:
                raise ValueError("payload too small: %d bytes" % len(data))
        except Exception as exc:  # noqa: BLE001 - report and keep going
            ok = False
            print("failed:", rel, exc)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
