#!/usr/bin/env python3
"""Collects the useful lines of a failed CI build into a single GitHub annotation.

GitHub caps annotations at 10 per step, so everything is joined into one
message: Kotlin compiler errors, failed unit tests and lint errors.
"""
import glob
import pathlib
import re
import xml.etree.ElementTree as ET

lines = []

log = pathlib.Path("gradle-output.log")
if log.exists():
    log_lines = log.read_text(errors="replace").splitlines()
    for index, line in enumerate(log_lines):
        if re.match(r"^\s*(e: |w: .*error|ERROR:)", line) or "FAILED" in line:
            lines.append(line.strip())
        elif line.startswith("* What went wrong"):
            # Gradle explains the failure on the next few lines, up to "* Try".
            for detail in log_lines[index:index + 12]:
                if detail.startswith("* Try"):
                    break
                if detail.strip():
                    lines.append(detail.strip())

for report in glob.glob("app/build/test-results/**/*.xml", recursive=True):
    root = ET.parse(report).getroot()
    for case in root.iter("testcase"):
        for failure in list(case.findall("failure")) + list(case.findall("error")):
            message = (failure.get("message") or "").splitlines()[0:1]
            lines.append(f"TEST {case.get('classname')}.{case.get('name')}: {' '.join(message)}")

for report in glob.glob("app/build/reports/lint-results-*.xml"):
    root = ET.parse(report).getroot()
    for issue in root.iter("issue"):
        if issue.get("severity") not in ("Error", "Fatal"):
            continue
        location = issue.find("location")
        where = ""
        if location is not None:
            where = f"{location.get('file', '').split('/app/')[-1]}:{location.get('line', '?')}"
        lines.append(f"LINT {issue.get('id')} {where} {issue.get('message')}")

seen = []
for line in lines:
    if line not in seen:
        seen.append(line)

message = "\n".join(seen[:150]) or "Build failed; no compiler, test or lint errors were found in the reports."
message = message.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
print(f"::error title=Build failure summary::{message}")
