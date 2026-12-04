"""Create a verified SQLite snapshot and rotate dated snapshots in the same directory."""

import argparse
import os
import re
import sqlite3
import tempfile
from contextlib import closing
from datetime import datetime, timedelta, timezone
from pathlib import Path

STAMP = "%Y%m%dT%H%M%S%fZ"
NAME = re.compile(r"twinstudy-([0-9]{8}T[0-9]{12}Z)\.db")


def backup(source: Path, directory: Path, keep: int = 14) -> Path:
    if keep < 0:
        raise ValueError("保留天数不能为负数")
    source, directory = Path(source).resolve(strict=True), Path(directory)
    directory.mkdir(parents=True, exist_ok=True)
    now = datetime.now(timezone.utc)
    destination = directory / f"twinstudy-{now.strftime(STAMP)}.db"
    if destination.resolve() == source:
        raise ValueError("备份文件与源数据库重名")
    fd, filename = tempfile.mkstemp(prefix=".twinstudy-", suffix=".tmp", dir=directory)
    os.close(fd)
    temp = Path(filename)
    try:
        with closing(sqlite3.connect(source.as_uri() + "?mode=ro", uri=True)) as src:
            with closing(sqlite3.connect(temp)) as dst:
                src.backup(dst, pages=256, sleep=0.05)
                # Publish a single self-contained file, even when the source uses WAL.
                dst.execute("PRAGMA journal_mode=DELETE")
                if dst.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                    raise sqlite3.DatabaseError("备份完整性检查失败")
        os.replace(temp, destination)
    finally:
        temp.unlink(missing_ok=True)
    cutoff = now - timedelta(days=keep)
    for item in directory.iterdir():
        match = NAME.fullmatch(item.name)
        if not match or item == destination or item.is_symlink() or not item.is_file():
            continue
        try:
            created = datetime.strptime(match[1], STAMP).replace(tzinfo=timezone.utc)
        except ValueError:
            continue
        if created < cutoff and item.resolve() != source:
            item.unlink(missing_ok=True)
    return destination


def add_arguments(parser):
    default = Path(__file__).resolve().parents[1] / "data" / "twinstudy.db"
    parser.add_argument("--source", type=Path, default=Path(os.environ.get("TWINSTUDY_DB", default)))
    parser.add_argument("--directory", type=Path)
    parser.add_argument("--keep", type=int, default=14, help="备份保留天数")


def run(args):
    print(backup(args.source, args.directory or args.source.parent / "backups", args.keep))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    add_arguments(parser)
    run(parser.parse_args())
