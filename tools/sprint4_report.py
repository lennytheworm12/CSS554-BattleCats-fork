"""Summarize JaCoCo coverage and cyclomatic complexity using only Python's standard library."""
import argparse
import csv
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", type=Path,
                        default=Path("build/reports/jacoco/test/jacocoTestReport.xml"))
    parser.add_argument("--output", type=Path,
                        default=Path("build/reports/sprint4/complexity.csv"))
    args = parser.parse_args()
    root = ET.parse(args.report).getroot()
    counter = root.find("./counter[@type='LINE']")
    if counter is None:
        raise ValueError("JaCoCo report has no total line counter")
    covered, missed = int(counter.get("covered")), int(counter.get("missed"))
    total = covered + missed
    ratio = covered / total if total else 0
    print(f"Line coverage: {covered}/{total} ({ratio:.2%}); Sprint 4 requires >70%")
    rows = []
    for cls in root.findall(".//class"):
        for method in cls.findall("method"):
            complexity = method.find("./counter[@type='COMPLEXITY']")
            if complexity is not None:
                rows.append({
                    "class": cls.get("name"), "method": method.get("name"),
                    "descriptor": method.get("desc"), "line": method.get("line", ""),
                    "complexity": int(complexity.get("covered")) + int(complexity.get("missed")),
                    "missed_complexity": int(complexity.get("missed")),
                })
    rows.sort(key=lambda row: (-row["complexity"], row["class"], row["method"]))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=[
            "class", "method", "descriptor", "line", "complexity", "missed_complexity"])
        writer.writeheader()
        writer.writerows(rows)
    for row in rows[:10]:
        print(f"{row['complexity']:3}  {row['class']}.{row['method']} line {row['line']}")
    print(f"All {len(rows)} methods: {args.output}")
    return 0 if ratio > 0.70 else 1


if __name__ == "__main__":
    sys.exit(main())
