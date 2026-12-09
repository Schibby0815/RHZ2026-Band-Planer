import urllib.request
import json
import subprocess
import re

deps = [
    ("com.networknt", "json-schema-validator", "1.0.87"),
    ("org.json", "json", "20231013"),
    ("junit", "junit", "4.13.2"),
    ("androidx.core", "core-ktx", "1.15.0"),
    ("androidx.activity", "activity-compose", "1.9.3"),
    ("androidx.lifecycle", "lifecycle-runtime-ktx", "2.8.7"),
    ("androidx.compose.material3", "material3", "1.3.1"),
    ("org.jetbrains.kotlin", "kotlin-stdlib", "2.2.10")
]

print("=== OSV SECURITY DATABASE AUDIT ===")
results = []
for group, name, version in deps:
    pkg_name = f"{group}:{name}"
    req = urllib.request.Request("https://api.osv.dev/v1/query", method="POST")
    req.add_header("Content-Type", "application/json")
    body = json.dumps({"package": {"name": pkg_name, "ecosystem": "Maven"}, "version": version}).encode("utf-8")

    try:
        res = urllib.request.urlopen(req, data=body, timeout=10)
        data = json.loads(res.read().decode("utf-8"))
        vulns = data.get("vulns", [])
        if not vulns:
            print(f"[OK] {pkg_name}:{version} -> 0 Vulns")
            results.append((pkg_name, version, 0, "CLEAN"))
        else:
            print(f"[VULN] {pkg_name}:{version} -> {len(vulns)} Vulns: {[v.get('id') for v in vulns]}")
            results.append((pkg_name, version, len(vulns), [v.get("id") for v in vulns]))
    except Exception as e:
        print(f"[ERROR] {pkg_name}:{version} -> Query failed: {e}")
        results.append((pkg_name, version, -1, str(e)))

print("\nAudit finished successfully.")
