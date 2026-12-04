package com.roamcity.ai.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.roamcity.ai.security.CryptoVault;

public class RoamDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "roamcity_app.db";
    private static final int DB_VERSION = 2;

    public RoamDbHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createTables(db);
        seedDefaults(db);
        ensureDefaultUser(db);
    }

    private void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS favorites (spot_id TEXT PRIMARY KEY, created_at INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS cart (id INTEGER PRIMARY KEY AUTOINCREMENT, product_id TEXT, title TEXT, spec TEXT, image TEXT, price INTEGER, count INTEGER, selected INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS addresses (id INTEGER PRIMARY KEY AUTOINCREMENT, receiver TEXT, phone TEXT, region TEXT, detail TEXT, tag TEXT, is_default INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS shop_orders (order_no TEXT PRIMARY KEY, receiver TEXT, phone TEXT, address TEXT, items_summary TEXT, cover_image TEXT, total_amount INTEGER, discount_amount INTEGER, status TEXT, pay_method TEXT, tracking_no TEXT, created_at TEXT, items_json TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS ticket_orders (id TEXT PRIMARY KEY, spot_id TEXT, spot_name TEXT, visit_date TEXT, session_slot TEXT, ticket_type TEXT, count INTEGER, visitor_name TEXT, phone TEXT, id_card_masked TEXT, email TEXT, total_price INTEGER, status TEXT, created_at TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS trips (id TEXT PRIMARY KEY, title TEXT, created_at TEXT, plan_json TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT, title TEXT, amount REAL, date TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS packing_items (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, category TEXT, checked INTEGER, related_product_id TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS user_notes (id TEXT PRIMARY KEY, title TEXT, author TEXT, avatar_tag TEXT, city TEXT, spot_id TEXT, category TEXT, cover TEXT, local_uri TEXT, likes INTEGER, comments_count INTEGER, date TEXT, tags_json TEXT, content TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS note_comments (id INTEGER PRIMARY KEY AUTOINCREMENT, note_id TEXT, author TEXT, content TEXT, time TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS liked_notes (note_id TEXT PRIMARY KEY)");
        db.execSQL("CREATE TABLE IF NOT EXISTS footprints (spot_id TEXT PRIMARY KEY, visited_at TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_guides (id TEXT PRIMARY KEY, guide_id TEXT, guide_title TEXT, category TEXT, section_title TEXT, content TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY AUTOINCREMENT, phone TEXT UNIQUE NOT NULL, username TEXT UNIQUE, nickname TEXT NOT NULL, bio TEXT, password_salt TEXT NOT NULL, password_hash TEXT NOT NULL, role TEXT DEFAULT 'USER', created_at TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS network_cache (cache_key TEXT PRIMARY KEY, payload_json TEXT NOT NULL, source_url TEXT, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS search_history (id INTEGER PRIMARY KEY AUTOINCREMENT, keyword TEXT UNIQUE NOT NULL, result_count INTEGER DEFAULT 0, searched_at TEXT NOT NULL)");
    }

    private void ensureDefaultUser(SQLiteDatabase db) {
        int count = 0;
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM users", null)) {
            if (c.moveToFirst()) count = c.getInt(0);
        }
        if (count == 0) {
            String salt = CryptoVault.generateSalt();
            String digest = CryptoVault.hashPassword("123456", salt);
            ContentValues uv = new ContentValues();
            uv.put("phone", "13800138000");
            uv.put("username", "roamer");
            uv.put("nickname", "山河漫游者");
            uv.put("bio", "走遍华夏 34 省市的山川湖海");
            uv.put("password_salt", salt);
            uv.put("password_hash", digest);
            uv.put("role", "USER");
            uv.put("created_at", "2026-12-01 09:00");
            db.insertWithOnConflict("users", null, uv, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    private void seedDefaults(SQLiteDatabase db) {
        // Default shipping address
        ContentValues addr = new ContentValues();
        addr.put("receiver", "林漫游");
        addr.put("phone", "13800138000");
        addr.put("region", "北京市海淀区");
        addr.put("detail", "中关村南大街27号漫游大厦808室");
        addr.put("tag", "学校");
        addr.put("is_default", 1);
        db.insert("addresses", null, addr);

        // Seed initial packing checklist
        String[][] pack = {
                {"身份证 / 学生证（半价必备）", "证件", "0", ""},
                {"高原医用便携氧气瓶", "高原装备", "0", "p_oxygen_can"},
                {"手机磁吸 CPL 偏振镜", "摄影器材", "0", "p_cpl_filter"},
                {"20000mAh 可登机快充充电宝", "数码电子", "1", "p_powerbank"},
                {"三合一防风防水冲锋衣", "衣物穿戴", "0", "p_jacket_3in1"},
                {"SPF50+ 高倍防晒冰袖套装", "护肤防晒", "0", "p_sunscreen_kit"}
        };
        for (String[] p : pack) {
            ContentValues cv = new ContentValues();
            cv.put("name", p[0]);
            cv.put("category", p[1]);
            cv.put("checked", Integer.parseInt(p[2]));
            cv.put("related_product_id", p[3]);
            db.insert("packing_items", null, cv);
        }

        // Seed initial travel expenses for DonutChart visualization
        Object[][] exps = {
                {"交通", "往返高铁/机票", 860.0, "2026-12-01"},
                {"住宿", "古城特色客栈 2 晚", 520.0, "2026-12-01"},
                {"门票", "景区联票预约", 395.0, "2026-12-01"},
                {"餐饮", "当地美食夜市", 310.0, "2026-12-01"},
                {"购物", "文创伴手礼", 207.0, "2026-12-01"}
        };
        for (Object[] e : exps) {
            ContentValues cv = new ContentValues();
            cv.put("category", (String) e[0]);
            cv.put("title", (String) e[1]);
            cv.put("amount", (Double) e[2]);
            cv.put("date", (String) e[3]);
            db.insert("expenses", null, cv);
        }

        // Seed 3 initial visited footprints so the Footprint Wall looks rich out-of-the-box
        String[] visited = {"gugong", "westlake", "xian"};
        for (String sid : visited) {
            ContentValues cv = new ContentValues();
            cv.put("spot_id", sid);
            cv.put("visited_at", "2026-11-18");
            db.insert("footprints", null, cv);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        createTables(db);
        ensureDefaultUser(db);
    }
}
