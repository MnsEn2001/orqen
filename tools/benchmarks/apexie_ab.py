#!/usr/bin/env python3
"""Summarize an explicitly recorded Apexie benchmark. No network use or secrets."""
import argparse
import csv
from collections import defaultdict
from decimal import Decimal, InvalidOperation
import json
import statistics

MODEL = "gpt-6.2-astra"
WORKLOADS = {"chat", "one_file", "multi_file", "feature", "large_project", "build_repair", "resume"}
REQUIRED = {"pair_id", "version", "workload", "cohort", "model", "provider", "verified",
            "requests", "elapsed_ms", "actual_usd", "input_tokens", "cache_measured_input", "cache_read"}


def number(row, key, integer=False):
    value = row[key].strip()
    if not value:
        return None
    try:
        result = int(value) if integer else Decimal(value)
        if result < 0 or (not integer and not result.is_finite()):
            raise ValueError(key)
        return result
    except (ValueError, InvalidOperation) as exc:
        raise ValueError(f"Invalid {key}") from exc


def benchmark(rows, baseline, candidate):
    if not rows or baseline == candidate:
        raise ValueError("Provide observations from two distinct versions")
    grouped = defaultdict(list)
    pairs = {}
    for row in rows:
        if row["version"] not in (baseline, candidate) or row["model"] != MODEL or row["provider"] != "apexie":
            raise ValueError("Use one Apexie model and only the requested baseline and candidate")
        if row["workload"] not in WORKLOADS or row["cohort"] not in ("cold", "warm") or row["verified"] not in ("yes", "no"):
            raise ValueError("Invalid workload, cohort or verification")
        if not row["pair_id"].strip():
            raise ValueError("Missing pair ID")
        kind = row["workload"], row["cohort"]
        key = (*kind, row["pair_id"])
        record = {
            "verified": row["verified"] == "yes",
            "requests": number(row, "requests", True),
            "latency": number(row, "elapsed_ms", True),
            "cost": number(row, "actual_usd"),
            "input": number(row, "input_tokens", True),
            "eligible": number(row, "cache_measured_input", True),
            "read": number(row, "cache_read", True),
        }
        if record["requests"] is None or record["latency"] is None:
            raise ValueError("Record requests and elapsed time for every attempt")
        cur = pairs.setdefault(key, {})
        if row["version"] in cur:
            raise ValueError("Duplicate pair/version")
        cur[row["version"]] = record
        grouped[kind].append(key)

    def summarize(items):
        verified = sum(row["verified"] for row in items)
        actual = all(row["cost"] is not None for row in items)
        cost = sum(row["cost"] for row in items) if actual else None
        usage = [r for r in items if r["eligible"] is not None and r["read"] is not None]
        if any(r["read"] > r["eligible"] or r["input"] is not None and r["eligible"] > r["input"] for r in usage):
            raise ValueError("Cached tokens cannot exceed measured or total input")
        eligible = sum(r["eligible"] for r in usage)
        return {
            "verified": verified,
            "attempts": len(items),
            "actual_cost": None if cost is None else str(cost),
            "actual_per_verified": None if cost is None or not verified else str(cost / verified),
            "requests": sum(r["requests"] for r in items),
            "input_tokens": sum(r["input"] for r in items) if all(r["input"] is not None for r in items) else None,
            "cache_hit_rate": sum(r["read"] for r in usage) / eligible if eligible else None,
            "cache_measured_input": eligible if usage else None,
            "cache_reported_attempts": len(usage),
            "median_ms": statistics.median(r["latency"] for r in items),
        }

    report = {}
    for workload, cohort in sorted(grouped):
        keys = sorted(set(grouped[workload, cohort]))
        if any(set(pairs[key]) != {baseline, candidate} for key in keys):
            raise ValueError(f"An observation is missing in {workload}/{cohort}")
        old = summarize([pairs[key][baseline] for key in keys])
        new = summarize([pairs[key][candidate] for key in keys])
        a, b = old["actual_per_verified"], new["actual_per_verified"]
        ratio = None if a is None or b is None or Decimal(a) == 0 or new["verified"] < old["verified"] else float(1 - Decimal(b) / Decimal(a))
        report[f"{workload}/{cohort}"] = {baseline: old, candidate: new, "savings_ratio": ratio}
    return report


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("observations_csv")
    cli.add_argument("--baseline", default="1.1.91")
    cli.add_argument("--candidate", required=True)
    cli.add_argument("--reference", action="append", default=[], help="Additional baseline build on the same matched fixtures")
    args = cli.parse_args()
    try:
        with open(args.observations_csv, newline="", encoding="utf-8") as handle:
            reader = csv.DictReader(handle)
            if not REQUIRED.issubset(reader.fieldnames or ()):
                raise ValueError("Missing required observation columns")
            rows = list(reader)
            if args.reference:
                versions = {args.baseline, args.candidate, *args.reference}
                if {row["version"] for row in rows} != versions or len(versions) != 2 + len(args.reference):
                    raise ValueError("Every selected version must appear exactly once per matched observation")
                report = {
                    f"{baseline} vs {args.candidate}": benchmark(
                        [row for row in rows if row["version"] in (baseline, args.candidate)],
                        baseline, args.candidate)
                    for baseline in [args.baseline, *args.reference]
                }
            else:
                report = benchmark(rows, args.baseline, args.candidate)
            print(json.dumps(report, indent=2))
    except (ValueError, OSError) as error:
        cli.error(str(error))
