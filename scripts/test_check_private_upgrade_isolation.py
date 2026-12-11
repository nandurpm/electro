"""Verify offline guest gating with synthetic ADB output; never touch an emulator."""
import unittest
from unittest.mock import patch

import check_private_upgrade_theme as theme


class IsolationTests(unittest.TestCase):
    SERIAL = "emulator-5554"

    def fake(self, serial, *args):
        self.assertEqual(self.SERIAL, serial)
        self.log.append(args)
        if args == ("emu", "avd", "name"):
            return b"electro-smoke\nOK\n"
        if args[:2] == ("shell", "getprop"):
            return b"1\n"
        if args == ("root",):
            self.uid = b"0"
        if args == ("unroot",):
            self.uid = b"2000"
        if args == ("shell", "id", "-u"):
            return self.uid
        if args == ("shell", "ip", "-o", "link", "show", "up"):
            return b"1: lo: <LOOPBACK,UP>\n" + (b"2: eth0@if3: <UP>\n" if self.link_up else b"")
        if args == ("shell", "ip", "link", "set", "dev", "eth0", "down"):
            if self.break_link:
                raise theme.CheckError("guest rejected link operation")
            self.link_up = False
        if args == ("shell", "ip", "-4", "route", "show", "table", "all"):
            return b"default via 10.0.2.2 dev eth0 table 1024 linkdown\n" if self.route else b""
        if args == ("shell", "ip", "-4", "route", "flush", "table", "all", "exact", "default"):
            self.route = self.keep_route
        if args == ("shell", "cmd", "connectivity", "airplane-mode"):
            return b"enabled\n"
        if args == ("shell", "cmd", "wifi", "status"):
            return b"Wifi is disabled\n"
        return b""

    def setUp(self):
        self.uid = b"2000"
        self.link_up = self.route = True
        self.break_link = self.keep_route = False
        self.log = []
        run = patch.object(theme, "run", side_effect=self.fake)
        self.addCleanup(run.stop)
        run.start()

    def test_virtual_ethernet_is_disabled_and_route_removed_then_unrooted(self):
        theme.isolate_disposable(self.SERIAL)
        self.assertFalse(self.link_up)
        self.assertFalse(self.route)
        self.assertEqual(self.uid, b"2000")
        self.assertIn(("shell", "ip", "link", "set", "dev", "eth0", "down"), self.log)
        self.assertLess(self.log.index(("unroot",)), len(self.log)-3)
        self.assertEqual(self.log.count(("shell", "ip", "-4", "route", "show", "table", "all")), 2)

    def test_unchanged_route_still_blocks_future_signing(self):
        self.keep_route = True
        with patch.object(theme.time, "monotonic", side_effect=[0, 30]):
            with self.assertRaisesRegex(theme.CheckError, "IPv4 default route remains"):
                theme.isolate_disposable(self.SERIAL)
        self.assertEqual(self.uid, b"2000")

    def test_root_is_removed_even_when_link_shutdown_fails(self):
        self.break_link = True
        with self.assertRaisesRegex(theme.CheckError, "guest rejected"):
            theme.isolate_disposable(self.SERIAL)
        self.assertEqual(self.uid, b"2000")

    def test_physical_device_is_rejected_before_any_adb_command(self):
        with self.assertRaisesRegex(theme.CheckError, "physical device"):
            theme.isolate_disposable("USB-123")
        self.assertEqual(self.log, [])

    def test_default_route_parser_recognizes_linkdown_not_unreachable(self):
        for route in (b"default dev eth0 linkdown", b"unicast default dev eth0", b"0.0.0.0/0 dev eth0", b"::/0 dev eth0"):
            self.assertTrue(theme.default_routes(route))
        self.assertFalse(theme.default_routes(b"unreachable default dev lo table unspec"))
