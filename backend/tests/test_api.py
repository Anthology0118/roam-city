import asyncio
import uuid
from datetime import date, timedelta
import pytest
from httpx import ASGITransport, AsyncClient
from sqlalchemy import delete, select, update

from app.agent.planner_agent import _exec_tool, parse_intent, rewrite_rag_query
from app.core.auth import create_access_token
from app.db.models import AppSetting, GuideChunk, Spot, User
from app.db.session import AsyncSessionLocal
from app.main import app, lifespan


@pytest.mark.asyncio
async def test_api_spots_rag_booking_multiturn_and_favorites():
    async with lifespan(app):
        transport = ASGITransport(app=app)
        async with AsyncClient(transport=transport, base_url="http://test") as client:
            health = await client.get("/api/health")
            assert health.status_code == 200
            assert health.json()["status"] == "ok"

            spots = await client.get("/api/spots")
            assert spots.status_code == 200
            assert spots.json()["total"] >= 36

            rag = await client.get("/api/guides/search", params={"q": "茶卡盐湖 拍照 避坑"})
            assert rag.status_code == 200
            assert rag.json()["items"][0]["guide_id"] == "qing"

            # Favorite toggle (resilient to prior DB state)
            fav1 = await client.post("/api/favorites/westlake")
            assert fav1.status_code == 200
            liked1 = fav1.json()["liked"]
            favs_after_1 = (await client.get("/api/favorites")).json()["spot_ids"]
            assert ("westlake" in favs_after_1) is liked1
            fav2 = await client.post("/api/favorites/westlake")
            assert fav2.status_code == 200
            assert fav2.json()["liked"] is (not liked1)

            # Optimistic lock booking + cancellation
            tomorrow = (date.today() + timedelta(days=1)).isoformat()
            spot_before = (await client.get("/api/spots/gugong")).json()["daily_stock"]
            booking = await client.post(
                "/api/bookings",
                json={
                    "spot_id": "gugong",
                    "visit_date": tomorrow,
                    "session_slot": "下午场 12:00-17:00",
                    "ticket_type": "学生票",
                    "count": 2,
                    "visitor_name": "张三",
                    "phone": "13800138000",
                },
            )
            assert booking.status_code == 201
            order = booking.json()
            assert order["total_price"] == 60
            assert order["remaining_stock"] == spot_before - 2

            cancel = await client.post(f"/api/bookings/{order['id']}/cancel")
            assert cancel.status_code == 200
            assert cancel.json()["status"] == "CANCELLED"
            assert (await client.get("/api/spots/gugong")).json()["daily_stock"] == spot_before

            # Multi-turn Agent SSE
            sid = f"test-session-{uuid.uuid4().hex[:8]}"
            async with client.stream(
                "POST", "/api/agent/chat", json={"query": "周末2天预算300看山水", "session_id": sid}
            ) as sse1:
                assert sse1.status_code == 200
                body1 = (await sse1.aread()).decode("utf-8")
                assert "event: plan" in body1
                assert "event: done" in body1

            async with client.stream(
                "POST", "/api/agent/chat", json={"query": "预算加到600，顺便预约门票", "session_id": sid}
            ) as sse2:
                assert sse2.status_code == 200
                body2 = (await sse2.aread()).decode("utf-8")
                assert "event: booking_draft" in body2
                assert "第 1 轮" in body2

            hist = await client.get(f"/api/agent/sessions/{sid}")
            assert hist.status_code == 200
            assert len(hist.json()["turns"]) >= 4
            assert hist.json()["last_plan"] is not None
            assert len(hist.json()["last_citations"]) >= 1

            sessions_list = await client.get("/api/agent/sessions")
            assert sessions_list.status_code == 200
            assert any(item["session_id"] == sid for item in sessions_list.json()["items"])

            deleted = await client.delete(f"/api/agent/sessions/{sid}")
            assert deleted.status_code == 200
            assert deleted.json()["deleted_turns"] >= 4


@pytest.mark.asyncio
async def test_concurrent_booking_never_oversells():
    async with lifespan(app):
        # Set spot stock to 5 temporarily and fire 8 concurrent requests of 2 tickets each (max 2 can succeed)
        async with AsyncSessionLocal() as db:
            orig_stock = (await db.get(Spot, "potala")).daily_stock
            await db.execute(update(Spot).where(Spot.id == "potala").values(daily_stock=5, version=1))
            await db.commit()

        tomorrow = (date.today() + timedelta(days=1)).isoformat()
        transport = ASGITransport(app=app)
        try:
            async with AsyncClient(transport=transport, base_url="http://test") as client:
                async def attempt(i: int):
                    return await client.post(
                        "/api/bookings",
                        json={
                            "spot_id": "potala",
                            "visit_date": tomorrow,
                            "session_slot": "上午场 08:00-12:00",
                            "ticket_type": "成人票",
                            "count": 2,
                            "visitor_name": f"并发用户{i}",
                            "phone": "13800138000",
                        },
                    )

                responses = await asyncio.gather(*(attempt(i) for i in range(8)))
                ok_orders = [r.json() for r in responses if r.status_code == 201]
                conflicts = [r for r in responses if r.status_code == 409]

                assert len(ok_orders) <= 2  # 5 tickets / 2 per order => at most 2 orders succeed
                assert len(ok_orders) + len(conflicts) == 8
                stock_left = (await client.get("/api/spots/potala")).json()["daily_stock"]
                assert stock_left == 5 - len(ok_orders) * 2
                assert stock_left >= 0
        finally:
            async with AsyncSessionLocal() as db:
                await db.execute(update(Spot).where(Spot.id == "potala").values(daily_stock=orig_stock))
                await db.commit()


@pytest.mark.asyncio
async def test_agent_constraints_rewrite_and_extended_tools():
    async with lifespan(app):
        intent1 = parse_intent("从西安出发去人文历史景点玩3天，不要去西北和西藏，只要免费景点")
        assert intent1["days"] == 3
        assert intent1["start_city"] == "西安"
        assert intent1["free_only"] is True
        assert intent1["budget"] == 0
        assert "西北" in intent1["exclude_keywords"]
        assert "西藏" in intent1["exclude_keywords"]

        rewritten = rewrite_rag_query("那边避坑怎么说", {"keywords": ["茶卡盐湖"], "category": "自然山水"}, [object()])
        assert "茶卡盐湖" in rewritten

        async with AsyncSessionLocal() as db:
            all_spots = list((await db.execute(select(Spot))).scalars().all())
            res_fav, _ = await _exec_tool("manage_favorites", {"action": "list"}, db, all_spots)
            assert "favorite_spot_ids" in res_fav

            res_draft, effects = await _exec_tool(
                "prepare_booking_draft", {"spot_id": "gugong", "suggested_count": 2}, db, all_spots
            )
            assert res_draft["status"] == "ready"
            assert effects["booking_draft"]["suggested_count"] == 2  # type: ignore[index]

            res_orders, _ = await _exec_tool("query_bookings", {}, db, all_spots)
            assert "orders" in res_orders


@pytest.mark.asyncio
async def test_rag_modes_ingest_and_llm_test_endpoint():
    async with lifespan(app):
        transport = ASGITransport(app=app)
        async with AsyncClient(transport=transport, base_url="http://test") as client:
            for m in ("hybrid", "bm25", "vector"):
                r = await client.get("/api/guides/search", params={"q": "茶卡盐湖", "mode": m})
                assert r.status_code == 200
                assert r.json()["mode"] == m
                assert len(r.json()["items"]) >= 1

            ing = await client.post(
                "/api/guides/ingest",
                json={
                    "title": "测试自定义秘境攻略",
                    "category": "测试",
                    "content": "# 交通贴士\n建议清晨乘坐接驳车避开高峰人流。\n\n# 门票建议\n提前三天预约。",
                    "tags": ["测试攻略"],
                },
            )
            assert ing.status_code == 201
            gid = ing.json()["guide_id"]
            assert ing.json()["chunks_created"] == 2

            hit = await client.get("/api/guides/search", params={"q": "清晨乘坐接驳车避开高峰"})
            assert any(item["guide_id"] == gid for item in hit.json()["items"])

            # Clean up test-ingested chunks
            async with AsyncSessionLocal() as db:
                await db.execute(delete(GuideChunk).where(GuideChunk.guide_id == gid))
                await db.commit()

            # Save/Load/Delete LLM config persistence test (preserving any user config in DB)
            async with AsyncSessionLocal() as db:
                prev_settings = list((await db.execute(select(AppSetting))).scalars().all())
                backup = [(r.key, r.value) for r in prev_settings]
            try:
                saved = await client.post(
                    "/api/agent/llm-config",
                    json={"api_key": "sk-test1234567890", "base_url": "https://api.deepseek.com/v1", "model": "deepseek-flash"},
                )
                assert saved.status_code == 200
                assert saved.json()["saved"] is True
                assert saved.json()["has_api_key"] is True

                got = await client.get("/api/agent/llm-config")
                assert got.status_code == 200
                assert got.json()["has_api_key"] is True
                assert got.json()["model"] == "deepseek-flash"

                cleared = await client.delete("/api/agent/llm-config")
                assert cleared.status_code == 200
                assert cleared.json()["cleared"] is True

                t_bad_url = await client.post("/api/agent/test-llm", json={"api_key": "sk-test", "base_url": "ftp://bad"})
                assert t_bad_url.status_code == 200
                assert t_bad_url.json()["ok"] is False

                # SSRF protection must block cloud metadata & private LAN endpoints
                t_ssrf = await client.post("/api/agent/test-llm", json={"api_key": "sk-test", "base_url": "http://169.254.169.254/latest/meta-data"})
                assert t_ssrf.status_code == 200
                assert t_ssrf.json()["ok"] is False
                assert "SSRF" in (t_ssrf.json().get("error") or "")

                # Security headers must be attached
                h_resp = await client.get("/api/health")
                assert h_resp.headers.get("x-content-type-options") == "nosniff"
                assert h_resp.headers.get("x-frame-options") == "DENY"

                d_empty = await client.post("/api/agent/detect-models", json={"api_key": "", "base_url": "https://api.deepseek.com/v1"})
                assert d_empty.status_code == 200
                assert d_empty.json()["ok"] is False
            finally:
                async with AsyncSessionLocal() as db:
                    await db.execute(delete(AppSetting))
                    for k, v in backup:
                        db.add(AppSetting(key=k, value=v))
                    await db.commit()


@pytest.mark.asyncio
async def test_jwt_auth_register_login_me_and_interceptor_protection():
    test_phone = f"139{str(uuid.uuid4().int % 100_000_000).zfill(8)}"
    async with lifespan(app):
        transport = ASGITransport(app=app)
        try:
            async with AsyncClient(transport=transport, base_url="http://test") as client:
                # 1. Unauthenticated /auth/me -> 401
                no_auth = await client.get("/api/auth/me")
                assert no_auth.status_code == 401

                # 2. Register new user -> 201 + 3-segment HS256 JWT
                reg = await client.post(
                    "/api/auth/register",
                    json={
                        "phone": test_phone,
                        "password": "passWord99",
                        "nickname": "测试行者",
                        "bio": "山川湖海皆可往",
                    },
                )
                assert reg.status_code == 201
                reg_body = reg.json()
                assert reg_body["token_type"] == "bearer"
                assert reg_body["access_token"].count(".") == 2
                assert reg_body["user"]["phone"] == test_phone
                assert reg_body["user"]["nickname"] == "测试行者"

                # 3. Duplicate phone registration -> 409
                dup = await client.post(
                    "/api/auth/register",
                    json={
                        "phone": test_phone,
                        "password": "passWord99",
                        "nickname": "重复行者",
                    },
                )
                assert dup.status_code == 409

                # 4. Wrong password login -> 401
                bad_login = await client.post(
                    "/api/auth/login",
                    json={"account": test_phone, "password": "wrong-password"},
                )
                assert bad_login.status_code == 401

                # 5. Correct password login -> 200 + JWT
                ok_login = await client.post(
                    "/api/auth/login",
                    json={"account": test_phone, "password": "passWord99"},
                )
                assert ok_login.status_code == 200
                token = ok_login.json()["access_token"]
                assert token.count(".") == 2

                # 6. /auth/me with valid Bearer JWT -> 200
                me = await client.get("/api/auth/me", headers={"Authorization": f"Bearer {token}"})
                assert me.status_code == 200
                assert me.json()["user"]["phone"] == test_phone

                # 7. PUT /auth/me updates profile -> 200
                upd = await client.put(
                    "/api/auth/me",
                    headers={"Authorization": f"Bearer {token}"},
                    json={"nickname": "新版行者", "bio": "已更新个性签名"},
                )
                assert upd.status_code == 200
                assert upd.json()["user"]["nickname"] == "新版行者"
                assert upd.json()["user"]["bio"] == "已更新个性签名"

                # 8. Tampered JWT -> 401
                tampered_token = token[:-4] + ("AAAA" if not token.endswith("AAAA") else "BBBB")
                tampered = await client.get(
                    "/api/auth/me",
                    headers={"Authorization": f"Bearer {tampered_token}"},
                )
                assert tampered.status_code == 401

                # 9. Expired JWT -> 401
                async with AsyncSessionLocal() as db:
                    u = (await db.execute(select(User).where(User.phone == test_phone))).scalar_one()
                    expired_token, _ = create_access_token(u, expires_in_seconds=-5)
                expired = await client.get(
                    "/api/auth/me",
                    headers={"Authorization": f"Bearer {expired_token}"},
                )
                assert expired.status_code == 401

                # 10. Protected write endpoint with invalid Bearer JWT -> 401
                tomorrow = (date.today() + timedelta(days=1)).isoformat()
                bad_booking = await client.post(
                    "/api/bookings",
                    headers={"Authorization": f"Bearer {tampered_token}"},
                    json={
                        "spot_id": "gugong",
                        "visit_date": tomorrow,
                        "session_slot": "上午场 08:30-12:00",
                        "ticket_type": "成人票",
                        "count": 1,
                        "visitor_name": "测试员",
                        "phone": "13800138000",
                    },
                )
                assert bad_booking.status_code == 401
        finally:
            async with AsyncSessionLocal() as db:
                await db.execute(delete(User).where(User.phone == test_phone))
                await db.commit()


@pytest.mark.asyncio
async def test_mall_products_and_pickup_points_endpoints():
    async with lifespan(app):
        transport = ASGITransport(app=app)
        async with AsyncClient(transport=transport, base_url="http://test") as client:
            r_all = await client.get("/api/products")
            assert r_all.status_code == 200
            data = r_all.json()
            assert data["total"] == 64
            cats = {item["category"] for item in data["items"]}
            assert cats == {"博物馆文创", "地方特产", "非遗手作", "户外装备"}
            assert all(item["image_jpg"].startswith("/scenes/") and item["image_jpg"].endswith(".jpg") for item in data["items"])

            r_cat = await client.get("/api/products", params={"category": "非遗手作"})
            assert r_cat.status_code == 200
            assert r_cat.json()["total"] == 14

            r_kw = await client.get("/api/products", params={"keyword": "黄鹤楼"})
            assert r_kw.status_code == 200
            assert r_kw.json()["total"] >= 1

            r_flash = await client.get("/api/products", params={"flash_only": "true"})
            assert r_flash.status_code == 200
            assert r_flash.json()["total"] >= 10

            r_pk = await client.get("/api/pickup-points")
            assert r_pk.status_code == 200
            pk_data = r_pk.json()
            assert pk_data["total"] == 18
            cities = {pt["city"] for pt in pk_data["items"]}
            assert {"北京", "武汉", "天津", "长沙"}.issubset(cities)
