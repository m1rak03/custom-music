"""Verify fail-fast behaviour without running Minecraft or any third-party native runtime."""
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest
import os

SCRIPT = Path(__file__).with_name('run_native_client_smoke.py')
PASS = "p=root/'engineering-captures/result.txt';p.parent.mkdir();p.write_text('PASS: test marker');"


@unittest.skipUnless(os.name == 'posix', 'native smoke uses Linux process groups')
class NativeClientRunnerTest(unittest.TestCase):
    def run_case(self, code, limit=10):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root/'ENGINEERING_SMOKE_ALLOWED').touch()
            before = time.monotonic()
            proc = subprocess.run([sys.executable, '-B', str(SCRIPT), '--run-dir', tmp,
                                   '--timeout', str(limit), '--', sys.executable, '-c',
                                   "from pathlib import Path;import time;root=Path(__import__('sys').argv[1]);"+code,tmp],
                                  capture_output=True, text=True, timeout=15)
            return proc, (root/'runner-result.txt').read_text(), time.monotonic()-before

    def test_require_pass_marker(self):
        proc, log, _ = self.run_case('pass')
        self.assertNotEqual(proc.returncode,0)
        self.assertIn('without the real framebuffer PASS',log)

    def test_normal_exit_and_pass(self):
        proc, log, _=self.run_case(PASS)
        self.assertEqual(proc.returncode,0,log+proc.stderr)
        self.assertTrue(log.startswith('PASS:'))

    def test_real_loader_crash_ends_early_even_if_game_stays_open(self):
        proc, log, elapsed=self.run_case("p=root/'logs/latest.log';p.parent.mkdir();p.write_text('[ERROR] Failed to create mod instance. ModID: custommusic — NoClassDefFoundError org/xbill/DNS/Message');time.sleep(60)")
        self.assertNotEqual(proc.returncode,0)
        self.assertIn('Failed to create mod instance',log)
        self.assertLess(elapsed,7)

    def test_crash_report_ends_early(self):
        proc, log, elapsed=self.run_case("p=root/'crash-reports/crash-client.txt';p.parent.mkdir();p.write_text('crash');time.sleep(60)")
        self.assertNotEqual(proc.returncode,0)
        self.assertIn('Minecraft crash report',log)
        self.assertLess(elapsed,7)

    def test_qa_failure_marker_overrides_pass(self):
        proc,log,_=self.run_case(PASS+"(root/'engineering-failure.txt').write_text('blank menu')")
        self.assertNotEqual(proc.returncode,0)
        self.assertIn('blank menu',log)

    def test_failed_process_cannot_pass_even_with_marker(self):
        proc,log,_=self.run_case(PASS+'raise SystemExit(7)')
        self.assertNotEqual(proc.returncode,0)
        self.assertIn('exited 7',log)

    def test_optional_cef_unavailable_is_not_a_terminal_crash(self):
        proc, log, _=self.run_case("p=root/'logs/latest.log';p.parent.mkdir();p.write_text('[WARN] ClassNotFoundException: com.cinemamod.mcef.MCEF');"+PASS)
        self.assertEqual(proc.returncode,0,log+proc.stderr)

    def test_timeout_remains_bounded(self):
        proc,log,elapsed=self.run_case('time.sleep(60)',1)
        self.assertNotEqual(proc.returncode,0)
        self.assertIn('timed out',log)
        self.assertLess(elapsed,7)


if __name__ == '__main__':
    unittest.main()
