"""Exercise the actual standalone review page in a disposable, offline browser profile."""
import html
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest


PAGE = Path(__file__).resolve().parents[2] / "docs/PHASE_09G_FREIGABEVORSCHAU.html"
PROBE = """
<script>
const byId = id => document.getElementById(id);
const choose = n => byId("queue").children[n].click();
const click = id => byId(id).click();
const result = {};
choose(0);
byId("source").querySelector("summary").click();
byId("details").querySelector("summary").click();
result.sourceAndDetails = byId("source").open && byId("details").open;
click("approve");
result.approval = byId("message").textContent.includes("Freigabe lokal simuliert");
choose(1);
click("reject");
result.reject = byId("message").textContent.includes("Ablehnung");
click("later");
result.later = byId("message").textContent.includes("zurückgestellt");
choose(2);
result.blocked = byId("approve").hidden && byId("approve").disabled;
byId("approve").onclick(); // Even a direct handler invocation must refuse this case.
result.noApproval = !byId("message").textContent.includes("Freigabe");
choose(0);
result.independent = byId("message").textContent.includes("Freigabe lokal simuliert");
result.width = innerWidth;
result.fits = document.documentElement.scrollWidth <= innerWidth;
result.noRemote = performance.getEntriesByType("resource").every(r => !/^https?:/.test(r.name));
parent.document.getElementById("evidence").textContent = JSON.stringify(result);
</script>
"""


class FestivalPreviewTest(unittest.TestCase):
    def test_mobile_and_desktop_decisions(self):
        edge = Path(os.environ.get("ProgramFiles(x86)", "")) / "Microsoft/Edge/Application/msedge.exe"
        browser = str(edge) if edge.is_file() else shutil.which("chromium") or shutil.which("google-chrome")
        if not browser:
            self.skipTest("Kein vorhandener Chromium-Browser für die lokale Entwurfsprüfung.")
        source = PAGE.read_text(encoding="utf-8")
        self.assertIn("connect-src 'none'", source)
        self.assertNotRegex(source, r'(?i)\b(?:src|href)\s*=\s*["\']https?:')
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp)
            for width in (360, 960):
                with self.subTest(width=width):
                    body = source.replace("</body>", PROBE + "</body>")
                    fixture = path / "review.html"
                    fixture.write_text('<meta charset="utf-8"><pre id="evidence"></pre><iframe style="width:'
                        + str(width) + 'px;height:1200px;border:0" srcdoc="' + html.escape(body, quote=True)
                        + '"></iframe>', encoding="utf-8")
                    proc = subprocess.run([browser, "--headless", "--disable-gpu", "--disable-extensions",
                        "--disable-background-networking", "--no-first-run", "--no-default-browser-check",
                        "--host-resolver-rules=MAP * ~NOTFOUND", "--window-size=1280,1400",
                        "--user-data-dir=" + str(path / ("profile-" + str(width))),
                        "--virtual-time-budget=1500", "--dump-dom", fixture.as_uri()],
                        capture_output=True, timeout=40)
                    self.assertEqual(proc.returncode, 0)
                    match = re.search(rb'<pre id="evidence">([^<]+)</pre>', proc.stdout)
                    self.assertIsNotNone(match, proc.stderr[-500:])
                    result = json.loads(match[1])
                    self.assertEqual(width, result.pop("width"))
                    self.assertTrue(all(result.values()), result)
