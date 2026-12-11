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
        if args == ("shell", "ip", "link", "show"):
            if self.uid != b"0":
                raise theme.CheckError("Android 15 denied link enumeration to shell")
            return (
                b"1: lo: <LOOPBACK,UP,LOWER_UP> mtu 65536\n"
                b"    link/loopback 00:00:00:00:00:00\n"
                b"2: eth0@if3: <BROADCAST,MULTICAST,"
                + (b"UP,LOWER_UP" if self.link_up else b"LOWER_UP")
                + b"> mtu 1500\n    link/ether 52:54:00:12:34:56\n"
            )
        if args == ("shell", "ip", "link", "set", "dev", "eth0", "down"):
            if self.break_link:
                raise theme.CheckError("guest rejected link operation")
            self.link_up = self.keep_link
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
        self.break_link = self.keep_route = self.keep_link = False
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
        unroot = self.log.index(("unroot",))
        link_checks = [i for i, cmd in enumerate(self.log) if cmd == ("shell", "ip", "link", "show")]
        self.assertEqual(len(link_checks), 2)
        self.assertTrue(all(i < unroot for i in link_checks))
        self.assertIn(("shell", "ip", "-6", "route", "show", "table", "all"), self.log[unroot:])
        self.assertEqual(self.log.count(("shell", "ip", "-4", "route", "show", "table", "all")), 2)

    def test_unchanged_route_still_blocks_future_signing(self):
        self.keep_route = True
        with patch.object(theme.time, "monotonic", side_effect=[0, 30]):
            with self.assertRaisesRegex(theme.CheckError, "IPv4 default route remains"):
                theme.isolate_disposable(self.SERIAL)
        self.assertEqual(self.uid, b"2000")

    def test_interface_that_stays_up_stops_run_and_still_unroots(self):
        self.keep_link = True
        with self.assertRaisesRegex(theme.CheckError, "interface is still up"):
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

    def test_malformed_or_empty_listing_fails_closed(self):
        for output in (b"", b"2: eth0: <UP>\n", b"1: lo: <UP>\nnot a header"):
            with patch.object(theme, "run", return_value=output):
                with self.assertRaisesRegex(theme.CheckError, "interface listing"):
                    theme.active_links(self.SERIAL)

    def test_default_route_parser_recognizes_linkdown_not_unreachable(self):
        for route in (b"default dev eth0 linkdown", b"unicast default dev eth0", b"0.0.0.0/0 dev eth0", b"::/0 dev eth0"):
            self.assertTrue(theme.default_routes(route))
        self.assertFalse(theme.default_routes(b"unreachable default dev lo table unspec"))
