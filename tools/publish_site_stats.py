#!/usr/bin/env python3
"""Export the latest complete Pi Hub sample as an anonymous public website feed."""

import argparse
import json
import os
import tempfile
from datetime import datetime, timezone
from pathlib import Path


def publish(history_path, output_path):
    history = json.loads(history_path.read_text(encoding="utf-8"))
    fields = ("t", "total_users", "gh_total", "active_24h")
    samples = (
        sample for sample in history["samples"]
        if all(type(sample.get(field)) is int and sample[field] >= 0 for field in fields)
        and sample["t"] > 0
        and sample["active_24h"] <= sample["total_users"]
    )
    sample = max(samples, key=lambda entry: entry["t"], default=None)
    if sample is None:
        raise ValueError("Pi Hub has no complete Hyper120 stats sample")

    data = {
        "sampled_at": datetime.fromtimestamp(sample["t"], timezone.utc).isoformat(),
        "installs": sample["total_users"],
        "github_downloads": sample["gh_total"],
        "active_24h": sample["active_24h"],
    }
    with tempfile.NamedTemporaryFile(
        mode="w", encoding="utf-8", prefix=".stats-", dir=output_path.parent, delete=False
    ) as staged:
        staged_path = Path(staged.name)
        try:
            json.dump(data, staged, separators=(",", ":"))
            staged.write("\n")
            staged.close()
            staged_path.chmod(0o644)
            os.replace(staged_path, output_path)
        finally:
            staged_path.unlink(missing_ok=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("history", type=Path, help="Pi Hub Hyper120 history JSON")
    parser.add_argument("output", type=Path, help="Public stats.json destination")
    args = parser.parse_args()
    publish(args.history, args.output)
