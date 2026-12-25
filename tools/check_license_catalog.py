#!/usr/bin/env python3
"""依存関係、アプリ版、展開後のライセンス本文を台帳と照合する。"""
import hashlib
import json
import re
from pathlib import Path

root = Path(__file__).resolve().parent.parent
runtime = set((root / "app/build/runtime-dependencies.txt").read_text().splitlines())
assets = root / "app/src/main/assets"
items = json.loads((assets / "legal/libraries.json").read_text())
version = re.search(r"(?m)^\s*versionName\s+'([^']+)'", (root / "app/build.gradle").read_text())
if not version or [i["version"] for i in items if i["id"] == "project"] != [version[1]]:
    raise SystemExit("License catalog project version differs from versionName")
kotlin = [i["asset"] for i in items if i["id"] == "org.jetbrains.kotlin:kotlin-stdlib"]
if kotlin != ["legal/KOTLIN-2.5.0.txt"]:
    raise SystemExit("Kotlin license template is missing from the catalog")
placeholder = b"{{INCLUDE:legal/APACHE-2.0.txt}}"
template = (assets / "legal/KOTLIN-2.5.0.txt").read_bytes()
expanded = template.replace(placeholder, (assets / "legal/APACHE-2.0.txt").read_bytes())
if template.count(placeholder) != 3 or hashlib.sha256(expanded).hexdigest() != (
    "a6927dcb7f5e8fc82bae9c40a30d5b273b11ab1ea1c57281d99c83ce1c4c7c89"
):
    raise SystemExit("Expanded Kotlin license differs from the original")
listed = {
    item["id"] + ":" + item["version"]
    for item in items
    if ":" in item["id"] and not item.get("reference", False)
}
if listed != runtime:
    raise SystemExit(
        "License catalog must match release dependencies. Update legal/libraries.json."
    )
for item in items:
    if not (assets / item["asset"]).is_file():
        raise SystemExit("Missing license file: " + item["asset"])
    notice = item.get("notice", "")
    if notice.startswith("legal/") and not (assets / notice).is_file():
        raise SystemExit("Missing attribution file: " + notice)
print(f"License catalog verified: {len(runtime)} runtime components.")
