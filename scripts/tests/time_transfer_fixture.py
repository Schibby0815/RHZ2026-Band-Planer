"""Generate disposable test feeds for the host-JVM loopback measurement. Public test key only."""
import base64
import json
from pathlib import Path
import shutil
import struct
import sys
import zlib

from time_observer_fixture import Trial, NOW, write
from rockharz_checker import release_gate as gate
from rockharz_checker.signing import build_package_index, generate_ed25519_keypair, sign_bytes_ed25519
from rockharz_checker.validator import compute_media_approval_sha256, validate_package_directory


def pixel():
    def chunk(tag, raw):
        return struct.pack(">I", len(raw)) + tag + raw + struct.pack(">I", zlib.crc32(tag+raw))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB",1,1,8,2,0,0,0))
            + chunk(b"IDAT", zlib.compress(b"\x00\x40\x80\xff")) + chunk(b"IEND", b""))


def install_test_pixel(directory):
    bands = gate.read_json(directory/"bands.json")
    band = next(b for b in bands if any(i.get("localAssetPath","").endswith(".png") for i in b.get("images") or []))
    img = next(i for i in band["images"] if i.get("localAssetPath","").endswith(".png"))
    raw = pixel()
    sha = gate.digest(raw)
    (directory/img["localAssetPath"]).write_bytes(raw)
    img.update(width=1,height=1,fileSizeBytes=len(raw),checksum=sha,title="Synthetischer Testpixel",
               caption="Lokaler Übertragungstest",author="Lokaler Fixture-Generator",
               sourceUrl="https://example.org/local-test-pixel",url="https://example.org/local-test-pixel.png")
    img["license"].update(attributionText="Lokaler Fixture-Generator, CC BY-SA 4.0",modificationNotice="Synthetisch erzeugt")
    proof = img["mediaVerification"]
    proof.update(verifiedSha256=sha, sourceUrl=img["sourceUrl"], verifiedAt=NOW)
    proof["approvalSha256"] = compute_media_approval_sha256(band["bandId"], img)
    write(directory/"bands.json",bands)


def main(work):
    if not work.resolve().is_relative_to((gate.ROOT/"build/phase09g").resolve()) or any(work.iterdir()):
        raise ValueError("Leeres temporäres Build-Verzeichnis erforderlich.")
    trial = Trial(work)
    feeds = work/"feeds"
    key, public = generate_ed25519_keypair()
    (work/"public.txt").write_text(base64.b64encode(public).decode(),encoding="ascii")
    for case, moves in (("one",(15,)),("several",(15,-20))):
        trial.monitor(moves)
        result = trial.observe()
        assert result["packageResult"] == "AUTO_ELIGIBLE", result
        write(work/(case+"-observation.json"),result)
        shutil.copytree(trial.candidate,feeds/case)
    shutil.copytree(feeds/"one",feeds/"image")
    install_test_pixel(feeds/"image")
    for feed in feeds.iterdir():
        valid = validate_package_directory(feed,gate.SCHEMA)
        assert valid.is_valid,valid.errors
        idx = build_package_index(feed,"archive_test",15,NOW,"rhz-5a-local-fixture")
        raw = (json.dumps(idx,ensure_ascii=False,indent=2)+"\n").encode()
        (feed/"package_index.json").write_bytes(raw)
        (feed/"package_index.json.sig").write_bytes(base64.b64encode(sign_bytes_ed25519(raw,key))+b"\n")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
