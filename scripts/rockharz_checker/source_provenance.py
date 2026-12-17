"""Measure checkout bytes separately from Git objects. Only Python source may compare equal across EOLs."""
from hashlib import sha256
import json
from pathlib import Path
import subprocess


def _selected(path):
    if path.startswith("scripts/") and path.endswith(".py"):
        return not path.startswith("scripts/tests/")
    return path.startswith("app/src/main/resources/schema/") and path.endswith(".json")


def worktree(root):
    paths = [*root.joinpath("scripts").rglob("*.py"), *root.joinpath("app/src/main/resources/schema").rglob("*.json")]
    return {p.relative_to(root).as_posix(): p.read_bytes() for p in paths if _selected(p.relative_to(root).as_posix())}


def git_tree(root, commit):
    listing = subprocess.check_output(["git", "ls-tree", "-rz", commit, "--", "scripts", "app/src/main/resources/schema"], cwd=root)
    items = []
    for line in listing.split(b"\0"):
        if line:
            header, name = line.split(b"\t", 1)
            path = name.decode("utf-8")
            if _selected(path):
                items.append((path, header.split()[2]))
    batch = subprocess.check_output(["git", "cat-file", "--batch"], cwd=root,
                                    input=b"".join(oid + b"\n" for _, oid in items))
    result = {}
    offset = 0
    for name, oid in items:
        end = batch.index(b"\n", offset)
        actual, kind, size = batch[offset:end].split()
        if actual != oid or kind != b"blob":
            raise ValueError("Unerwartetes Git-Objekt.")
        offset = end + 1 + int(size)
        result[name] = batch[end + 1:offset]
        offset += 1
    return result


def inventory_hash(tree):
    rows = {name: sha256(raw).hexdigest() for name, raw in tree.items()}
    raw = json.dumps(rows, ensure_ascii=False, sort_keys=True, separators=(",", ":")) + "\n"
    return sha256(raw.encode()).hexdigest()


def compare(committed, executed):
    eol, changed = [], []
    for path in sorted(committed.keys() | executed.keys()):
        old, new = committed.get(path), executed.get(path)
        if old == new:
            continue
        if path.endswith(".py") and old is not None and new is not None and old.replace(b"\r\n", b"\n") == new.replace(b"\r\n", b"\n"):
            eol.append(path)
        else:
            changed.append(path)
    return {"gitSourceSha256": inventory_hash(committed), "checkerSha256": inventory_hash(executed),
            "eolOnly": eol, "changed": changed}


def revision(root):
    return subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()


def measure(root):
    commit = revision(root)
    return {"commit": commit, **compare(git_tree(root, commit), worktree(root))}
