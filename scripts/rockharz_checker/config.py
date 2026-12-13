"""Configuration and strict security allowlists for the ROCKHARZ data checker."""

from __future__ import annotations

from dataclasses import dataclass
from typing import FrozenSet

OFFICIAL_HOST = "www.rockharz-festival.com"
ALLOWED_HOSTS: FrozenSet[str] = frozenset({OFFICIAL_HOST})
ALLOWED_SCHEMES: FrozenSet[str] = frozenset({"https"})

BASE_URL = f"https://{OFFICIAL_HOST}"
ROBOTS_TXT_URL = f"{BASE_URL}/robots.txt"
WP_API_BASE = f"{BASE_URL}/wp-json/wp/v2"
RSS_FEED_URL = f"{BASE_URL}/feed/"

# Endpoints (preferring structured official WordPress REST API over HTML scraping)
WP_BANDS_PAGE_URL = f"{WP_API_BASE}/pages?slug=bands&_fields=id,slug,link,modified_gmt,title,content"
WP_SIGNINGS_PAGE_URL = f"{WP_API_BASE}/pages?slug=autogrammstunden&_fields=id,slug,link,modified_gmt,title,content"
WP_FESTIVAL_ABC_PAGE_URL = f"{WP_API_BASE}/pages?slug=festival-abc&_fields=id,slug,link,modified_gmt,title,content"
WP_RUNNING_ORDER_PAGES_SEARCH_URL = (
    f"{WP_API_BASE}/pages?search=running-order&per_page=10&_fields=id,slug,link,modified_gmt,title,content"
)
WP_RECENT_POSTS_URL = (
    f"{WP_API_BASE}/posts?per_page=40&_fields=id,slug,link,date_gmt,modified_gmt,title,content"
)

# Network & resource safety limits
DEFAULT_TIMEOUT_SECONDS = 15.0
DEFAULT_MAX_RETRIES = 2
DEFAULT_BACKOFF_SECONDS = 1.0
DEFAULT_POLITE_DELAY_SECONDS = 0.6
MAX_REDIRECTS = 3
MAX_HTTP_RESPONSE_BYTES = 5 * 1024 * 1024  # 5 MB hard cap per HTTP response

# Package limits matching FestivalDataPackageValidator.kt
MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024
MAX_TOTAL_PACKAGE_SIZE_BYTES = 100 * 1024 * 1024
MAX_CORE_PACKAGE_FILE_COUNT = 50
MAX_MEDIA_FILES_PER_PACKAGE = 500
MAX_PACKAGE_FILE_COUNT = MAX_CORE_PACKAGE_FILE_COUNT + MAX_MEDIA_FILES_PER_PACKAGE

FESTIVAL_TIMEZONE = "Europe/Berlin"
FESTIVAL_DAY_BOUNDARY_HOUR = 6
DEFAULT_SIGNING_DURATION_MINUTES = 30

USER_AGENT = (
    "RHZ-Band-Planer-DataChecker/1.4.0-alpha.14 "
    "(+https://github.com/Schibby0815/RHZ2026-Band-Planer; polite-check)"
)


@dataclass(frozen=True)
class CheckerConfig:
    timeout_seconds: float = DEFAULT_TIMEOUT_SECONDS
    max_retries: int = DEFAULT_MAX_RETRIES
    backoff_seconds: float = DEFAULT_BACKOFF_SECONDS
    polite_delay_seconds: float = DEFAULT_POLITE_DELAY_SECONDS
    max_redirects: int = MAX_REDIRECTS
    max_response_bytes: int = MAX_HTTP_RESPONSE_BYTES
    respect_robots_txt: bool = True
    user_agent: str = USER_AGENT
    min_plausible_band_count: int = 5
    max_unexplained_drop_ratio: float = 0.35
