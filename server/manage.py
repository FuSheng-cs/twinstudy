import argparse
from getpass import getpass

from tools import backup

from . import auth, couple, db


def seed_demo(password: str):
    if len(password) < 12:
        raise ValueError("演示账号密码至少需要 12 个字符")
    db.initialize()
    with db.connect() as conn:
        conn.execute("BEGIN IMMEDIATE")
        users = []
        for username, name, avatar in (("demo_sun", "小晴", "☀️"), ("demo_moon", "小月", "🌙")):
            row = conn.execute("SELECT * FROM users WHERE username=?", (username,)).fetchone()
            if row is None:
                row = auth.create_user(conn, auth.Registration(
                    username=username, password=password, display_name=name, avatar_emoji=avatar))
            elif not db.check_password(password, row["password_hash"]):
                raise ValueError("演示账号已存在，请使用该账号的原密码")
            users.append(row)
        first, second = users
        cid = first["couple_id"]
        if cid != second["couple_id"]:
            raise ValueError("演示用户已有其他学习伙伴")
        if cid is None:
            cid = couple.create_pair(conn, first["id"], second["id"], db.now())
        day = db.local_date(db.now()).isoformat()
        if not conn.execute("SELECT 1 FROM plans WHERE couple_id=? AND due_date=? AND title=?",
                            (cid, day, "一起读书")).fetchone():
            conn.execute(
                """INSERT INTO plans(
                       id,couple_id,creator_id,scope,title,category,
                       target_minutes,due_date,note,created_at,timer_mode
                   ) VALUES (?,?,?,?,?,?,?,?,?,?,'pomodoro')""",
                (db.new_id(), cid, first["id"], "shared", "一起读书", "阅读", 45, day, "", db.now()),
            )
    print("演示账号 demo_sun、demo_moon 已就绪")


def main(argv=None):
    parser = argparse.ArgumentParser(description="同桌 Deskmate 数据库管理")
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("init-db")
    commands.add_parser("seed-demo")
    backup.add_arguments(commands.add_parser("backup"))
    args = parser.parse_args(argv)
    if args.command == "init-db":
        db.initialize()
    elif args.command == "seed-demo":
        seed_demo(getpass("请输入演示账号密码："))
    else:
        backup.run(args)


if __name__ == "__main__":
    main()
