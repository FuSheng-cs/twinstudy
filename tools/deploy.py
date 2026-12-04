"""Deploy TwinStudy backend to tiantai-new without affecting unrelated services."""

import argparse
from datetime import datetime, timezone
from pathlib import Path
import subprocess
import tarfile

ROOT = Path(__file__).resolve().parent.parent


def add_tree(out: tarfile.TarFile, folder: str) -> None:
    base = ROOT / folder
    if not base.exists():
        return
    for path in sorted(base.rglob("*")):
        if not path.is_file():
            continue
        if "__pycache__" in path.parts or path.suffix == ".pyc":
            continue
        out.add(path, arcname=path.relative_to(ROOT).as_posix())


def main() -> None:
    parser = argparse.ArgumentParser(description="Deploy TwinStudy to remote server")
    parser.add_argument("--host", default="tiantai-new")
    args = parser.parse_args()

    stamp = datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S")
    archive = ROOT / ".local" / f"release-{stamp}.tar.gz"
    archive.parent.mkdir(exist_ok=True)

    with tarfile.open(archive, "w:gz") as out:
        add_tree(out, "server")
        add_tree(out, "tools")
        for filename in ("requirements.txt", "pyproject.toml"):
            file_path = ROOT / filename
            if file_path.is_file():
                out.add(file_path, arcname=filename)

    remote_archive = f"/tmp/twinstudy-{stamp}.tar.gz"
    try:
        subprocess.run(["scp", "-q", str(archive), f"{args.host}:{remote_archive}"], check=True)
        script = (ROOT / "tools" / "deploy-server.sh").read_bytes().replace(b"\r\n", b"\n")
        subprocess.run(
            ["ssh", args.host, "bash", "-s", "--", stamp, remote_archive],
            input=script,
            check=True,
        )
    finally:
        archive.unlink(missing_ok=True)


if __name__ == "__main__":
    main()
