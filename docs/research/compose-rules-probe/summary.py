#!/usr/bin/env python3
"""Counts the findings of the `compose:` rules in the ktlint JSON reports `probe` wrote.

    python3 summary.py <directory of reports> [<path to ComposeRules.kt>]

Prints one line per rule — all findings, how many sit in a test source set, how many repositories —
then the same per repository, then where each rule fired most. With the second argument it also
prints what the rules `sborka.lint` switches on cost, read from the list the convention itself
uses, so the number in the documentation and the list in the jar cannot be two different lists.

The standard rules and kapkan's are in the reports too and are ignored: the checkouts are linted by
those already.
"""

import collections
import json
import pathlib
import re
import sys

BACKSLASH = chr(92)


def source_set(path: str) -> str:
    found = re.search(r"/src/([A-Za-z0-9]+)/", path)
    return found.group(1) if found else "?"


def main() -> int:
    reports = sorted(pathlib.Path(sys.argv[1]).glob("*.json"))
    enabled: list[str] = []
    if len(sys.argv) > 2:
        source = pathlib.Path(sys.argv[2]).read_text(encoding="utf-8")
        block = source[source.index("val enabled"):]
        enabled = re.findall(r'"([a-z-]+)"', block[: block.index(")")])

    by_rule: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)
    in_tests: collections.Counter = collections.Counter()
    files: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)
    totals: collections.Counter = collections.Counter()
    for report in reports:
        repo = report.stem
        totals[repo] += 0
        text = report.read_text(encoding="utf-8").strip()
        for entry in json.loads(text) if text else []:
            path = entry["file"].replace(BACKSLASH, "/")
            for error in entry["errors"]:
                rule = error["rule"]
                if not rule.startswith("compose:"):
                    continue
                rule = rule.removeprefix("compose:")
                by_rule[rule][repo] += 1
                files[rule][f"{repo}/{path}"] += 1
                totals[repo] += 1
                if source_set(path).lower().endswith("test"):
                    in_tests[rule] += 1

    loud = [r for r in totals if totals[r]]
    silent = [r for r in totals if not totals[r]]
    print(f"{len(reports)} checkouts, {len(loud)} with findings, {sum(totals.values())} findings")
    print(f"no findings: {', '.join(silent) or 'none'}\n")

    print("| rule | findings | of them in a test source set | repositories |")
    print("|---|---|---|---|")
    for rule, counts in sorted(by_rule.items(), key=lambda kv: (-sum(kv[1].values()), kv[0])):
        print(f"| `{rule}` | {sum(counts.values())} | {in_tests[rule]} | {len(counts)} |")
    print()

    print("| repository | findings |" + (" of the rules switched on |" if enabled else ""))
    print("|---|---|" + ("---|" if enabled else ""))
    for repo in sorted(loud, key=lambda r: (-totals[r], r)):
        on = sum(by_rule[rule][repo] for rule in enabled)
        print(f"| {repo} | {totals[repo]} |" + (f" {on} |" if enabled else ""))
    print()

    if enabled:
        on_total = sum(sum(by_rule[rule].values()) for rule in enabled)
        on_repos = {repo for rule in enabled for repo in by_rule[rule]}
        print(f"switched on: {len(enabled)} rules, {on_total} findings in {len(on_repos)} repositories")
        for rule in enabled:
            print(f"  {rule}: {sum(by_rule[rule].values())}")
        unknown = [rule for rule in enabled if not sum(by_rule[rule].values())]
        print(f"  never fired here: {', '.join(unknown) or 'none'}\n")

    for rule, counter in sorted(files.items(), key=lambda kv: (-sum(kv[1].values()), kv[0])):
        top = ", ".join(f"{name.rsplit('/', 1)[-1]} ({n})" for name, n in counter.most_common(3))
        print(f"{rule}: {len(counter)} files; most in {top}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
