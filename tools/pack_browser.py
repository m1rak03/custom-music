"""Repack the original Chromium ZIP without dropping any locales or libraries."""
from pathlib import Path
import tempfile, lzma, shutil, sys, zipfile

src, dst = map(Path, sys.argv[1:])
dst.parent.mkdir(parents=True, exist_ok=True)
tmp = dst.with_suffix(".tmp")
with zipfile.ZipFile(src) as z, tempfile.TemporaryFile() as out:
    with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_STORED) as raw:
        for name in z.namelist():
            info = zipfile.ZipInfo(name)
            with z.open(name) as source, raw.open(info, "w") as target:
                shutil.copyfileobj(source, target, 131072)
    out.seek(0)
    with lzma.open(tmp, "wb", preset=6) as compressed:
        shutil.copyfileobj(out, compressed, 131072)
tmp.replace(dst)
