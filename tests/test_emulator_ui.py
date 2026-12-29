"""Emulator preflight must never suppress a product ANR or alter a personal device."""
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'scripts'))
from device_smoke import PACKAGE, check_anrs, prepare_emulator_home, read_ui


class EmulatorUiTests(unittest.TestCase):
    def test_retry_missing_dump_without_reusing_an_old_window(self):
        pulls = 0
        def shell(*args):
            nonlocal pulls
            if args[0] == "pull":
                pulls += 1
                if pulls == 1:
                    raise RuntimeError("no remote file")
                Path(args[-1]).write_text("<hierarchy/>")
        with TemporaryDirectory() as output, patch("device_smoke.adb", side_effect=shell) as device, patch("device_smoke.time.sleep"):
            self.assertEqual(read_ui(Path(output), "window").tag, "hierarchy")
            self.assertEqual(sum(call.args[1] == "rm" for call in device.call_args_list), 2)

    def test_persistent_missing_dump_still_fails(self):
        with patch("device_smoke.adb", side_effect=["", "", RuntimeError("missing")] * 3), patch("device_smoke.time.sleep"):
            with self.assertRaisesRegex(RuntimeError, "missing"):
                read_ui(Path("."), "window")

    def test_stock_home_uses_complete_focus_dump_and_waits_for_stability(self):
        component = 'com.google.android.apps.nexuslauncher/.NexusLauncherActivity'
        def shell(*args):
            if args == ('shell', 'getprop', 'ro.kernel.qemu'): return '1'
            if 'resolve-activity' in args: return component
            if 'force-stop' in args: return ''
            if 'start' in args: return 'Status: ok'
            if args == ('shell', 'dumpsys', 'window'):
                return 'mCurrentFocus=Window{123 u0 com.google.android.apps.nexuslauncher/com.google.android.apps.nexuslauncher.NexusLauncherActivity}'
            raise AssertionError('Expected the complete focus dump, got: ' + str(args))
        with patch('device_smoke.adb', side_effect=shell) as device, \
             patch('device_smoke.time.monotonic', side_effect=[0, 0, 1.1]), patch('device_smoke.time.sleep'):
            prepare_emulator_home()
        self.assertEqual(sum(call.args == ('shell', 'dumpsys', 'window') for call in device.call_args_list), 2)

    def test_preview_returns_home_role_without_stopping_either_launcher(self):
        component = 'com.google.android.apps.nexuslauncher/.NexusLauncherActivity'
        focus = 'mCurrentFocus=Window{123 u0 ' + component + '}'
        replies = ['1', component, 'Success', component, 'Status: ok', focus, focus]
        with patch('device_smoke.adb', side_effect=replies) as device, \
             patch('device_smoke.time.monotonic', side_effect=[0, 0, 1.1]), patch('device_smoke.time.sleep'):
            prepare_emulator_home(restore=True)
        calls = [call.args for call in device.call_args_list]
        self.assertIn(('shell', 'cmd', 'package', 'set-home-activity', component), calls)
        self.assertNotIn('-p', calls[3])
        self.assertFalse(any('force-stop' in args for args in calls))

    def test_explicit_activity_start_cannot_mask_failed_home_assignment(self):
        component = 'com.android.launcher3/.Launcher'
        replies = ['1', 'No activity found', component, 'Success', PACKAGE + '/.MainActivity']
        with patch('device_smoke.adb', side_effect=replies) as device:
            with self.assertRaisesRegex(RuntimeError, 'did not restore stock Home'):
                prepare_emulator_home(restore=True)
        self.assertFalse(any('start' in call.args for call in device.call_args_list))

    def test_preview_anr_during_home_integration_also_fails(self):
        event = f'I am_anr : [0,8642,{PACKAGE},0,Input dispatching timed out]'
        with TemporaryDirectory() as output, patch('device_smoke.adb', return_value=event):
            with self.assertRaisesRegex(RuntimeError, 'launcher.preview'):
                check_anrs(Path(output), 'system-home', 'dev.vitreo.launcher.debug', PACKAGE)
            self.assertEqual((Path(output) / 'system-home-events.txt').read_text(), event)

    def test_personal_device_is_rejected_before_any_mutation(self):
        with patch('device_smoke.adb', return_value='0') as device:
            with self.assertRaisesRegex(RuntimeError, 'disposable emulator'):
                prepare_emulator_home()
        self.assertEqual(device.call_args_list[0].args, ('shell', 'getprop', 'ro.kernel.qemu'))
        self.assertEqual(device.call_count, 1)

    def test_unknown_home_is_not_force_stopped(self):
        with patch('device_smoke.adb', side_effect=['1', 'other.launcher/.Home', 'other.launcher/.Home']) as device:
            with self.assertRaisesRegex(RuntimeError, 'No known stock'):
                prepare_emulator_home()
        self.assertFalse(any('force-stop' in call.args for call in device.call_args_list))

    def test_product_anr_after_stock_reset_fails_without_a_retry(self):
        component = 'com.google.android.apps.nexuslauncher/.NexusLauncherActivity'
        with patch('device_smoke.adb', side_effect=['1', component, '', 'Status: ok',
                'mCurrentFocus=Window{Application Not Responding: dev.vitreo.launcher.debug}']) as device:
            with self.assertRaisesRegex(RuntimeError, 'ANR blocks emulator UI'):
                prepare_emulator_home()
        stops = [call.args for call in device.call_args_list if 'force-stop' in call.args]
        self.assertEqual(stops, [('shell', 'am', 'force-stop', 'com.google.android.apps.nexuslauncher')])

