#!/usr/bin/env python3
"""Check read-only UIAutomator snapshots of the disposable CircuitScope upgrade fixture."""
from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.electrokit.app"
OHMS = "Ohm's Law"
# Exact readiness markers observed in the public baseline and current offline integrated home.
BASELINE_HOME = ("CircuitScope", "Home", "Electro", "YOUR POCKET ELECTRONICS LAB", "Explore tools")
INTEGRATED_HOME = (
    "CircuitScope", "Home", "Component library", "Retry", "Open Electro tools",
    "Read offline lessons", "Tools", "Explore",
)
MAX_SNAPSHOT = 512 * 1024
RESULT_CURRENT = re.compile(r"(?<![\d.])8\.5\s*mA(?!\w)")
RESULT_POWER = re.compile(r"(?<![\d.])144\.5\s*mW(?!\w)")
VOLTAGE = re.compile(r"(?<![\d.])17\s*V(?!\w)")
RESISTANCE = re.compile(r"(?<![\d.])(?:2\s*k|2000\s*)Ω(?!\w)")


class FixtureError(ValueError):
    """Evidence was unavailable or did not match the seeded UI fixture."""


def normal(raw: str) -> str:
    """Normalize Compose whitespace, apostrophes and the equivalent ohm symbols."""
    return " ".join(raw.replace("’", "'").replace("Ω", "Ω").split())


def text(node: ET.Element) -> str:
    """Read the Compose UIAutomator text attribute, never unrelated metadata."""
    return normal(node.get("text", ""))


def app_nodes(path: Path) -> list[ET.Element]:
    """Read bounded, package-scoped UI XML and reject irrelevant screens."""
    try:
        with path.open("rb") as handle:
            raw = handle.read(MAX_SNAPSHOT + 1)
        if len(raw) > MAX_SNAPSHOT or re.search(br"<!\s*(?:DOCTYPE|ENTITY)\b", raw, re.I):
            raise FixtureError(f"{path.name}: unsupported XML")
        if b"\x00" in raw:
            raise FixtureError(f"{path.name}: expected UTF-8 UIAutomator XML")
        root = ET.fromstring(raw)
    except (ET.ParseError, OSError):
        raise FixtureError(f"{path.name}: malformed or unavailable UI snapshot") from None
    if root.tag != "hierarchy":
        raise FixtureError(f"{path.name}: expected a UIAutomator hierarchy")
    nodes = [node for node in root.iter("node") if node.get("package") == PACKAGE]
    if not nodes:
        raise FixtureError(f"{path.name}: no CircuitScope application nodes")
    return nodes


def require(value: bool, stage: str, failure: str) -> None:
    """Fail with only the expected checkpoint label, not raw snapshot content."""
    if not value:
        raise FixtureError(f"{stage}: {failure}")


def exact(nodes: list[ET.Element], label: str) -> bool:
    """Require the complete node text; substrings do not count."""
    return any(text(node) == label for node in nodes)


def light_chosen(nodes: list[ET.Element]) -> bool:
    """Match a checked Light chip, directly or via a single labelled child."""
    for node in nodes:
        if node.get("selected") != "true" and node.get("checked") != "true":
            continue
        labels = {text(child) for child in node.iter("node")
                  if child.get("package") == PACKAGE and text(child)}
        if labels == {"Light"}:
            return True
    return False


def known_result(value: str) -> bool:
    """Look for both expected results in one node, never across unrelated rows."""
    return bool(RESULT_CURRENT.search(value) and RESULT_POWER.search(value))


def verify_stage(folder: Path, home_labels: tuple[str, ...], prefix: str) -> None:
    """Verify one set of cold-start UI assertions for the same synthetic data."""
    home = app_nodes(folder / "home.xml")
    require(all(exact(home, label) for label in home_labels),
            prefix, "brand and expected offline home not found")

    appearance = app_nodes(folder / "appearance.xml")
    require(exact(appearance, "Appearance") and light_chosen(appearance),
            prefix, "Light theme was not selected")

    favorites = app_nodes(folder / "favorites.xml")
    require(exact(favorites, "Your favorites") and exact(favorites, OHMS),
            prefix, "the seeded Ohm’s Law favorite was not shown")

    history = app_nodes(folder / "history.xml")
    require(exact(history, "Saved calculations"), prefix, "saved calculations view not shown")
    require(any(text(node).startswith(OHMS + " ") and VOLTAGE.search(text(node))
                and RESISTANCE.search(text(node)) and known_result(text(node))
                for node in history), prefix, "the expected saved Ohm’s Law calculation was not shown")

    calculator = app_nodes(folder / "calculator.xml")
    inputs = {text(node) for node in calculator if node.get("class") == "android.widget.EditText"}
    require(exact(calculator, OHMS) and {"17", "2000"} <= inputs,
            prefix, "the seeded calculator inputs were not prefilled")
    require(any(known_result(text(node)) for node in calculator),
            prefix, "the expected calculator result was not shown")


def verify(root: Path) -> None:
    """Check baseline cold start and replacement cold start against one fixture."""
    verify_stage(root / "before", BASELINE_HOME, "baseline")
    verify_stage(root / "after", INTEGRATED_HOME, "upgrade")


def main() -> int:
    """Read synthetic/disposable-emulator snapshots and print a sanitized result."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("snapshot_dir", type=Path)
    args = parser.parse_args()
    try:
        verify(args.snapshot_dir)
    except FixtureError as exc:
        print(f"UI fixture verification failed: {exc}", file=sys.stderr)
        return 1
    print("UI fixture evidence passed: brand, theme, favorite, saved result and calculator inputs.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
