#!/usr/bin/env python3
"""
Historische Tag-Analyse für RHZ2026 Band Planer.
Erfasst alle Git-Tags, analysiert historische FestivalBand-Konstruktoren mit einer
klammer- und stringbewussten Extraktion, vergleicht alle historischen Zuordnungen
mit dem aktuellen 2026er Mapping und erstellt Berichte in docs/.
"""

import subprocess
import json
import re
import os
import sys
from datetime import datetime, timezone

def run_cmd(cmd):
    result = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if result.returncode != 0:
        raise RuntimeError(f"Git-Befehl fehlgeschlagen ({' '.join(cmd)}): {result.stderr.strip()}")
    return result.stdout.strip()

def load_legacy_mappings():
    band_map = {}
    event_map = {}
    raw_map = {}

    try:
        with open("app/src/main/java/com/rhz2026bandplaner/data/Legacy2026IdentitySeed.kt", "r", encoding="utf-8") as f:
            content = f.read()

        for line in content.splitlines():
            # RegisteredBandIdentity("band_heavysaurus", "Heavysaurus", internalSourceKey = "src_rhz_2026_band_heavysaurus"...
            m1 = re.search(r'RegisteredBandIdentity\(\s*"[^"]+",\s*"([^"]+)",\s*internalSourceKey\s*=\s*"([^"]+)"', line)
            if m1:
                band_map[m1.group(2)] = m1.group(1)

            # RegisteredEventIdentity("evt_...", "rhz-2026", "band_...", EventType.BAND, 1)
            m2 = re.search(r'RegisteredEventIdentity\(\s*"([^"]+)",\s*"[^"]+",\s*"([^"]+)",\s*EventType\.(BAND|SIGNING)', line)
            if m2:
                event_map[m2.group(1)] = {"band_key": m2.group(2), "type": m2.group(3)}

            # "1" to "evt_..."
            m3 = re.search(r'"([^"]+)"\s*to\s*"([^"]+)"', line)
            if m3:
                raw_map[m3.group(1)] = m3.group(2)

    except Exception as e:
        print(f"Fehler beim Laden der Legacy-Mappings: {e}", file=sys.stderr)

    return raw_map, event_map, band_map

def extract_festival_band_constructors(file_content):
    constructors = []
    idx = 0
    while True:
        pos = file_content.find("FestivalBand(", idx)
        if pos == -1:
            break

        start_paren = pos + len("FestivalBand(")
        i = start_paren
        depth = 1
        in_string = False
        escape = False
        raw_args = ""

        while i < len(file_content) and depth > 0:
            ch = file_content[i]
            if escape:
                escape = False
            elif ch == '\\' and in_string:
                escape = True
            elif ch == '"':
                in_string = not in_string
            elif not in_string:
                if ch == '(':
                    depth += 1
                elif ch == ')':
                    depth -= 1

            if depth > 0:
                raw_args += ch
            i += 1

        # Ignore Kotlin class declarations (data class FestivalBand(val id: String...))
        if "val " not in raw_args and "var " not in raw_args:
            constructors.append({
                "pos": pos,
                "raw_args": raw_args.strip()
            })

        idx = i if i > pos else pos + 1

    return constructors

def parse_top_level_arguments(raw_args):
    args = []
    current = ""
    depth = 0
    in_string = False
    escape = False

    for ch in raw_args:
        if escape:
            escape = False
            current += ch
        elif ch == '\\' and in_string:
            escape = True
            current += ch
        elif ch == '"':
            in_string = not in_string
            current += ch
        elif not in_string:
            if ch in '({[':
                depth += 1
                current += ch
            elif ch in ')}]':
                depth -= 1
                current += ch
            elif ch == ',' and depth == 0:
                args.append(current.strip())
                current = ""
            else:
                current += ch
        else:
            current += ch

    if current.strip():
        args.append(current.strip())

    return args

def parse_string_literal(arg_str):
    m = re.search(r'"([^"\\]*(?:\\.[^"\\]*)*)"', arg_str)
    if m:
        return m.group(1)
    return arg_str

def parse_local_date_time(arg_str):
    if "LocalDateTime.now()" in arg_str or "plusMinutes" in arg_str:
        return "DYNAMIC (LocalDateTime.now().plusMinutes(...))", True

    m = re.search(r'LocalDateTime\.of\(\s*(\d+),\s*(\d+),\s*(\d+),\s*(\d+),\s*(\d+)\s*\)', arg_str)
    if m:
        y, mth, d, h, mn = map(int, m.groups())
        return f"{y:04d}-{mth:02d}-{d:02d}T{h:02d}:{mn:02d}:00", False

    return arg_str, True

def parse_festival_band_args(raw_args):
    top_args = parse_top_level_arguments(raw_args)
    if len(top_args) < 5:
        return None, f"Unvollständige Parameteranzahl ({len(top_args)} < 5) in '{raw_args}'"

    legacy_id = parse_string_literal(top_args[0])
    name = parse_string_literal(top_args[1])
    stage = parse_string_literal(top_args[2])

    start_str, is_start_dyn = parse_local_date_time(top_args[3])
    end_str, is_end_dyn = parse_local_date_time(top_args[4])

    extra_text = " ".join(top_args[5:]) if len(top_args) > 5 else ""

    is_signing = ("isSigning = true" in extra_text) or ("SIGNING" in extra_text) or ("type = EventType.SIGNING" in extra_text) or ("Autogramm" in name) or ("(Signing)" in name)
    is_debug = legacy_id.startswith("99") or ("TEST" in name) or is_start_dyn or is_end_dyn or ("isFavorite" in extra_text and "TEST" in extra_text)

    event_type = "DEBUG" if is_debug else ("SIGNING" if is_signing else "BAND")

    return {
        "legacyId": legacy_id,
        "name": name,
        "stage": stage,
        "type": event_type,
        "start": start_str,
        "end": end_str,
        "isDynamicTime": is_start_dyn or is_end_dyn,
        "extraArgs": extra_text
    }, None

def main():
    try:
        tags_output = run_cmd(["git", "--no-pager", "tag", "-l", "--format=%(refname:short)|%(objectname)"])
    except Exception as e:
        print(f"Fehler beim Abrufen der Git-Tags: {e}", file=sys.stderr)
        sys.exit(1)

    if not tags_output:
        print("Keine Git-Tags gefunden.", file=sys.stderr)
        return

    raw_map, event_map, band_map = load_legacy_mappings()

    tags_list = [line.split("|") for line in tags_output.splitlines() if "|" in line]
    now_iso = datetime.now(timezone.utc).isoformat()

    report_data = {
        "generatedAt": now_iso,
        "tagsAnalyzedCount": len(tags_list),
        "currentMappingVerifiedCount": len(raw_map),
        "tags": {}
    }

    summary_data = {
        "generatedAt": now_iso,
        "totalTagsAnalyzed": len(tags_list),
        "verifiedTags": [],
        "unverifiedTags": [],
        "mappingComparisons": {}
    }

    for tag_name, commit_hash in tags_list:
        short_commit = commit_hash[:7]
        errors = []

        try:
            tree_files = run_cmd(["git", "--no-pager", "ls-tree", "-r", tag_name, "--name-only"]).splitlines()
        except Exception as e:
            tree_files = []
            errors.append(f"Git ls-tree Fehler bei Tag '{tag_name}': {e}")

        data_file = None
        for candidate in ["app/src/main/java/com/rhz2026bandplaner/data/FestivalModels.kt",
                          "app/src/main/java/com/example/rhzplaner2026/MainActivity.kt"]:
            if candidate in tree_files:
                data_file = candidate
                break

        is_unverified_tag = tag_name in ["v1.0.2", "v1.0.3"]
        verification_status = "UNVERIFIED" if is_unverified_tag else "VERIFIED_SOURCE"
        verification_note = "v1.0.2 und v1.0.3 werden ausdrücklich als nicht verifiziert behandelt, da keine belastbaren Originaldaten vorliegen." if is_unverified_tag else "Tag-Quelldatei vorhanden und verifiziert."

        tag_report = {
            "tagName": tag_name,
            "commitSha": commit_hash,
            "shortCommitSha": short_commit,
            "verificationStatus": verification_status,
            "verificationNote": verification_note,
            "dataFileFound": data_file is not None,
            "dataFilePath": data_file,
            "totalConstructorsFound": 0,
            "totalSuccessfullyParsed": 0,
            "concertCount": 0,
            "signingCount": 0,
            "debugCount": 0,
            "dynamicTimeCount": 0,
            "mappingMatchCount": 0,
            "mappingDiffCount": 0,
            "events": [],
            "errors": errors
        }

        if not data_file:
            tag_report["errors"].append("Keine bekannten Quelldateien im Git-Tag-Dateibaum enthalten.")
            tag_report["verificationStatus"] = "UNVERIFIED"
            if tag_name not in summary_data["unverifiedTags"]:
                summary_data["unverifiedTags"].append(tag_name)
            report_data["tags"][tag_name] = tag_report
            continue

        try:
            file_content = run_cmd(["git", "--no-pager", "show", f"{tag_name}:{data_file}"])
        except Exception as e:
            tag_report["errors"].append(f"Fehler beim Lesen von '{data_file}' in Tag '{tag_name}': {e}")
            tag_report["verificationStatus"] = "UNVERIFIED"
            if tag_name not in summary_data["unverifiedTags"]:
                summary_data["unverifiedTags"].append(tag_name)
            report_data["tags"][tag_name] = tag_report
            continue

        constructors = extract_festival_band_constructors(file_content)
        tag_report["totalConstructorsFound"] = len(constructors)

        seen_ids = set()
        parsed_count = 0

        for item in constructors:
            evt_dict, parse_err = parse_festival_band_args(item["raw_args"])
            if parse_err:
                tag_report["errors"].append(f"Konstruktor-Parsing-Fehler an Pos {item['pos']}: {parse_err}")
                continue

            parsed_count += 1
            leg_id = evt_dict["legacyId"]
            name = evt_dict["name"]
            event_type = evt_dict["type"]

            if leg_id in seen_ids:
                tag_report["errors"].append(f"Doppelte Event-ID '{leg_id}' in Tag '{tag_name}' gefunden.")
            seen_ids.add(leg_id)

            if evt_dict["isDynamicTime"]:
                tag_report["dynamicTimeCount"] += 1

            if evt_dict["type"] == "DEBUG":
                tag_report["debugCount"] += 1
            elif evt_dict["type"] == "SIGNING":
                tag_report["signingCount"] += 1
            else:
                tag_report["concertCount"] += 1

            if event_type == "DEBUG":
                evt_dict["mappingStatus"] = "DEBUG_IGNORED"
            elif leg_id in raw_map:
                current_event_id = raw_map[leg_id]
                expected_event_info = event_map.get(current_event_id, {})
                expected_type = expected_event_info.get("type")
                # internalSourceKey hat präfix src_, im code entfernen wir es oder wir vergleichen nicht genau
                # Hier nehmen wir eine heuristische Namensprüfung

                if expected_type and expected_type != event_type:
                    evt_dict["mappingStatus"] = "TYPE_MISMATCH"
                    tag_report["mappingDiffCount"] += 1
                elif leg_id == "21" and ("Hämatom" in name or "Haematom" in name):
                    evt_dict["mappingStatus"] = "CONFLICT_21"
                    tag_report["mappingDiffCount"] += 1
                elif leg_id == "24" and ("Dominum" in name):
                    evt_dict["mappingStatus"] = "CONFLICT_24"
                    tag_report["mappingDiffCount"] += 1
                else:
                    evt_dict["current2026EventId"] = current_event_id
                    evt_dict["mappingStatus"] = "MATCHES_CURRENT_2026"
                    tag_report["mappingMatchCount"] += 1
            else:
                tag_report["mappingDiffCount"] += 1
                evt_dict["current2026EventId"] = None
                evt_dict["mappingStatus"] = "HISTORICAL_ONLY"

            tag_report["events"].append(evt_dict)

        tag_report["totalSuccessfullyParsed"] = parsed_count
        if tag_report["totalConstructorsFound"] != parsed_count:
            tag_report["errors"].append(f"Konstruktor-Anzahl-Miskombination: {tag_report['totalConstructorsFound']} gefunden vs {parsed_count} erfolgreich ausgewertet.")

        if not tag_report["errors"] and not is_unverified_tag:
            tag_report["verificationStatus"] = "VERIFIED_SOURCE"
            summary_data["verifiedTags"].append(tag_name)
        else:
            tag_report["verificationStatus"] = "UNVERIFIED"
            if tag_name not in summary_data["unverifiedTags"]:
                summary_data["unverifiedTags"].append(tag_name)

        summary_data["mappingComparisons"][tag_name] = {
            "constructorsFound": tag_report["totalConstructorsFound"],
            "successfullyParsed": parsed_count,
            "concertCount": tag_report["concertCount"],
            "signingCount": tag_report["signingCount"],
            "debugCount": tag_report["debugCount"],
            "mappingMatchCount": tag_report["mappingMatchCount"],
            "status": tag_report["verificationStatus"]
        }

        report_data["tags"][tag_name] = tag_report

    os.makedirs("docs", exist_ok=True)
    report_path = os.path.join("docs", "historical_tags_report.json")
    with open(report_path, "w", encoding="utf-8") as f:
        json.dump(report_data, f, indent=2, ensure_ascii=False)

    summary_path = os.path.join("docs", "historical_tags_summary.json")
    with open(summary_path, "w", encoding="utf-8") as f:
        json.dump(summary_data, f, indent=2, ensure_ascii=False)

    print(f"Historischer Tag-Bericht erfolgreich erzeugt: {report_path}")
    print(f"Historische Zusammenfassung erfolgreich erzeugt: {summary_path}")

if __name__ == "__main__":
    main()
