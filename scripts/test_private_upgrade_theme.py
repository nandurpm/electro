"""Unit tests only; no emulator, signing secrets or real devices."""
import unittest
from unittest.mock import MagicMock, patch
from xml.etree.ElementTree import XML

import check_private_upgrade_theme as upgrade


class PrivateUpgradeTests(unittest.TestCase):
    def test_bounds_reject_empty_or_malformed_coordinates(self):
        self.assertEqual(upgrade.center("[2,4][10,20]"), (6, 12))
        for invalid in ("[2,4][2,20]", "bad", "[-1,4][10,20]"):
            self.assertIsNone(upgrade.center(invalid))

    def test_dark_must_actually_be_selected(self):
        chip = XML('<node checked="true"><node text="Dark"/></node>')
        self.assertTrue(upgrade.selected([chip], "Dark"))
        self.assertFalse(upgrade.selected([chip], "Light"))
        chip.set("checked", "false")
        self.assertFalse(upgrade.selected([chip], "Dark"))

    def test_refuses_physical_device_without_adb(self):
        with patch.object(upgrade, "run") as run:
            with self.assertRaisesRegex(upgrade.CheckError, "disposable"):
                upgrade.check("usb-device", "base.apk", "new.apk", 37)
        run.assert_not_called()

    def test_install_aborts_when_network_enabled(self):
        with patch.object(upgrade, "run", return_value=b"0") as run:
            with self.assertRaisesRegex(upgrade.CheckError, "network"):
                upgrade.install("emulator-5554", "base.apk", 36)
        self.assertFalse(any(call.args[1] == "install" for call in run.call_args_list))

    def test_replacement_rejects_changed_uid(self):
        with patch.object(upgrade, "offline"), patch.object(upgrade, "run", return_value=b"Success\n") as run, patch.object(upgrade, "identity", return_value=["8"]):
            with self.assertRaisesRegex(upgrade.CheckError, "UID"):
                upgrade.install("emulator-5554", "new.apk", 37, "7")
        run.assert_called_once_with("emulator-5554", "install", "-r", "new.apk")

    def test_only_seeds_theme_before_replacement(self):
        screen = MagicMock()
        with patch.object(upgrade, "Screen", return_value=screen), \
             patch.object(upgrade, "run", return_value=b"1"), \
             patch.object(upgrade, "identity", return_value=[]), \
             patch.object(upgrade, "offline"), \
             patch.object(upgrade, "install", return_value="7") as install:
            upgrade.check("emulator-5554", "base.apk", "new.apk", 37)
        screen.tap.assert_called_once_with("Dark")
        self.assertEqual([call.args for call in screen.appearance.call_args_list],
                         [("ELECTRO",), ("ELECTRO",), ("CircuitScope",)])
        self.assertEqual(install.call_args_list[-1].args, ("emulator-5554", "new.apk", 37, "7"))


if __name__ == "__main__":
    unittest.main()
