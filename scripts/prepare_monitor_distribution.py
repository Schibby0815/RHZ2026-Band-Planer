"""Assemble the explicit master distribution locally, without modifying a Git checkout."""

import argparse
import hashlib
import shutil
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORKFLOW = ".github/workflows/rockharz-data-check.yml"


def prepare():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--name", default="master-preview")
    name = parser.parse_args().name
    if not name.isascii() or not name.replace("-", "").isalnum():
        raise ValueError("Ungültiger Ausgabename.")
    build = ROOT / "build" / "phase09f"
    dest = build / name
    if dest.exists() or build.resolve() != build or dest.is_symlink():
        raise ValueError("Ausgabe muss neu und unter build/phase09f liegen.")
    inputs = (ROOT / "docs/phase09f-master-files.txt").read_text(encoding="utf-8").splitlines()
    if WORKFLOW not in inputs or len(inputs) != len(set(inputs)):
        raise ValueError("Ungültiges Übernahmeinventar.")
    build.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=build) as temp:
        stage = Path(temp) / "tree"
        for rel in inputs:
            path = ROOT / rel
            if (not path.is_file() or path.resolve() != path or not path.is_relative_to(ROOT)
                    or ".." in Path(rel).parts or Path(rel).is_absolute()):
                raise ValueError("Unzulässiger Inventarpfad.")
            target = stage / rel if rel == WORKFLOW else stage / "automation/rockharz-09f" / rel
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, target)
            if hashlib.sha256(path.read_bytes()).digest() != hashlib.sha256(target.read_bytes()).digest():
                raise ValueError("Kopierprüfung fehlgeschlagen.")
        stage.rename(dest)
    print(f"{len(inputs)} überprüfte Dateien in {dest}")


if __name__ == "__main__":
    prepare()
