"""Fetch unchanged upstream client definitions, verifying every file before writing."""
import hashlib
import json
import subprocess
from pathlib import Path
from urllib.request import urlopen

ROOT = Path(__file__).resolve().parent
REVISION = "7fb6662bf655696d34906db906a0a3f766f5d934"
SOURCE = "https://raw.githubusercontent.com/yuliskov/MediaServiceCore/" + REVISION + "/"


def prepare_storage(module):
    # The pinned upstream files use CRLF, including in Git.
    if not (module / "sharedutils").is_dir():
        raise RuntimeError("Run git submodule update --init SharedModules first")
    apply = ["git", "-C", str(module), "apply", "--whitespace=nowarn"]
    patch = str(ROOT / "shared-storage.patch")
    if subprocess.run(apply + ["--reverse", "--check", patch], capture_output=True).returncode:
        subprocess.run(apply + ["--check", patch], check=True)
        subprocess.run(apply + [patch], check=True)


def main():
    prepare_storage(ROOT / "SharedModules")
    files = json.loads((ROOT / "upstream-sources.json").read_text(encoding="utf8"))
    for name, expected in files.items():
        dest = (ROOT / name).resolve()
        relative = dest.relative_to(ROOT / "MediaServiceCore")
        if not relative.as_posix().startswith("youtubeapi/src/main/java/") or dest.suffix != ".kt":
            raise ValueError("Unexpected source path " + name)
        if dest.exists():
            if hashlib.sha256(dest.read_bytes()).hexdigest() != expected:
                raise ValueError("Existing file differs. Back up your changes first: " + name)
            continue
        with urlopen(SOURCE + relative.as_posix(), timeout=30) as response:
            data = response.read(1024 * 1024)
        if hashlib.sha256(data).hexdigest() != expected:
            raise ValueError("Unexpected upstream content for " + name)
        dest.parent.mkdir(parents=True, exist_ok=True)
        with dest.open("xb") as target:
            target.write(data)
    print("Verified", len(files), "upstream source files")


if __name__ == "__main__":
    main()
