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

    def test_confirmed_offline_does_not_read_legacy_mobile_data_setting(self):
        with patch.object(upgrade, "run", side_effect=[b"enabled\r\n", b"Wifi is disabled\n", b"", b""]) as run:
            upgrade.offline("emulator-5554")
        self.assertEqual([call.args[3] for call in run.call_args_list[2:]], ["-4", "-6"])
        self.assertTrue(all("settings" not in call.args for call in run.call_args_list))

    def test_missing_wifi_state_and_live_default_routes_fail_closed(self):
        for readings, failure in [
            ([b"enabled", b""], "Wi-Fi"),
            ([b"enabled", b"Wifi is enabled"], "Wi-Fi"),
            ([b"enabled", b"Wifi is disabled", b"default via 10.0.2.2 dev eth0", b""], "IPv4"),
            ([b"enabled", b"Wifi is disabled", b"", b"default via fe80::1 dev eth0"], "IPv6"),
        ]:
            with self.subTest(failure=failure), patch.object(upgrade, "run", side_effect=readings):
                with self.assertRaisesRegex(upgrade.CheckError, failure):
                    upgrade.offline("emulator-5554")

    def test_wait_checks_until_network_has_settled(self):
        with patch.object(upgrade, "offline", side_effect=[upgrade.CheckError("still settling"), None]) as offline, \
             patch.object(upgrade.time, "sleep") as sleep:
            upgrade.wait_offline("emulator-5554")
        self.assertEqual(offline.call_count, 2)
        sleep.assert_called_once_with(1)

    def test_wait_does_not_proceed_if_network_never_settles(self):
        with patch.object(upgrade, "offline", side_effect=upgrade.CheckError("still online")), \
             patch.object(upgrade.time, "sleep") as sleep:
            with self.assertRaisesRegex(upgrade.CheckError, "still online"):
                upgrade.wait_offline("emulator-5554", seconds=0)
        sleep.assert_not_called()

    def test_replacement_rejects_changed_uid(self):
        with patch.object(upgrade, "offline"), patch.object(upgrade, "run", return_value=b"Success\n") as run, patch.object(upgrade, "identity", return_value=["8"]):
            with self.assertRaisesRegex(upgrade.CheckError, "UID"):
                upgrade.install("emulator-5554", "new.apk", 37, "7")
        run.assert_called_once_with("emulator-5554", "install", "--no-streaming", "-r", "new.apk")

    def test_installer_verdict_handles_progress_without_accepting_failures(self):
        self.assertEqual(upgrade.install_status(b"Performing Push Install\r\n Success \r\n\r\n"), "Success")
        self.assertIn("missing", upgrade.install_status(b"Performing Push Install\n"))
        self.assertIn("missing", upgrade.install_status(b"Success\nSuccess\n"))
        self.assertEqual(upgrade.install_status(b"Success\nFailure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]"), "INSTALL_FAILED_UPDATE_INCOMPATIBLE")
        self.assertNotEqual(upgrade.install_status(b"adb: error: transport fault\nSuccess\n"), "Success")

    def test_rehearsal_rejects_a_different_apk_without_adb(self):
        with patch.object(upgrade, "run") as run:
            with self.assertRaisesRegex(upgrade.CheckError, "unchanged public baseline"):
                upgrade.check("emulator-5554", "base.apk", "new.apk", 39, rehearsal=True)
        run.assert_not_called()

    def test_only_seeds_theme_before_replacement(self):
        screen = MagicMock()
        with patch.object(upgrade, "Screen", return_value=screen), \
             patch.object(upgrade, "run", return_value=b"1"), \
             patch.object(upgrade, "identity", return_value=[]), \
             patch.object(upgrade, "offline"), \
             patch.object(upgrade, "install", return_value="7") as install:
            upgrade.check("emulator-5554", "base.apk", "new.apk", 40)
        screen.tap.assert_called_once_with("Dark")
        self.assertEqual([call.args for call in screen.appearance.call_args_list],
                         [(('CircuitScope', 'Home', 'Electro', 'YOUR POCKET ELECTRONICS LAB', 'Explore tools'), 'public 4.7.3 home'),
                          (('CircuitScope', 'Home', 'Electro', 'YOUR POCKET ELECTRONICS LAB', 'Explore tools'), 'public 4.7.3 home'),
                          (('CircuitScope', 'Home', 'Component library', 'Retry', 'Open Electro tools',
                            'Read offline lessons', 'Tools', 'Explore'),
                           'integrated CircuitScope home')])
        self.assertEqual([call.args for call in install.call_args_list],
                         [("emulator-5554", "base.apk", 39),
                          ("emulator-5554", "new.apk", 40, "7")])

    def test_public_475_baseline_uses_integrated_home_and_version_code_41(self):
        screen = MagicMock()
        with patch.object(upgrade, "Screen", return_value=screen), \
             patch.object(upgrade, "run", return_value=b"1"), \
             patch.object(upgrade, "identity", return_value=[]), \
             patch.object(upgrade, "offline"), \
             patch.object(upgrade, "install", return_value="7") as install:
            upgrade.check("emulator-5554", "public-475.apk", "candidate.apk", 42, baseline_475=True)
        expected_home = upgrade.INTEGRATED_HOME
        self.assertEqual([call.args for call in screen.appearance.call_args_list],
                         [(expected_home, "public 4.7.5 home"),
                          (expected_home, "public 4.7.5 home"),
                          (expected_home, "integrated CircuitScope home")])
        self.assertEqual([call.args for call in install.call_args_list],
                         [("emulator-5554", "public-475.apk", 41),
                          ("emulator-5554", "candidate.apk", 42, "7")])

    def test_public_500_baseline_validates_new_home_and_keeps_uid(self):
        screen = MagicMock()
        with patch.object(upgrade, "Screen", return_value=screen), \
             patch.object(upgrade, "run", return_value=b"1"), \
             patch.object(upgrade, "identity", return_value=[]), \
             patch.object(upgrade, "offline"), \
             patch.object(upgrade, "install", return_value="7") as install:
            upgrade.check("emulator-5554", "public-500.apk", "candidate.apk", 43, baseline_500=True)
        self.assertEqual(screen.appearance.call_args_list[-1].args[0], upgrade.ELECTRO_FIRST_HOME)
        self.assertIn("Learn", upgrade.ELECTRO_FIRST_HOME)
        self.assertEqual([call.args for call in install.call_args_list],
                         [("emulator-5554", "public-500.apk", 42),
                          ("emulator-5554", "candidate.apk", 43, "7")])
        screen.tap.assert_called_once_with("Dark")

    def test_public_501_baseline_validates_new_home_and_keeps_uid(self):
        screen = MagicMock()
        with patch.object(upgrade, "Screen", return_value=screen), \
             patch.object(upgrade, "run", return_value=b"1"), \
             patch.object(upgrade, "identity", return_value=[]), \
             patch.object(upgrade, "offline"), \
             patch.object(upgrade, "install", return_value="7") as install:
            upgrade.check("emulator-5554", "public-501.apk", "candidate.apk", 44, baseline_501=True)
        self.assertEqual(screen.appearance.call_args_list[-1].args[0], upgrade.ELECTRO_FIRST_HOME)
        self.assertEqual([call.args for call in install.call_args_list],
                         [("emulator-5554", "public-501.apk", 43),
                          ("emulator-5554", "candidate.apk", 44, "7")])
        screen.tap.assert_called_once_with("Dark")

    def test_public_501_rejects_stale_candidate_and_conflicting_baselines(self):
        with patch.object(upgrade, "run") as run:
            with self.assertRaisesRegex(upgrade.CheckError, "5.0.1 baseline requires a newer"):
                upgrade.check("emulator-5554", "base.apk", "candidate.apk", 43, baseline_501=True)
            with self.assertRaisesRegex(upgrade.CheckError, "Choose only one"):
                upgrade.check("emulator-5554", "base.apk", "candidate.apk", 44,
                              baseline_500=True, baseline_501=True)
        run.assert_not_called()

    def test_public_502_baseline_validates_new_home_and_keeps_uid(self):
        screen = MagicMock()
        with patch.object(upgrade, "Screen", return_value=screen), \
             patch.object(upgrade, "run", return_value=b"1"), \
             patch.object(upgrade, "identity", return_value=[]), \
             patch.object(upgrade, "offline"), \
             patch.object(upgrade, "install", return_value="7") as install:
            upgrade.check("emulator-5554", "public-502.apk", "candidate.apk", 45, baseline_502=True)
        self.assertEqual(screen.appearance.call_args_list[-1].args[0], upgrade.ELECTRO_FIRST_HOME)
        self.assertEqual([call.args for call in install.call_args_list],
                         [("emulator-5554", "public-502.apk", 44),
                          ("emulator-5554", "candidate.apk", 45, "7")])
        screen.tap.assert_called_once_with("Dark")

    def test_public_502_rejects_stale_candidate_and_conflicting_baselines(self):
        with patch.object(upgrade, "run") as run:
            with self.assertRaisesRegex(upgrade.CheckError, "5.0.2 baseline requires a newer"):
                upgrade.check("emulator-5554", "base.apk", "candidate.apk", 44, baseline_502=True)
            with self.assertRaisesRegex(upgrade.CheckError, "Choose only one"):
                upgrade.check("emulator-5554", "base.apk", "candidate.apk", 45,
                              baseline_501=True, baseline_502=True)
        run.assert_not_called()

    def test_public_475_baseline_rejects_stale_candidate_or_conflicting_baseline(self):
        with patch.object(upgrade, "run") as run:
            with self.assertRaisesRegex(upgrade.CheckError, "4.7.5 baseline requires a newer"):
                upgrade.check("emulator-5554", "base.apk", "candidate.apk", 41, baseline_475=True)
            with self.assertRaisesRegex(upgrade.CheckError, "Choose only one"):
                upgrade.check("emulator-5554", "base.apk", "candidate.apk", 42,
                              baseline_474=True, baseline_475=True)
        run.assert_not_called()


if __name__ == "__main__":
    unittest.main()
