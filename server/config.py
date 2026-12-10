import os
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parents[1]
TWINSTUDY_DB = Path(os.environ.get("TWINSTUDY_DB", ROOT / "data" / "twinstudy.db"))
TWINSTUDY_TZ = os.environ.get("TWINSTUDY_TZ", "Asia/Shanghai")
VERSION = "2.5.0"


def database_path() -> Path:
    return Path(os.environ.get("TWINSTUDY_DB", TWINSTUDY_DB))


def timezone() -> ZoneInfo:
    return ZoneInfo(os.environ.get("TWINSTUDY_TZ", TWINSTUDY_TZ))
