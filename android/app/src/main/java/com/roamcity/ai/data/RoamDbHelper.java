package com.roamcity.ai.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.roamcity.ai.security.CryptoVault;

public class RoamDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "roamcity_app.db";
    private static final int DB_VERSION = 5;

    public RoamDbHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createTables(db);
        ensureDefaultUser(db);
        seedDefaults(db);
        seedV3Defaults(db);
        seedV4Defaults(db);
    }

    private void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, phone TEXT UNIQUE NOT NULL, username TEXT UNIQUE, " +
                "nickname TEXT NOT NULL, bio TEXT, password_salt TEXT NOT NULL, password_hash TEXT NOT NULL, " +
                "role TEXT DEFAULT 'USER', created_at TEXT)");

        db.execSQL("CREATE TABLE IF NOT EXISTS pickup_points (" +
                "id TEXT PRIMARY KEY, name TEXT NOT NULL, city TEXT NOT NULL, spot_id TEXT, " +
                "address TEXT NOT NULL, business_hours TEXT NOT NULL, contact_phone TEXT)");

        db.execSQL("CREATE TABLE IF NOT EXISTS favorites (" +
                "spot_id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, created_at INTEGER, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS cart (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, product_id TEXT, title TEXT, " +
                "spec TEXT, image TEXT, price INTEGER, count INTEGER, selected INTEGER, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS addresses (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, receiver TEXT, phone TEXT, " +
                "region TEXT, detail TEXT, tag TEXT, is_default INTEGER, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS shop_orders (" +
                "order_no TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, receiver TEXT, phone TEXT, address TEXT, " +
                "items_summary TEXT, cover_image TEXT, total_amount INTEGER, discount_amount INTEGER, " +
                "status TEXT, pay_method TEXT, tracking_no TEXT, created_at TEXT, items_json TEXT, " +
                "delivery_mode TEXT DEFAULT 'EXPRESS', pickup_point_id TEXT, pickup_point_name TEXT, " +
                "pickup_address TEXT, pickup_code TEXT, pickup_slot TEXT, verified_at TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id), " +
                "FOREIGN KEY(pickup_point_id) REFERENCES pickup_points(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS shop_order_items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, order_no TEXT NOT NULL, product_id TEXT, title TEXT NOT NULL, " +
                "spec TEXT, image TEXT, unit_price INTEGER NOT NULL, quantity INTEGER NOT NULL, " +
                "FOREIGN KEY(order_no) REFERENCES shop_orders(order_no))");

        db.execSQL("CREATE TABLE IF NOT EXISTS pickup_verifications (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, order_no TEXT NOT NULL, pickup_point_id TEXT, " +
                "pickup_code TEXT NOT NULL, verifier_note TEXT, verified_at TEXT NOT NULL, " +
                "FOREIGN KEY(order_no) REFERENCES shop_orders(order_no), " +
                "FOREIGN KEY(pickup_point_id) REFERENCES pickup_points(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS ticket_orders (" +
                "id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, spot_id TEXT, spot_name TEXT, visit_date TEXT, " +
                "session_slot TEXT, ticket_type TEXT, count INTEGER, visitor_name TEXT, phone TEXT, " +
                "id_card_masked TEXT, email TEXT, total_price INTEGER, status TEXT, created_at TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS trips (" +
                "id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, title TEXT, created_at TEXT, plan_json TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, category TEXT, title TEXT, " +
                "amount REAL, date TEXT, FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS packing_items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, name TEXT, category TEXT, " +
                "checked INTEGER, related_product_id TEXT, FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS user_notes (" +
                "id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, title TEXT, author TEXT, avatar_tag TEXT, " +
                "city TEXT, spot_id TEXT, category TEXT, cover TEXT, local_uri TEXT, likes INTEGER, " +
                "comments_count INTEGER, date TEXT, tags_json TEXT, content TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS note_comments (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, note_id TEXT, author TEXT, " +
                "content TEXT, time TEXT, FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS liked_notes (" +
                "note_id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS footprints (" +
                "spot_id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, visited_at TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS custom_guides (" +
                "id TEXT PRIMARY KEY, guide_id TEXT, guide_title TEXT, category TEXT, section_title TEXT, content TEXT)");

        db.execSQL("CREATE TABLE IF NOT EXISTS network_cache (" +
                "cache_key TEXT PRIMARY KEY, payload_json TEXT NOT NULL, source_url TEXT, updated_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE IF NOT EXISTS search_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, keyword TEXT UNIQUE NOT NULL, result_count INTEGER DEFAULT 0, searched_at TEXT NOT NULL)");

        db.execSQL("CREATE TABLE IF NOT EXISTS reviews (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, target_type TEXT NOT NULL, " +
                "target_id TEXT NOT NULL, order_ref TEXT, author TEXT NOT NULL, rating INTEGER NOT NULL, " +
                "content TEXT NOT NULL, tags TEXT, created_at TEXT NOT NULL, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS user_coupons (" +
                "id TEXT PRIMARY KEY, user_id INTEGER DEFAULT 1, title TEXT NOT NULL, threshold INTEGER NOT NULL, " +
                "discount INTEGER NOT NULL, expire_date TEXT, desc TEXT, status TEXT DEFAULT 'AVAILABLE', " +
                "claimed_at TEXT, used_order_no TEXT, used_at TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS ai_chat_messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER DEFAULT 1, session_id TEXT NOT NULL, " +
                "is_user INTEGER NOT NULL, mode_tag TEXT, content TEXT NOT NULL, traces_json TEXT, " +
                "plan_json TEXT, created_at TEXT NOT NULL, " +
                "FOREIGN KEY(user_id) REFERENCES users(id))");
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
            uv.put("phone", "13622223333");
            uv.put("username", "roamer");
            uv.put("nickname", "山河旅人");
            uv.put("bio", "探索山河湖海 · 记录每一程风景");
            uv.put("password_salt", salt);
            uv.put("password_hash", digest);
            uv.put("role", "USER");
            uv.put("created_at", "2026-12-01 09:00");
            db.insertWithOnConflict("users", null, uv, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    private void seedDefaults(SQLiteDatabase db) {
        ContentValues addr = new ContentValues();
        addr.put("user_id", 1);
        addr.put("receiver", "林知行");
        addr.put("phone", "13622223333");
        addr.put("region", "北京市海淀区");
        addr.put("detail", "中关村南大街27号山河大厦808室");
        addr.put("tag", "学校");
        addr.put("is_default", 1);
        db.insert("addresses", null, addr);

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
            cv.put("user_id", 1);
            cv.put("name", p[0]);
            cv.put("category", p[1]);
            cv.put("checked", Integer.parseInt(p[2]));
            cv.put("related_product_id", p[3]);
            db.insert("packing_items", null, cv);
        }

        Object[][] exps = {
                {"交通", "往返高铁/机票", 860.0, "2026-12-01"},
                {"住宿", "古城特色客栈 2 晚", 520.0, "2026-12-01"},
                {"门票", "景区联票预约", 395.0, "2026-12-01"},
                {"餐饮", "当地美食夜市", 310.0, "2026-12-01"},
                {"购物", "文创伴手礼", 207.0, "2026-12-01"}
        };
        for (Object[] e : exps) {
            ContentValues cv = new ContentValues();
            cv.put("user_id", 1);
            cv.put("category", (String) e[0]);
            cv.put("title", (String) e[1]);
            cv.put("amount", (Double) e[2]);
            cv.put("date", (String) e[3]);
            db.insert("expenses", null, cv);
        }

        String[] visited = {"gugong", "westlake", "xian"};
        for (String sid : visited) {
            ContentValues cv = new ContentValues();
            cv.put("spot_id", sid);
            cv.put("user_id", 1);
            cv.put("visited_at", "2026-11-18");
            db.insert("footprints", null, cv);
        }
    }

    private void seedV3Defaults(SQLiteDatabase db) {
        if (countRows(db, "pickup_points") == 0) {
            String[][] points = {
                    {"pk_gugong", "故宫神武门文创驿站", "北京", "gugong", "北京市东城区景山前街4号神武门出口东侧文创屋", "08:30 - 18:00", "010-85007421"},
                    {"pk_westlake", "西湖断桥风物自提点", "杭州", "westlake", "杭州市西湖区白堤东口文创服务亭 2 号窗", "09:00 - 20:00", "0571-87179617"},
                    {"pk_xian", "西安大唐不夜城取货驿站", "西安", "terracotta", "西安市雁塔区慈恩路大唐不夜城步行街中段驿站", "09:30 - 22:00", "029-85512900"},
                    {"pk_jiuzhaigou", "九寨沟游客中心服务柜", "阿坝", "jiuzhaigou", "阿坝州九寨沟县漳扎镇游客中心大厅东侧 3 号柜", "07:30 - 18:30", "0837-7739753"},
                    {"pk_lijiang", "丽江古城四方街文创屋", "丽江", "lijiang", "丽江市古城区大研街道四方街北口花巷 12 号", "09:00 - 21:30", "0888-5121234"},
                    {"pk_chengdu", "成都宽窄巷子蜀韵驿站", "成都", "sanxingdui", "成都市青羊区宽巷子东入口文创自提中心", "09:00 - 21:00", "028-86259233"}
            };
            for (String[] pt : points) {
                ContentValues cv = new ContentValues();
                cv.put("id", pt[0]);
                cv.put("name", pt[1]);
                cv.put("city", pt[2]);
                cv.put("spot_id", pt[3]);
                cv.put("address", pt[4]);
                cv.put("business_hours", pt[5]);
                cv.put("contact_phone", pt[6]);
                db.insertWithOnConflict("pickup_points", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            }
        }

        if (countRows(db, "user_coupons") == 0) {
            Object[][] coupons = {
                    {"cp_new_15", "新人文旅专享券", 99, 15, "2026-12-31", "商城全品类满 ¥99 立减 ¥15"},
                    {"cp_culture_35", "山河文创满减券", 199, 35, "2026-12-31", "满 ¥199 减 ¥35，支持自提与快递订单"}
            };
            for (Object[] c : coupons) {
                ContentValues cv = new ContentValues();
                cv.put("id", (String) c[0]);
                cv.put("user_id", 1);
                cv.put("title", (String) c[1]);
                cv.put("threshold", (Integer) c[2]);
                cv.put("discount", (Integer) c[3]);
                cv.put("expire_date", (String) c[4]);
                cv.put("desc", (String) c[5]);
                cv.put("status", "AVAILABLE");
                cv.put("claimed_at", "2026-12-01 09:00");
                db.insertWithOnConflict("user_coupons", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            }
        }

        if (countRows(db, "reviews") == 0) {
            Object[][] reviews = {
                    {"SPOT", "gugong", "林知行", 5, "早上 8 点半从午门进几乎不用排队，中轴线雪景加朱红宫墙拍照绝美，语音讲解也非常清晰。", "风景绝美,服务贴心", "2026-11-28"},
                    {"SPOT", "jiuzhaigou", "清风行者", 5, "五花海的水色真的名不虚传，建议早上先坐观光车上长海再一路往下步行栈道。", "高原必去,空气清冽", "2026-11-25"},
                    {"SPOT", "westlake", "江南一隅", 5, "断桥傍晚散步很舒服，在西湖风物点顺便自提了明前龙井礼盒，不用提着重物逛一天。", "出片圣地,自提方便", "2026-12-02"},
                    {"PRODUCT", "p_gugong_fan", "浅夏旅人", 5, "宣纸洒金加上红墙烫金细节很高级，选了神武门驿站见面自提，核验码一扫 10 秒取货！", "做工精致,自提超快", "2026-12-03"},
                    {"PRODUCT", "p_westlake_tea", "宋韵寻茶", 5, "铁罐密封很严实，拆开就是干爽的豆香，明前嫩芽冲泡后清甜回甘，送长辈很有面子。", "茶香浓郁,性价比高", "2026-12-01"},
                    {"PRODUCT", "p_oxygen_can", "川西自驾侠", 5, "去稻城亚丁海拔 4600 米全靠它续命，面罩一体化按压特别顺手，景区现场买贵一半。", "高原救星,出行必备", "2026-11-30"}
            };
            for (Object[] r : reviews) {
                ContentValues cv = new ContentValues();
                cv.put("user_id", 1);
                cv.put("target_type", (String) r[0]);
                cv.put("target_id", (String) r[1]);
                cv.put("order_ref", "");
                cv.put("author", (String) r[2]);
                cv.put("rating", (Integer) r[3]);
                cv.put("content", (String) r[4]);
                cv.put("tags", (String) r[5]);
                cv.put("created_at", (String) r[6]);
                db.insert("reviews", null, cv);
            }
        }
    }

    private int countRows(SQLiteDatabase db, String table) {
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    private void ensureColumn(SQLiteDatabase db, String table, String columnName, String columnDef) {
        boolean exists = false;
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            while (c.moveToNext()) {
                if (columnName.equalsIgnoreCase(c.getString(1))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + columnName + " " + columnDef);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        createTables(db);
        if (oldVersion < 3) {
            String[] userTables = {
                    "favorites", "cart", "addresses", "shop_orders", "ticket_orders",
                    "trips", "expenses", "packing_items", "user_notes", "note_comments",
                    "liked_notes", "footprints"
            };
            for (String tbl : userTables) {
                ensureColumn(db, tbl, "user_id", "INTEGER DEFAULT 1");
            }
            ensureColumn(db, "shop_orders", "delivery_mode", "TEXT DEFAULT 'EXPRESS'");
            ensureColumn(db, "shop_orders", "pickup_point_id", "TEXT");
            ensureColumn(db, "shop_orders", "pickup_point_name", "TEXT");
            ensureColumn(db, "shop_orders", "pickup_address", "TEXT");
            ensureColumn(db, "shop_orders", "pickup_code", "TEXT");
            ensureColumn(db, "shop_orders", "pickup_slot", "TEXT");
            ensureColumn(db, "shop_orders", "verified_at", "TEXT");
        }
        if (oldVersion < 5) {
            migrateV5DefaultAccount(db);
        }
        ensureDefaultUser(db);
        seedV3Defaults(db);
        seedV4Defaults(db);
    }

    private void migrateV5DefaultAccount(SQLiteDatabase db) {
        boolean hasNewPhone = false;
        try (Cursor c = db.rawQuery("SELECT id FROM users WHERE phone='13622223333'", null)) {
            hasNewPhone = c.moveToFirst();
        }
        if (!hasNewPhone) {
            ContentValues uv = new ContentValues();
            uv.put("phone", "13622223333");
            db.update("users", uv, "phone=?", new String[]{"13800138000"});
        }
        ContentValues av = new ContentValues();
        av.put("phone", "13622223333");
        db.update("addresses", av, "phone=?", new String[]{"13800138000"});
    }

    private void seedV4Defaults(SQLiteDatabase db) {
        String[][] extraPoints = {
                {"pk_wuhan_yellowcrane", "武汉黄鹤楼南门荆楚驿站", "武汉", "yellowcrane", "武汉市武昌区蛇山西山坡特1号黄鹤楼游客中心B区", "08:30 - 18:00", "027-88875096"},
                {"pk_wuhan_jianghan", "武汉江汉路百年关楼驿站", "武汉", "jianghanlu", "武汉市江汉区沿江大道江汉关大楼旁文创服务亭", "10:00 - 22:00", "027-82831199"},
                {"pk_shanghai_bund", "上海外滩万国风物站", "上海", "bund", "上海市黄浦区中山东一路南京路广场游客服务中心", "09:30 - 21:30", "021-63218800"},
                {"pk_changsha_juzizhou", "长沙橘子洲湘江文创柜", "长沙", "yuelu", "长沙市岳麓区橘子洲景区地铁口游客广场东翼", "08:30 - 20:30", "0731-88614640"},
                {"pk_tianjin_wudadao", "天津五大道民园广场驿站", "天津", "wudadao", "天津市和平区重庆道83号民园体育场西门游客柜台", "09:00 - 20:00", "022-23310668"},
                {"pk_chongqing_hongyadong", "重庆洪崖洞巴渝江景取货点", "重庆", "hongyadong", "重庆市渝中区嘉陵江滨江路88号4楼非遗城市阳台", "10:00 - 22:30", "023-63039988"},
                {"pk_nanjing_fuzimiao", "南京夫子庙秦淮灯影驿站", "南京", "fuzimiao", "南京市秦淮区贡院街152号大成殿广场文创驿站", "09:00 - 21:30", "025-52209788"},
                {"pk_suzhou_pingjiang", "苏州平江路姑苏非遗亭", "苏州", "pingjianglu", "苏州市姑苏区平江路大儒巷口吴韵游客驿站", "09:00 - 20:30", "0512-67271616"},
                {"pk_guangzhou_yongqing", "广州永庆坊西关骑楼驿站", "广州", "yongqingfang", "广州市荔湾区恩宁路99号粤剧艺术博物馆东门口", "09:30 - 21:00", "020-81820088"},
                {"pk_guilin_yangshuo", "桂林阳朔西街漓江驿站", "桂林", "guilin", "桂林市阳朔县西街叠翠路游客服务柜台 1 号窗", "08:30 - 21:30", "0773-8822399"},
                {"pk_xiamen_gulangyu", "厦门鼓浪屿钢琴码头自提站", "厦门", "gulangyu", "厦门市思明区鼓浪屿龙头路海滨邮局旁伴手礼屋", "08:30 - 21:00", "0592-2063566"},
                {"pk_sanya_yalong", "三亚亚龙湾南海热带驿站", "三亚", "sanya", "三亚市吉阳区亚龙湾中心广场滨海珊瑚文创亭", "09:00 - 21:30", "0898-88567788"}
        };
        for (String[] pt : extraPoints) {
            ContentValues cv = new ContentValues();
            cv.put("id", pt[0]);
            cv.put("name", pt[1]);
            cv.put("city", pt[2]);
            cv.put("spot_id", pt[3]);
            cv.put("address", pt[4]);
            cv.put("business_hours", pt[5]);
            cv.put("contact_phone", pt[6]);
            db.insertWithOnConflict("pickup_points", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        }

        if (countRows(db, "reviews") < 12) {
            Object[][] extraReviews = {
                    {"SPOT", "yellowcrane", "楚天行客", 5, "黄鹤楼公园登顶看长江大桥与龟山同框特别震撼，傍晚走去户部巷吃热干面顺路不绕弯。", "视野开阔,江城地标", "2026-12-03"},
                    {"SPOT", "jianghanlu", "汉口漫游家", 5, "百年江汉关和民国建筑夜景很浪漫，旁边就能顺便在江汉关驿站自提汉绣书签。", "夜景浪漫,自提便捷", "2026-12-02"},
                    {"SPOT", "wudadao", "海河旅拍", 5, "五大道万国洋楼群非常安静好拍，从民园广场租一辆双人自行车骑一圈太惬意了。", "建筑精美,散步优选", "2026-12-01"},
                    {"SPOT", "yuelu", "星城风月", 5, "爱晚亭红叶配上岳麓书院千古雅韵，记得在橘子洲地铁口扫码领讲解地图。", "文化厚重,免费预约", "2026-11-29"},
                    {"SPOT", "hongyadong", "山城夜猫", 5, "晚八点从千厮门大桥拍整个洪崖洞全景简直赛博朋克拉满，桥头下台阶就能进驿站取货。", "夜景绝绝子,不走回头路", "2026-11-30"},
                    {"SPOT", "fuzimiao", "金陵画舫", 5, "秦淮河夜游坐手摇画舫很有氛围感，大成殿文创驿站兑换的荷花灯孩子非常喜欢。", "桨声灯影,亲子必去", "2026-12-01"},
                    {"PRODUCT", "p_yellowcrane_lamp", "武汉小陈", 5, "黄铜镂空透光太精致了，晚上亮灯时桌面都有黄鹤楼剪影，黄鹤楼南门驿站核验超快！", "做工精细,自提秒核", "2026-12-04"},
                    {"PRODUCT", "p_wuhan_hotdry", "过早爱好者", 5, "黑芝麻酱特别香，水掸碱面很劲道，加了萝卜丁和酸豆角在家也能吃到地道武汉过早。", "麻酱醇香,分量足", "2026-12-03"},
                    {"PRODUCT", "p_nirenzhang_clay", "津门收藏控", 5, "不愧是国家级非遗泥人张，矿物彩绘色彩饱和度很高，细节神态栩栩如生。", "非遗精品,收藏佳作", "2026-12-02"},
                    {"PRODUCT", "p_hunanmuseum_bag", "星城学妹", 5, "马王堆云纹质感绝美，帆布加厚防水很能装，背去图书馆和自习室朋友都问链接。", "容量大,质感高级", "2026-12-01"},
                    {"PRODUCT", "p_chaoshan_dancong", "功夫茶痴", 5, "鸭屎香一开水冲泡就是兰花蜜香扑鼻，十泡后汤色依旧清甜，两罐装送茶友体面。", "高香耐泡,炭焙正宗", "2026-12-02"},
                    {"PRODUCT", "p_hanxiu_bookmark", "楚韵留声", 5, "汉绣双面刺绣针脚平整又饱满，真丝流苏手感细腻，作为武汉行纪念品太合适了。", "非遗汉绣,精致典雅", "2026-12-04"},
                    {"PRODUCT", "p_trekking_poles", "川西重装", 5, "折叠起来才一瓶矿泉水长度，走牛奶海和长白山徒步全靠它保护膝盖，非常扎实。", "超轻碳纤,爬坡省力", "2026-11-28"},
                    {"PRODUCT", "p_dali_tie_dye", "风花雪月", 5, "真正白族阿妈手工板蓝根染制的，水洗不掉色还很软糯亲肤，洱海海风大拿它当披肩正合适。", "植物草木染,拍照上镜", "2026-12-01"}
            };
            for (Object[] r : extraReviews) {
                ContentValues cv = new ContentValues();
                cv.put("user_id", 1);
                cv.put("target_type", (String) r[0]);
                cv.put("target_id", (String) r[1]);
                cv.put("order_ref", "");
                cv.put("author", (String) r[2]);
                cv.put("rating", (Integer) r[3]);
                cv.put("content", (String) r[4]);
                cv.put("tags", (String) r[5]);
                cv.put("created_at", (String) r[6]);
                db.insert("reviews", null, cv);
            }
        }
    }
}
