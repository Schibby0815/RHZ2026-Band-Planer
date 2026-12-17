"""Resolve the minute-precision festival clock, rejecting gaps and ambiguous local times."""
from datetime import datetime, timedelta, timezone
from functools import lru_cache
import sys
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError


@lru_cache(maxsize=1)
def _windows_converter():
    # Windows generally ships its own dynamic time-zone DB instead of IANA TZif.
    import ctypes as c
    from ctypes import wintypes as w

    class SystemTime(c.Structure):
        _fields_ = [(name, w.WORD) for name in
                    ("year", "month", "weekday", "day", "hour", "minute", "second", "millis")]

    class DynamicZone(c.Structure):
        _fields_ = [("bias", w.LONG), ("standardName", w.WCHAR * 32), ("standardDate", SystemTime),
                    ("standardBias", w.LONG), ("daylightName", w.WCHAR * 32), ("daylightDate", SystemTime),
                    ("daylightBias", w.LONG), ("key", w.WCHAR * 128), ("disabled", c.c_ubyte)]

    kernel = c.WinDLL("kernel32", use_last_error=True)
    zone = DynamicZone()
    index = 0
    enum_zones = c.WinDLL("advapi32").EnumDynamicTimeZoneInformation
    while enum_zones(index, c.byref(zone)) == 0:
        if zone.key == "W. Europe Standard Time":
            break
        index += 1
    else:
        raise ValueError("Windows-Zeitzone für Berlin fehlt.")
    zone.disabled = 0

    def to_local(utc):
        src = SystemTime(utc.year, utc.month, 0, utc.day, utc.hour, utc.minute, utc.second, 0)
        dst = SystemTime()
        if not kernel.SystemTimeToTzSpecificLocalTimeEx(c.byref(zone), c.byref(src), c.byref(dst)):
            raise ValueError("Berliner Zeitumrechnung fehlgeschlagen.")
        return datetime(dst.year, dst.month, dst.day, dst.hour, dst.minute, dst.second)
    return to_local


@lru_cache(maxsize=4096)
def instant(value):
    local = datetime.fromisoformat(value)
    if local.tzinfo is not None or local.year < 2026:
        raise ValueError("Lokale Festivalzeit ab 2026 erforderlich.")
    try:
        berlin = ZoneInfo("Europe/Berlin")
    except ZoneInfoNotFoundError:
        if sys.platform != "win32":
            raise ValueError("Zeitzonendaten für Europe/Berlin fehlen.") from None
        to_local = _windows_converter()
        # Verify both modern Berlin offsets against Windows' rules for this date.
        candidates = [local - timedelta(hours=h) for h in (1, 2)]
        choices = {utc.replace(tzinfo=timezone.utc) for utc in candidates if to_local(utc) == local}
    else:
        candidates = [local.replace(tzinfo=berlin, fold=fold).astimezone(timezone.utc) for fold in (0, 1)]
        choices = {utc for utc in candidates if utc.astimezone(berlin).replace(tzinfo=None) == local}
    if len(choices) != 1:
        raise ValueError("Nicht existente oder doppeldeutige Berliner Ortszeit.")
    return choices.pop()
