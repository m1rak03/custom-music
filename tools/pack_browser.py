"""Repack the original Chromium ZIP losslessly, verifying its runtime manifest first."""
import argparse
import hashlib
import lzma
from pathlib import Path
import re
import shutil
import sys
import tempfile
import zipfile

MAX_FILES = 200
MAX_FILE = 256 * 1024 * 1024
MAX_TOTAL = 384 * 1024 * 1024
CHUNK = 131072
REQUIRED = {"libcef.dll", "jcef.dll", "jcef_helper.exe"}


def safe_name(name):
    return (len(name) < 180 and re.fullmatch(r"[A-Za-z0-9_./-]+", name)
            and not name.startswith("/") and not name.endswith("/")
            and ".." not in name and "//" not in name and "." not in name.split("/"))


def read_manifest(path):
    entries = {}
    folded = set()
    total = 0
    with path.open(encoding="ascii") as source:
        for index, line in enumerate(source, 1):
            line = line.rstrip("\r\n")
            if index > MAX_FILES + 10 or len(line) > 512:
                raise ValueError("Invalid browser manifest limits")
            if not line.strip() or line.startswith("#"):
                continue
            fields = line.split("\t")
            if (len(fields) != 3 or not re.fullmatch(r"[a-f0-9]{64}", fields[0])
                    or not re.fullmatch(r"[0-9]+", fields[1]) or not safe_name(fields[2])):
                raise ValueError(f"Invalid browser manifest entry at line {index}")
            digest, count, name = fields
            size = int(count)
            total += size
            if (not 1 <= size <= MAX_FILE or total > MAX_TOTAL or len(entries) >= MAX_FILES
                    or name.lower() in folded):
                raise ValueError(f"Browser manifest size/duplicate limit: {name}")
            entries[name] = (size, digest)
            folded.add(name.lower())
    if not REQUIRED.issubset(entries):
        raise ValueError("Incomplete browser manifest")
    return entries


def pack(src, dst, manifest):
    expected = read_manifest(manifest)
    if not zipfile.is_zipfile(src):
        raise ValueError("Offline browser archive is not a ZIP. Run git lfs pull to restore the full bundle.")
    dst.parent.mkdir(parents=True, exist_ok=True)
    # Construct and validate the uncompressed ZIP in a temporary file before publishing
    # compressed output. A failed validation leaves any previous complete result intact.
    with zipfile.ZipFile(src) as z, tempfile.TemporaryFile() as out:
        seen = set()
        with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_STORED) as raw:
            for info in z.infolist():
                name = info.filename
                if (info.is_dir() or not safe_name(name) or name in seen or name not in expected):
                    raise ValueError(f"Invalid, duplicate or unlisted browser archive entry: {name}")
                seen.add(name)
                size, checksum = expected[name]
                if info.file_size != size:
                    raise ValueError(f"Browser entry size mismatch: {name}")
                written = 0
                digest = hashlib.sha256()
                with z.open(info) as source, raw.open(zipfile.ZipInfo(name), "w") as target:
                    while chunk := source.read(CHUNK):
                        written += len(chunk)
                        if written > size:
                            raise ValueError(f"Browser entry exceeds manifest size: {name}")
                        digest.update(chunk)
                        target.write(chunk)
                if written != size or digest.hexdigest() != checksum:
                    raise ValueError(f"Browser entry integrity check failed: {name}")
        if seen != expected.keys():
            raise ValueError("Incomplete browser archive: " + ", ".join(sorted(expected.keys() - seen)))
        out.seek(0)
        # Unique sibling temp keeps the final archive atomic across Windows and Linux.
        with tempfile.NamedTemporaryFile(dir=dst.parent, prefix=dst.name + ".", suffix=".tmp",
                                         delete=False) as pending:
            tmp = Path(pending.name)
        try:
            with lzma.open(tmp, "wb", preset=6) as compressed:
                shutil.copyfileobj(out, compressed, CHUNK)
            tmp.replace(dst)
        finally:
            tmp.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("src", type=Path)
    parser.add_argument("dst", type=Path)
    parser.add_argument("manifest", type=Path, nargs="?", help="defaults to the input ZIP's .manifest")
    args = parser.parse_args()
    try:
        pack(args.src, args.dst, args.manifest or args.src.with_suffix(".manifest"))
    except (OSError, ValueError, UnicodeError, zipfile.BadZipFile) as exc:
        sys.exit(f"Offline browser packaging failed: {exc}")


if __name__ == "__main__":
    main()
