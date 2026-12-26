#!/usr/bin/env python3
"""Run the isolated Minecraft smoke, stopping promptly if it reaches a fatal crash screen.

A mod-construction crash may leave Minecraft running indefinitely without entering
our ClientTickEvent handler. Treat the process, its actual PASS file and its logs
as separate conditions; a zero exit status alone is not a successful GUI test.
"""
import argparse
import os
from pathlib import Path
import re
import signal
import subprocess
import time


# Match terminal loader/crash notices, not an optional browser's ClassNotFoundException
# or a warning that DNS became unavailable during play.
FATAL_LOG = re.compile(
    r"Failed to create mod instance|Mod loading has failed|Preparing crash report with UUID|"
    r"Exception in thread ['\"]Render thread['\"]", re.IGNORECASE)


def failure(run):
    marker = run / "engineering-failure.txt"
    if marker.is_file():
        return "QA failure marker: " + marker.read_text(errors="replace")[:1500]
    reports = sorted((run / "crash-reports").glob("crash-*.txt"))
    if reports:
        return "Minecraft crash report: " + reports[0].name
    path = run / "logs/latest.log"
    if path.is_file():
        with path.open("rb") as stream:
            # Crash messages are near the tail; crash-report detection remains independent.
            stream.seek(max(0, path.stat().st_size - 256 * 1024))
            lines = stream.read().decode(errors="replace").splitlines()
        for line in lines:
            if FATAL_LOG.search(line):
                return "Fatal Minecraft log entry: " + line[:1500]
    return None


def terminate_group(process):
    # The CI runner is Linux. xvfb-run, Gradle and the forked JVM are all in
    # the child's private process group, so we never signal an unrelated game.
    # Even if the launcher has exited, the forked JVM or Xvfb can still be
    # running in this private group. Kill the group, not just its leader.
    try:
        os.killpg(process.pid, signal.SIGTERM)
    except ProcessLookupError:
        return
    deadline = time.monotonic() + 5
    while time.monotonic() < deadline:
        process.poll()
        try:
            os.killpg(process.pid, 0)
        except ProcessLookupError:
            return
        time.sleep(.1)
    try:
        os.killpg(process.pid, signal.SIGKILL)
    except ProcessLookupError:
        pass
    process.wait(timeout=5)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--run-dir", required=True, type=Path)
    parser.add_argument("--timeout", type=float, default=1100)
    parser.add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args(argv)
    command = args.command[1:] if args.command[:1] == ["--"] else args.command
    if not command or args.timeout <= 0:
        parser.error("a command and positive timeout are required")
    root = args.run_dir.resolve(strict=True)
    if not (root / "ENGINEERING_SMOKE_ALLOWED").is_file():
        parser.error("not a marked disposable GUI test root")
    status = root / "runner-result.txt"
    result = root / "engineering-captures/result.txt"
    if status.exists() or result.exists() or failure(root):
        parser.error("refusing stale smoke results; use a fresh run directory")
    started = time.monotonic()
    count = 1
    message = "runner interrupted"
    process = None
    try:
        process = subprocess.Popen(command, start_new_session=True)
        while True:
            failed = failure(root)
            if failed:
                message = failed
                # Allow Minecraft to finish writing the short crash report before shutdown.
                try:
                    process.wait(timeout=1.5)
                except subprocess.TimeoutExpired:
                    pass
                break
            code = process.poll()
            if code is not None:
                if code != 0:
                    message = f"client process exited {code}"
                elif not result.is_file() or not result.read_text(errors="replace").startswith("PASS:"):
                    message = "client stopped without the real framebuffer PASS marker"
                else:
                    count, message = 0, "client exited successfully with the real framebuffer PASS marker"
                break
            if time.monotonic() - started > args.timeout:
                message = f"client timed out after {args.timeout:g}s"
                break
            time.sleep(.25)
    except OSError as ex:
        message = f"client runner failed: {ex}"
    finally:
        if process is not None:
            terminate_group(process)
        summary = ("PASS" if count == 0 else "FAIL") + f": {message} ({time.monotonic()-started:.1f}s)\n"
        status.write_text(summary)
        print(summary.rstrip(), flush=True)
    return count


if __name__ == "__main__":
    raise SystemExit(main())
