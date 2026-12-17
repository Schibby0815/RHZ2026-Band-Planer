"""Read-only local observation. All clocks are supplied by the caller."""
from datetime import timedelta

from .validator import parse_iso_utc_timestamp


INTERVAL_MINUTES = {"offseason": 360, "preparation": 60, "festival": 15}


def freshness(now, season, runs, last_change=None, last_publication=None, last_adoption=None):
    """Use completed source comparisons, never infer an unchanged programme from silence."""
    current = parse_iso_utc_timestamp(now)
    if current is None or season not in INTERVAL_MINUTES:
        raise ValueError("Ungültiger Bezugszeitpunkt oder unbekannte Testsaison.")

    def stamp(value):
        parsed = parse_iso_utc_timestamp(value)
        if parsed is None or parsed > current:
            raise ValueError("Zeitangabe fehlt, ist ungültig oder liegt in der Zukunft.")
        return parsed

    latest = {}
    for row in runs:
        event, result = row["event"], row["result"]
        if event not in {"schedule", "workflow_dispatch"} or result not in {"success", "failure", "cancelled", "skipped"}:
            raise ValueError("Unbekanntes Ereignis oder Laufergebnis.")
        when = stamp(row["completedAt"])
        fields = ["lastAutomaticRun" if event == "schedule" else "lastManualRun"]
        if type(row["completeSources"]) is not bool:
            raise ValueError("Eindeutiger Quellenstatus erforderlich.")
        if result == "success" and row["completeSources"]:
            fields.append("lastCompleteComparison")
            if event == "schedule":
                fields.append("lastSuccessfulAutomaticComparison")
        elif result != "skipped":
            fields.append("lastFailedAttempt")
        for field in fields:
            latest[field] = max(latest.get(field, when), when)

    interval = INTERVAL_MINUTES[season]
    def state(field):
        if field not in latest:
            return "UNKNOWN"
        return "STALE" if current - latest[field] >= timedelta(minutes=2 * interval) else "RECENT"

    out = {k: latest[k].isoformat().replace("+00:00", "Z") if k in latest else None for k in (
        "lastCompleteComparison", "lastAutomaticRun", "lastSuccessfulAutomaticComparison", "lastManualRun", "lastFailedAttempt")}
    for field, value in (("lastDataChange", last_change), ("lastPublication", last_publication), ("lastUserAdoption", last_adoption)):
        if value is not None:
            stamp(value)
        out[field] = value
    return dict(out, sourceFreshness=state("lastCompleteComparison"),
                automaticFreshness=state("lastSuccessfulAutomaticComparison"), intervalMinutes=interval,
                asOf=now, season=season, simulationOnly=True)
