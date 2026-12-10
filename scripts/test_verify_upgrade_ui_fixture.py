"""Focused synthetic tests for the read-only snapshot checker."""
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET

import verify_upgrade_ui_fixture as check


class VerifyUpgradeUiFixture(unittest.TestCase):
    def setUp(self):
        fixture = tempfile.TemporaryDirectory()
        self.addCleanup(fixture.cleanup)
        self.root = Path(fixture.name)
        for stage, labels in (("before", check.BASELINE_HOME), ("after", check.INTEGRATED_HOME)):
            (self.root / stage).mkdir()
            self.write(stage, "home", *labels)
            self.write(stage, "appearance", "Appearance", ("Light", {"selected": "true"}))
            self.write(stage, "favorites", "Your favorites", "Ohm’s Law")
            self.write(stage, "history", "Saved calculations", "Ohm’s Law\n17 V\n2 kΩ\n8.5 mA\n144.5 mW")
            edit = {"class": "android.widget.EditText"}
            self.write(stage, "calculator", "Ohm’s Law", ("17", edit), ("2000", edit), "8.5 mA\n144.5 mW")

    def write(self, stage, page, *rows):
        hierarchy = ET.Element("hierarchy")
        for entry in rows:
            label, attributes = entry if isinstance(entry, tuple) else (entry, {})
            ET.SubElement(hierarchy, "node", {"package": check.PACKAGE, "text": label, **attributes})
        ET.ElementTree(hierarchy).write(self.root / stage / (page + ".xml"), encoding="utf-8")

    def test_valid_fixture(self):
        check.verify(self.root)

    def test_wrong_brand(self):
        self.write("after", "home", *check.BASELINE_HOME)
        with self.assertRaisesRegex(check.FixtureError, "upgrade: brand"):
            check.verify(self.root)

    def test_theme_visible_but_not_selected(self):
        self.write("after", "appearance", "Appearance", "Light", ("Dark", {"checked": "true"}))
        with self.assertRaisesRegex(check.FixtureError, "Light theme"):
            check.verify(self.root)

    def test_checked_parent_may_label_light(self):
        outer = ET.Element("node", {"package": check.PACKAGE, "checked": "true"})
        ET.SubElement(outer, "node", {"package": check.PACKAGE, "text": "Light"})
        self.assertTrue(check.light_chosen([outer]))

    def test_history_screen_cannot_stand_in_for_a_favorite(self):
        self.write("after", "favorites", "Your favorites", "Ohm’s Law\n8.5 mA\n144.5 mW")
        with self.assertRaisesRegex(check.FixtureError, "favorite"):
            check.verify(self.root)

    def test_wrong_result_or_split_rows_do_not_pass(self):
        self.write("after", "history", "Saved calculations", "Ohm’s Law 17 V 2 kΩ 108.5 mA 144.5 mW",
                   "Ohm’s Law 17 V 2 kΩ 8.5 mA 150 mW")
        with self.assertRaisesRegex(check.FixtureError, "saved Ohm"):
            check.verify(self.root)

    def test_mismatched_input_without_editable_field(self):
        self.write("after", "calculator", "Ohm’s Law", "17", "2000", "8.5 mA 144.5 mW")
        with self.assertRaisesRegex(check.FixtureError, "prefilled"):
            check.verify(self.root)

    def test_inactive_screen_or_third_party_nodes_not_evidence(self):
        self.write("before", "home", ("CircuitScope", {"package": "example.overlay"}), "Home", "Tools")
        with self.assertRaisesRegex(check.FixtureError, "baseline: brand"):
            check.verify(self.root)

    def test_rejects_xml_entities(self):
        (self.root / "before" / "home.xml").write_text('<!DOCTYPE hierarchy [<!ENTITY x "ELECTRO">]><hierarchy/>')
        with self.assertRaisesRegex(check.FixtureError, "unsupported XML"):
            check.verify(self.root)

    def test_missing_snapshot_is_failure(self):
        (self.root / "after" / "calculator.xml").unlink()
        with self.assertRaisesRegex(check.FixtureError, "unavailable"):
            check.verify(self.root)


if __name__ == "__main__":
    unittest.main()
