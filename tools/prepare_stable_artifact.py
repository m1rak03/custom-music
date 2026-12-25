"""Stage or verify only an authorized CustomMusic 1.0.0 build. No network or playback."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import shutil
import subprocess
from zipfile import ZipFile

from check_mod_version import check

ROOT = Path(__file__).resolve().parents[1]
VERSION = "1.0.0"
JAR_NAME = f"custommusic-1.21.1-{VERSION}.jar"
MANIFEST_NAME = "release-manifest.json"
CHECKSUM_NAME = f"{JAR_NAME}.sha256"
BUNDLE_FILES = frozenset((JAR_NAME, MANIFEST_NAME, CHECKSUM_NAME))
REQUIRED_ENTRIES = (
    "META-INF/neoforge.mods.toml",
    "ru/custommusic/CustomMusic.class",
    "META-INF/jarjar/metadata.json",
    "custommusic-offline/windows_amd64.manifest",
    "custommusic-offline/windows_amd64.zip.xz",
)
MEDIA_SUFFIXES = frozenset((
    ".mp3", ".wav", ".ogg", ".oga", ".flac", ".m4a", ".aac", ".wma", ".opus",
    ".mid", ".midi", ".aiff", ".aif", ".mp4", ".webm", ".mov", ".mkv",
))
MAX_JAR = 512 * 1024 * 1024
MAX_META = 64 * 1024


def git_source(root, commit):
    if not re.fullmatch(r"[a-f0-9]{40}", commit):
        raise ValueError("Invalid expected commit")
    def git(*args):
        return subprocess.check_output(["git", "-C", str(root), *args], text=True).strip()
    if git("rev-parse", "HEAD") != commit:
        raise ValueError("Checkout does not match expected CI commit")
    if git("status", "--porcelain", "--untracked-files=no"):
        raise ValueError("Tracked source differs from the checked-out commit")
    return git("rev-parse", "HEAD^{tree}")


def digest(path):
    result = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(chunk)
    return result.hexdigest()


def validate_source(source):
    versions = re.findall(r"^modVersion=(\S+)\s*$", (source / "gradle.properties").read_text(), re.M)
    if versions != [VERSION]:
        raise ValueError("Artifact gate requires exactly one committed modVersion=1.0.0")


def validate_provenance(commit, tree, run_id, attempt):
    for value in (commit, tree):
        if not isinstance(value, str) or not re.fullmatch(r"[a-f0-9]{40}", value):
            raise ValueError("Expected complete Git commit and tree IDs")
    for value in (run_id, attempt):
        if not isinstance(value, str) or not re.fullmatch(r"[1-9][0-9]{0,19}", value):
            raise ValueError("Expected numeric CI run and attempt IDs")


def validate_jar(directory):
    jar = directory / JAR_NAME
    if jar.is_symlink() or not jar.is_file() or not 0 < jar.stat().st_size <= MAX_JAR:
        raise ValueError("Stable JAR must be a regular, bounded file")
    with ZipFile(jar) as archive:
        names = archive.namelist()
        for name in REQUIRED_ENTRIES:
            if names.count(name) != 1 or archive.getinfo(name).file_size == 0:
                raise ValueError(f"Missing, duplicate, or empty packaged entry: {name}")
        for name in names:
            path = PurePosixPath(name)
            if path.is_absolute() or ".." in path.parts or "\\" in name:
                raise ValueError("Unsafe JAR entry path")
            if name.startswith("ru/custommusic/testing/") or name == "data/custommusic/structure/test_empty.nbt":
                raise ValueError("Development-only test harness is packaged")
            if path.suffix.lower() in MEDIA_SUFFIXES:
                raise ValueError("Unexpected packaged media file; stop and audit its authorization")
        if archive.testzip() is not None:
            raise ValueError("JAR integrity check failed")
    check(VERSION, directory)
    return jar


def prepare(source, jar_dir, output, commit, tree, run_id, attempt):
    validate_source(source)
    validate_provenance(commit, tree, run_id, attempt)
    jar = validate_jar(jar_dir)
    output.mkdir(parents=True, exist_ok=False)
    staged = output / JAR_NAME
    shutil.copyfile(jar, staged)
    validate_jar(output)
    meta = {
        "schema": 1, "mod_id": "custommusic", "version": VERSION,
        "minecraft": "1.21.1", "neoforge": "21.1.262", "java": 21,
        "build_commit": commit, "build_tree": tree, "workflow_run_id": run_id,
        "workflow_run_attempt": attempt, "filename": JAR_NAME,
        "size_bytes": staged.stat().st_size, "sha256": digest(staged),
    }
    (output / MANIFEST_NAME).write_text(json.dumps(meta, indent=2) + "\n")
    (output / CHECKSUM_NAME).write_text(f"{meta['sha256']}  {JAR_NAME}\n")
    return verify_staged(output, commit, tree)


def verify_staged(directory, commit, tree):
    if set(p.name for p in directory.iterdir()) != BUNDLE_FILES or any(p.is_symlink() or not p.is_file() for p in directory.iterdir()):
        raise ValueError("Expected precisely the JAR, manifest and checksum; no other files")
    manifest = directory / MANIFEST_NAME
    if manifest.stat().st_size > MAX_META or (directory / CHECKSUM_NAME).stat().st_size > MAX_META:
        raise ValueError("Oversized metadata")
    meta = json.loads(manifest.read_text())
    validate_provenance(commit, tree, meta.get("workflow_run_id"), meta.get("workflow_run_attempt"))
    if (meta.get("schema"), meta.get("mod_id"), meta.get("version"), meta.get("filename")) != (1, "custommusic", VERSION, JAR_NAME):
        raise ValueError("Manifest names or schema do not match stable mod")
    if (meta.get("build_commit"), meta.get("build_tree")) != (commit, tree):
        raise ValueError("Manifest provenance does not match approved built commit/tree")
    if (meta.get("minecraft"), meta.get("neoforge"), meta.get("java")) != ("1.21.1", "21.1.262", 21):
        raise ValueError("Expected documented runtime versions")
    jar = directory / JAR_NAME
    if not 0 < jar.stat().st_size <= MAX_JAR or meta.get("size_bytes") != jar.stat().st_size:
        raise ValueError("JAR size differs from manifest")
    sha = digest(jar)
    if meta.get("sha256") != sha or (directory / CHECKSUM_NAME).read_text() != f"{sha}  {JAR_NAME}\n":
        raise ValueError("JAR SHA-256 differs from manifest/checksum")
    validate_jar(directory)
    return meta


def extract_download(bundle, output, commit, tree):
    with ZipFile(bundle) as archive:
        names = archive.namelist()
        if len(names) != len(BUNDLE_FILES) or set(names) != BUNDLE_FILES:
            raise ValueError("Artifact ZIP must contain only the exact three expected files")
        for info in archive.infolist():
            bound = MAX_JAR if info.filename == JAR_NAME else MAX_META
            if not 0 < info.file_size <= bound or info.is_dir():
                raise ValueError("Artifact entry outside size bounds")
        output.mkdir(parents=True, exist_ok=False)
        # Exact safe file names are chosen by this program, never by a ZIP path.
        for name in sorted(BUNDLE_FILES):
            with archive.open(name) as stream, (output / name).open("xb") as target:
                shutil.copyfileobj(stream, target)
    return verify_staged(output, commit, tree)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    stage = sub.add_parser("prepare")
    stage.add_argument("--commit", required=True)
    stage.add_argument("--run-id", required=True)
    stage.add_argument("--attempt", required=True)
    stage.add_argument("--output", type=Path, required=True)
    extract = sub.add_parser("extract")
    extract.add_argument("--bundle", type=Path, required=True)
    extract.add_argument("--output", type=Path, required=True)
    extract.add_argument("--commit", required=True)
    extract.add_argument("--tree", required=True)
    verify = sub.add_parser("verify")
    verify.add_argument("--directory", type=Path, required=True)
    verify.add_argument("--commit", required=True)
    verify.add_argument("--tree", required=True)
    args = parser.parse_args()
    if args.action == "prepare":
        tree = git_source(ROOT, args.commit)
        meta = prepare(ROOT, ROOT / "build" / "libs", args.output, args.commit, tree, args.run_id, args.attempt)
    elif args.action == "extract":
        meta = extract_download(args.bundle, args.output, args.commit, args.tree)
    else:
        meta = verify_staged(args.directory, args.commit, args.tree)
    print(json.dumps(meta, indent=2))


if __name__ == "__main__":
    main()
