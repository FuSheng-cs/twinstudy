"""Live 2-user end-to-end smoke test against a running TwinStudy server."""

import argparse
from datetime import datetime
import secrets
import sys
import time
from zoneinfo import ZoneInfo

import httpx


def assert_status(resp: httpx.Response, expected: int, step: str) -> dict:
    if resp.status_code != expected:
        raise AssertionError(
            f"[{step}] Expected HTTP {expected}, got {resp.status_code}: {resp.text}"
        )
    return resp.json()


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify live TwinStudy API E2E lifecycle")
    parser.add_argument(
        "--base-url",
        default="https://tiantaishiju.top/twinstudy",
        help="TwinStudy server base URL",
    )
    args = parser.parse_args()
    base_url = args.base_url.rstrip("/")

    run_id = f"{int(time.time())}_{secrets.token_hex(3)}"
    user_a_name = f"vt_{run_id}_a"
    user_b_name = f"vt_{run_id}_b"
    password = f"TwinPass_{run_id}"
    today_str = datetime.now(ZoneInfo("Asia/Shanghai")).date().isoformat()

    print(f"=== TwinStudy Live E2E Verification ({base_url}) ===")
    print(f"Run ID: {run_id}")

    with httpx.Client(
        base_url=base_url,
        timeout=20.0,
        follow_redirects=True,
        trust_env=False,
    ) as client:
        # 1. Health check
        health = assert_status(client.get("/healthz"), 200, "healthz")
        assert health.get("ok") is True and health.get("service") == "twinstudy", health
        assert health.get("db_ok") is True, health
        print(f"[1/13] /healthz OK (version={health.get('version')})")

        # 2. Register two users
        reg_a = assert_status(
            client.post(
                "/api/v1/auth/register",
                json={
                    "username": user_a_name,
                    "password": password,
                    "display_name": "阿明测试",
                    "avatar_emoji": "🦊",
                    "study_goal": "live verification A",
                },
            ),
            201,
            "register A",
        )
        token_a = reg_a["token"]
        user_a_id = reg_a["user"]["id"]

        reg_b = assert_status(
            client.post(
                "/api/v1/auth/register",
                json={
                    "username": user_b_name,
                    "password": password,
                    "display_name": "小希测试",
                    "avatar_emoji": "🐰",
                    "study_goal": "live verification B",
                },
            ),
            201,
            "register B",
        )
        token_b = reg_b["token"]
        user_b_id = reg_b["user"]["id"]
        print("[2/13] Registered two users")

        # 3. Login check + wrong password rejection
        assert_status(
            client.post(
                "/api/v1/auth/login",
                json={"username": user_a_name, "password": "wrong-password"},
            ),
            401,
            "login wrong password",
        )
        login_a = assert_status(
            client.post(
                "/api/v1/auth/login",
                json={"username": user_a_name, "password": password},
            ),
            200,
            "login A",
        )
        token_a_login = login_a["token"]
        hdr_a = {"Authorization": f"Bearer {token_a_login}"}
        hdr_b = {"Authorization": f"Bearer {token_b}"}
        me_a = assert_status(client.get("/api/v1/me", headers=hdr_a), 200, "get /me A")
        assert me_a["user"]["id"] == user_a_id and me_a["couple"] is None
        print("[3/13] Login & /me verified")

        # 4. Unpaired overview check
        unpaired_ov = assert_status(
            client.get(f"/api/v1/couple/overview?date={today_str}", headers=hdr_a),
            200,
            "unpaired overview",
        )
        assert unpaired_ov["partner"] is None and unpaired_ov["couple"] is None
        print("[4/13] Unpaired overview verified")

        # 5. Invite & bind (+ self-bind guard)
        invite = assert_status(
            client.post("/api/v1/couple/invite", headers=hdr_a), 200, "couple invite"
        )
        code = invite["code"]
        assert len(code) == 6, invite
        assert_status(
            client.post("/api/v1/couple/bind", headers=hdr_a, json={"code": code}),
            400,
            "self-bind rejected",
        )
        bound = assert_status(
            client.post("/api/v1/couple/bind", headers=hdr_b, json={"code": code}),
            200,
            "couple bind",
        )
        assert bound["couple"]["id"], bound
        print(f"[5/13] Couple invite & bind verified (code={code})")

        # 6. Start focus sessions for both users early so co-study bonus (>=60s) can be verified cleanly
        focus_a = assert_status(
            client.post(
                "/api/v1/focus/start",
                headers=hdr_a,
                json={"subject": "高数真题", "mode": "pomodoro", "planned_minutes": 25},
            ),
            201,
            "focus start A",
        )["session"]
        focus_b = assert_status(
            client.post(
                "/api/v1/focus/start",
                headers=hdr_b,
                json={"subject": "英语阅读", "mode": "free", "planned_minutes": 0},
            ),
            201,
            "focus start B",
        )["session"]
        assert_status(
            client.post(
                "/api/v1/focus/start",
                headers=hdr_a,
                json={"subject": "重复测试", "mode": "pomodoro", "planned_minutes": 25},
            ),
            409,
            "duplicate active focus rejected",
        )
        print("[6/13] Focus sessions started for A (pomodoro) & B (free)")

        # 7. Shared & personal study plans + check-ins + permission check
        shared_plan = assert_status(
            client.post(
                "/api/v1/plans",
                headers=hdr_a,
                json={
                    "title": f"共学打卡_{run_id}",
                    "category": "专业课",
                    "scope": "shared",
                    "target_minutes": 45,
                    "due_date": today_str,
                    "note": "live smoke",
                },
            ),
            201,
            "create shared plan",
        )["task"]
        personal_plan_a = assert_status(
            client.post(
                "/api/v1/plans",
                headers=hdr_a,
                json={
                    "title": f"个人计划A_{run_id}",
                    "category": "英语",
                    "scope": "personal",
                    "target_minutes": 30,
                    "due_date": today_str,
                },
            ),
            201,
            "create personal plan A",
        )["task"]

        plans_b = assert_status(
            client.get(f"/api/v1/plans?date={today_str}", headers=hdr_b),
            200,
            "list plans B",
        )
        assert any(t["id"] == shared_plan["id"] for t in plans_b["shared_tasks"])
        assert any(t["id"] == personal_plan_a["id"] for t in plans_b["partner_tasks"])

        t1 = assert_status(
            client.post(f"/api/v1/plans/{shared_plan['id']}/toggle", headers=hdr_a, json={}),
            200,
            "toggle shared plan A",
        )
        assert t1["task"]["my_completed"] is True and t1["points_delta"] == 5 and t1["my_starlight_points"] == 5
        t2 = assert_status(
            client.post(f"/api/v1/plans/{shared_plan['id']}/toggle", headers=hdr_b, json={}),
            200,
            "toggle shared plan B",
        )
        assert t2["task"]["my_completed"] is True and t2["task"]["partner_completed"] is True
        assert t2["points_delta"] == 5 and t2["my_starlight_points"] == 5 and t2["shared_starlight_points"] == 0
        t3 = assert_status(
            client.post(f"/api/v1/plans/{personal_plan_a['id']}/toggle", headers=hdr_a, json={}),
            200,
            "toggle personal plan A",
        )
        assert t3["points_delta"] == 5 and t3["my_starlight_points"] == 10 and t3["shared_starlight_points"] == 0
        assert_status(
            client.delete(f"/api/v1/plans/{personal_plan_a['id']}", headers=hdr_b),
            403,
            "B cannot delete A personal plan",
        )
        print("[7/13] Shared & personal plans + independent personal pools verified (A=10, B=5, shared=0)")

        # 8. Focus heartbeat (pause/resume/tick) & live partner presence
        paused = assert_status(
            client.post(
                f"/api/v1/focus/{focus_a['id']}/heartbeat",
                headers=hdr_a,
                json={"action": "pause"},
            ),
            200,
            "focus pause A",
        )
        assert paused["session"]["status"] == "paused"
        assert paused["partner_active"] and paused["partner_active"]["id"] == focus_b["id"]

        resumed = assert_status(
            client.post(
                f"/api/v1/focus/{focus_a['id']}/heartbeat",
                headers=hdr_a,
                json={"action": "resume"},
            ),
            200,
            "focus resume A",
        )
        assert resumed["session"]["status"] == "running"

        state_b = assert_status(client.get("/api/v1/focus/state", headers=hdr_b), 200, "focus state B")
        assert state_b["active"]["id"] == focus_b["id"]
        assert state_b["partner_active"]["id"] == focus_a["id"]
        print("[8/13] Focus pause/resume & live partner presence verified")

        # 9. Nudges: send, cooldown 429, unread, ack
        nudge = assert_status(
            client.post(
                "/api/v1/nudges",
                headers=hdr_a,
                json={
                    "kind": "nudge",
                    "preset_key": "start_focus",
                    "message": "一起进25分钟自习室吧 📚",
                },
            ),
            201,
            "send nudge A->B",
        )["nudge"]
        assert nudge["receiver_id"] == user_b_id

        assert_status(
            client.post(
                "/api/v1/nudges",
                headers=hdr_a,
                json={"kind": "cheer", "message": "cooldown test"},
            ),
            429,
            "nudge cooldown 429",
        )

        inbox_b = assert_status(
            client.get("/api/v1/nudges?unread_only=true", headers=hdr_b),
            200,
            "B unread nudges",
        )
        assert inbox_b["unread_count"] >= 1
        assert any(item["id"] == nudge["id"] for item in inbox_b["items"])

        acked = assert_status(
            client.post(
                f"/api/v1/nudges/{nudge['id']}/ack",
                headers=hdr_b,
                json={"reply": "收到 💪"},
            ),
            200,
            "ack nudge B",
        )["nudge"]
        assert acked["read_at"] is not None and acked["ack_reply"] == "收到 💪"
        print("[9/13] Nudge send, 429 cooldown & ack verified")

        # 10. Wait until both focus sessions reach >= 60s elapsed on server, then finish & verify co-study bonus
        print("[10/13] Waiting for focus sessions to reach >= 60s elapsed for co-study bonus...")
        while True:
            tick_a = assert_status(
                client.post(
                    f"/api/v1/focus/{focus_a['id']}/heartbeat",
                    headers=hdr_a,
                    json={"action": "tick"},
                ),
                200,
                "tick A",
            )["session"]
            tick_b = assert_status(
                client.post(
                    f"/api/v1/focus/{focus_b['id']}/heartbeat",
                    headers=hdr_b,
                    json={"action": "tick"},
                ),
                200,
                "tick B",
            )["session"]
            ea, eb = tick_a["elapsed_seconds"], tick_b["elapsed_seconds"]
            if ea >= 61 and eb >= 61:
                break
            remaining = max(61 - ea, 61 - eb)
            time.sleep(min(max(remaining, 1), 10))

        fin_a = assert_status(
            client.post(
                f"/api/v1/focus/{focus_a['id']}/finish",
                headers=hdr_a,
                json={"note": "live finish A"},
            ),
            200,
            "finish focus A",
        )
        assert fin_a["session"]["status"] == "completed"
        assert fin_a["earned_points"] >= 1, fin_a
        assert fin_a["co_study_points"] >= 1 and fin_a["co_study_bonus"] == 20, fin_a
        assert fin_a["shared_points_earned"] == fin_a["co_study_points"] + 20, fin_a

        fin_b = assert_status(
            client.post(
                f"/api/v1/focus/{focus_b['id']}/finish",
                headers=hdr_b,
                json={"note": "live finish B"},
            ),
            200,
            "finish focus B",
        )
        assert fin_b["session"]["status"] == "completed"
        assert fin_b["earned_points"] >= 1, fin_b
        assert fin_b["co_study_bonus"] == 0, fin_b
        assert fin_b["co_study_points"] == 0, fin_b

        hist_a = assert_status(
            client.get("/api/v1/focus/history?days=7", headers=hdr_a),
            200,
            "focus history A",
        )
        today_bucket = next(d for d in hist_a["days"] if d["date"] == today_str)
        assert today_bucket["my_minutes"] >= 1 and today_bucket["partner_minutes"] >= 1
        print(
            f"        Focus finish & co-study shared pool verified "
            f"(A_personal={fin_a['my_starlight_points']}, B_personal={fin_b['my_starlight_points']}, "
            f"shared_pool={fin_b['shared_starlight_points']})"
        )

        # 11. Focus abandon + overview verification
        focus_a2 = assert_status(
            client.post(
                "/api/v1/focus/start",
                headers=hdr_a,
                json={"subject": "临时放弃测试", "mode": "pomodoro", "planned_minutes": 25},
            ),
            201,
            "focus start A2",
        )["session"]
        abandoned = assert_status(
            client.post(f"/api/v1/focus/{focus_a2['id']}/abandon", headers=hdr_a),
            200,
            "focus abandon A2",
        )["session"]
        assert abandoned["status"] == "abandoned"

        ov = assert_status(
            client.get(f"/api/v1/couple/overview?date={today_str}", headers=hdr_a),
            200,
            "paired overview",
        )
        assert ov["couple"]["co_study_bonus_unlocked"] is True
        assert ov["daily_card"]["combined_minutes"] >= 2
        print("[11/13] Focus abandon & paired overview/daily_card verified")

        # 12. Reward coupon create / redeem / fulfill (both ordinary personal & special shared pools)
        personal_reward = assert_status(
            client.post(
                "/api/v1/rewards",
                headers=hdr_a,
                json={
                    "title": f"普通奖励_{run_id}",
                    "description": "personal pool coupon",
                    "cost_points": 10,
                    "pool_type": "personal",
                },
            ),
            201,
            "create personal reward",
        )["reward"]
        # B only has ~6 personal points so B cannot redeem the 10-point ordinary reward.
        assert_status(
            client.post(f"/api/v1/rewards/{personal_reward['id']}/redeem", headers=hdr_b),
            409,
            "B insufficient personal pool",
        )
        redeemed_p = assert_status(
            client.post(f"/api/v1/rewards/{personal_reward['id']}/redeem", headers=hdr_a),
            200,
            "A redeems personal reward",
        )
        assert redeemed_p["my_starlight_points"] == fin_a["my_starlight_points"] - 10
        assert redeemed_p["shared_starlight_points"] == fin_b["shared_starlight_points"]
        assert redeemed_p["replacement_reward"]["status"] == "available"
        assert redeemed_p["replacement_reward"]["id"] != personal_reward["id"]
        assert redeemed_p["replacement_reward"]["sort_order"] == personal_reward["sort_order"]

        reward = assert_status(
            client.post(
                "/api/v1/rewards",
                headers=hdr_a,
                json={
                    "title": f"特殊共同奖励_{run_id}",
                    "description": "shared co-study pool coupon",
                    "cost_points": 20,
                    "pool_type": "shared",
                },
            ),
            201,
            "create shared reward",
        )["reward"]
        redeemed = assert_status(
            client.post(f"/api/v1/rewards/{reward['id']}/redeem", headers=hdr_b),
            200,
            "redeem shared reward",
        )
        assert redeemed["reward"]["status"] == "redeemed"
        assert redeemed["replacement_reward"]["status"] == "available"
        assert redeemed["replacement_reward"]["sort_order"] == reward["sort_order"]
        assert redeemed["shared_starlight_points"] == fin_b["shared_starlight_points"] - 20
        assert redeemed["my_starlight_points"] == fin_b["my_starlight_points"]

        fulfilled = assert_status(
            client.post(f"/api/v1/rewards/{reward['id']}/fulfill", headers=hdr_a),
            200,
            "fulfill shared reward",
        )["reward"]
        assert fulfilled["status"] == "fulfilled"
        rewards_list = assert_status(client.get("/api/v1/rewards", headers=hdr_a), 200, "list rewards")
        assert any(r["id"] == reward["id"] and r["status"] == "fulfilled" for r in rewards_list["rewards"])
        assert any(
            r["id"] == redeemed["replacement_reward"]["id"] and r["status"] == "available"
            for r in rewards_list["rewards"]
        )
        print("[12/13] Ordinary (personal) & special (shared) reward create/redeem/auto-replenish/fulfill verified")

        # 13. Cleanup: delete plans, unbind couple, logout tokens
        assert_status(client.delete(f"/api/v1/plans/{shared_plan['id']}", headers=hdr_a), 200, "delete shared plan")
        assert_status(client.delete(f"/api/v1/plans/{personal_plan_a['id']}", headers=hdr_a), 200, "delete personal plan A")

        assert_status(client.post("/api/v1/couple/unbind", headers=hdr_a), 200, "unbind couple")
        after_unbind = assert_status(
            client.get(f"/api/v1/couple/overview?date={today_str}", headers=hdr_a),
            200,
            "overview after unbind",
        )
        assert after_unbind["partner"] is None and after_unbind["couple"] is None

        for idx, tok in enumerate((token_a, token_a_login, token_b)):
            assert_status(
                client.post("/api/v1/auth/logout", headers={"Authorization": f"Bearer {tok}"}),
                200,
                f"logout token {idx}",
            )
        assert_status(client.get("/api/v1/me", headers=hdr_a), 401, "revoked token rejected")
        print("[13/13] Cleanup, unbind & logout verified")

    print("=== ALL 13 LIVE E2E CHECKS PASSED ===")
    return 0


if __name__ == "__main__":
    sys.exit(main())
