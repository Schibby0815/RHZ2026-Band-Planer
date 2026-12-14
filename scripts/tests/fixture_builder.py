"""Reproducible offline fixture builders mirroring real rockharz-festival.com WP REST API responses."""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any, Dict, List, Optional

from rockharz_checker.config import (
    WP_BANDS_PAGE_URL,
    WP_FESTIVAL_ABC_PAGE_URL,
    WP_RECENT_POSTS_URL,
    WP_RUNNING_ORDER_PAGES_SEARCH_URL,
    WP_SIGNINGS_PAGE_URL,
)


def execute_fixture_check(*args, **kwargs):
    """Run synthetic tests with an explicit register, independent of production decisions.

    A test-supplied register is passed through unchanged, including deliberately invalid
    files. Only an omitted/None register gets a temporary empty, valid fixture.
    """
    import tempfile
    from rockharz_checker.runner import execute_check
    if kwargs.get("editorial_file") is not None:
        return execute_check(*args, **kwargs)
    with tempfile.TemporaryDirectory(prefix="rhz_editorial_fixture_") as folder:
        register = Path(folder) / "editorial.json"
        register.write_text(json.dumps({"schemaVersion": 1, "decisions": {}}), encoding="utf-8")
        return execute_check(*args, editorial_file=register,
                             **{key: value for key, value in kwargs.items() if key != "editorial_file"})


def build_bands_page_html(band_names: List[str], year: int = 2027) -> str:
    items = []
    for name in band_names:
        items.append(
            '<div class="band_item">'
            f'<p><a class="ngg-simplelightbox" title="{name}" '
            f'href="https://www.rockharz-festival.com/wp-content/uploads/2026/11/dummy.jpg" rel="band">'
            f'<img src="https://www.rockharz-festival.com/wp-content/uploads/2026/11/thumb.jpg" alt=""></a></p>'
            "</div>"
        )
    return f"<h3>Alle bisher bestätigten Bands des {year}er Line-Up!</h3>\n<div id=\"content\">\n" + "\n".join(items) + "\n</div>"


def build_daily_split_html(days_to_bands: Dict[str, List[str]]) -> str:
    """days_to_bands maps German heading like 'Mittwoch, 7. Juli 2027' -> list of band names."""
    blocks = ["<h3>Tagesaufteilung</h3>"]
    for heading, bands in days_to_bands.items():
        blocks.append(f'<div dir="auto"><strong>{heading}</strong></div>')
        blocks.append(f'<div dir="auto">{", ".join(bands)}</div>')
        blocks.append('<div dir="auto">&nbsp;</div>')
    return "\n".join(blocks)


def write_fixture_set(
    target_dir: Path,
    bands_html: str,
    posts: List[Dict[str, Any]],
    signings_html: str = "<h3>Mittwoch, 01.07.2026</h3><p>15:30 GRABENSCHLAMPEN</p>",
    running_order_pages: Optional[List[Dict[str, Any]]] = None,
    festival_abc_html: str = (
        "<p>Das ROCKHARZ 2027 findet im Zeitraum vom 07. bis 10. Juli 2027 "
        "in 06493 Ballenstedt statt.</p>"
    ),
    url_overrides: Optional[Dict[str, Any]] = None,
) -> Path:
    target_dir.mkdir(parents=True, exist_ok=True)

    bands_payload = [
        {
            "id": 65077,
            "slug": "bands",
            "link": "https://www.rockharz-festival.com/bands",
            "modified_gmt": "2026-11-16T06:59:22",
            "title": {"rendered": "Bands"},
            "content": {"rendered": bands_html},
        }
    ]
    signings_payload = [
        {
            "id": 10440,
            "slug": "autogrammstunden",
            "link": "https://www.rockharz-festival.com/infos/autogrammstunden",
            "modified_gmt": "2026-06-28T12:54:43",
            "title": {"rendered": "Autogrammstunden"},
            "content": {"rendered": signings_html},
        }
    ]
    abc_payload = [
        {
            "id": 137,
            "slug": "festival-abc",
            "link": "https://www.rockharz-festival.com/infos/festival-abc",
            "modified_gmt": "2026-10-12T07:08:37",
            "title": {"rendered": "Festival ABC"},
            "content": {"rendered": festival_abc_html},
        }
    ]
    ro_payload = running_order_pages if running_order_pages is not None else []

    files = {
        "bands.json": bands_payload,
        "posts.json": posts,
        "signings.json": signings_payload,
        "abc.json": abc_payload,
        "running_order_pages.json": ro_payload,
    }
    for fname, obj in files.items():
        (target_dir / fname).write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    index: Dict[str, Any] = {
        WP_BANDS_PAGE_URL: {"file": "bands.json", "content_type": "application/json"},
        WP_RECENT_POSTS_URL: {"file": "posts.json", "content_type": "application/json"},
        WP_SIGNINGS_PAGE_URL: {"file": "signings.json", "content_type": "application/json"},
        WP_FESTIVAL_ABC_PAGE_URL: {"file": "abc.json", "content_type": "application/json"},
        WP_RUNNING_ORDER_PAGES_SEARCH_URL: {"file": "running_order_pages.json", "content_type": "application/json"},
    }
    if url_overrides:
        index.update(url_overrides)

    (target_dir / "index.json").write_text(json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return target_dir


def baseline_2027_daily_split_from_assets(baseline_dir: Path) -> tuple[List[str], Dict[str, List[str]]]:
    """Reads the actual 2027 baseline assets to construct an exact matching official baseline fixture."""
    bands_list = json.loads((baseline_dir / "bands.json").read_text(encoding="utf-8"))
    name_by_id = {b["bandId"]: b["name"] for b in bands_list}
    y2027 = json.loads((baseline_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))

    heading_map = {
        "2027-07-07": "Mittwoch, 7. Juli 2027",
        "2027-07-08": "Donnerstag, 8. Juli 2027",
        "2027-07-09": "Freitag, 9. Juli 2027",
        "2027-07-10": "Samstag, 10. Juli 2027",
    }
    days: Dict[str, List[str]] = {h: [] for h in heading_map.values()}
    all_names: List[str] = []
    for evt in y2027["events"]:
        if evt["type"] == "BAND" and evt["status"] != "CANCELLED":
            nm = name_by_id[evt["bandId"]]
            all_names.append(nm)
            h = heading_map[evt["dayDate"]]
            days[h].append(nm)

    return sorted(all_names), days


def build_sample_change_scenario(target_dir: Path, baseline_dir: Path) -> Path:
    """
    Creates a reproducible, checked-in sample change scenario demonstrating:
    - NEW_BAND (Blind Guardian)
    - BAND_CANCELLED + REPLACEMENT_BAND (Gutalax -> Sodom with official post proof)
    - MISSING_WITHOUT_CANCELLATION_PROOF review hint (Tankard missing without notice)
    - Running Order times & stages including midnight crossing (Arch Enemy 23:30-00:30, Dropkick Murphys 00:45-01:45)
    - NEW_SIGNING (Arch Enemy 16:00, Amon Amarth 18:00-18:45)
    """
    all_names, days = baseline_2027_daily_split_from_assets(baseline_dir)
    names = [n for n in all_names if n not in ("Gutalax", "Tankard")] + ["Blind Guardian", "Sodom"]
    days_mod = {k: [b for b in v if b not in ("Gutalax", "Tankard")] for k, v in days.items()}
    days_mod["Mittwoch, 7. Juli 2027"].append("Sodom")
    days_mod["Samstag, 10. Juli 2027"].append("Blind Guardian")

    cancel_post = {
        "id": 90001,
        "slug": "billing-update-fuer-das-rockharz-2027",
        "link": "https://www.rockharz-festival.com/billing-update-fuer-das-rockharz-2027",
        "date_gmt": "2027-05-19T11:00:00",
        "modified_gmt": "2027-05-19T11:00:00",
        "title": {"rendered": "BILLING-UPDATE FÜR DAS ROCKHARZ 2027"},
        "content": {
            "rendered": (
                "<p>Aus persönlichen Gründen mussten Gutalax ihren Auftritt auf dem ROCKHARZ 2027 leider absagen.</p>"
                "<p>Als Ersatz freuen uns sehr, Sodom für das ROCKHARZ 2027 ankündigen zu dürfen!</p>"
            )
        },
    }
    daily_split_post = {
        "id": 85254,
        "slug": "tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027",
        "link": "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027",
        "date_gmt": "2026-11-19T12:00:00",
        "modified_gmt": "2027-05-19T11:05:00",
        "title": {"rendered": "TAGESAUFTEILUNG UND TAGESTICKETS FÜR DAS ROCKHARZ 2027"},
        "content": {"rendered": build_daily_split_html(days_mod)},
    }
    ro_pages = [
        {
            "id": 91000,
            "slug": "running-order-rockharz-2027",
            "link": "https://www.rockharz-festival.com/infos/running-order-rockharz-2027",
            "modified_gmt": "2027-05-20T10:00:00",
            "title": {"rendered": "Running Order ROCKHARZ 2027"},
            "content": {
                "rendered": (
                    "<h3>Mittwoch, 07.07.2027</h3>"
                    "<p>15:30 - 16:15 Dark Stage: Angelus Apatrida<br />"
                    "23:30 - 00:30 Rock Stage: Arch Enemy<br />"
                    "00:45 - 01:45 Dark Stage: Dropkick Murphys</p>"
                )
            },
        }
    ]
    signings_html = (
        "<p><strong>Powered by metal.de</strong></p>"
        "<h3>Mittwoch, 07.07.2027</h3>"
        "<p>16:00 ARCH ENEMY</p>"
        "<h3>Samstag, 10.07.2027</h3>"
        "<p>18:00 - 18:45 AMON AMARTH</p>"
    )
    return write_fixture_set(
        target_dir=target_dir,
        bands_html=build_bands_page_html(names, year=2027),
        posts=[cancel_post, daily_split_post],
        signings_html=signings_html,
        running_order_pages=ro_pages,
    )


if __name__ == "__main__":
    import sys

    _repo = Path(__file__).resolve().parent.parent.parent
    _scripts = _repo / "scripts"
    if str(_scripts) not in sys.path:
        sys.path.insert(0, str(_scripts))
    out = Path(__file__).resolve().parent / "fixtures" / "sample_change_scenario"
    build_sample_change_scenario(out, _repo / "app" / "src" / "main" / "assets")
    print(f"Sample fixture written to: {out}")
