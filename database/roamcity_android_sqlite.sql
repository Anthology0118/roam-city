-- RoamCity AI Android 客户端 SQLite 数据库建表与初始化脚本 (DB_VERSION = 2)
-- 数据库文件：roamcity_app.db

PRAGMA foreign_keys = OFF;

-- 1. 景点收藏表
CREATE TABLE IF NOT EXISTS favorites (
    spot_id    TEXT PRIMARY KEY,
    created_at INTEGER
);

-- 2. 商城购物车表
CREATE TABLE IF NOT EXISTS cart (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id TEXT,
    title      TEXT,
    spec       TEXT,
    image      TEXT,
    price      INTEGER,
    count      INTEGER,
    selected   INTEGER
);

-- 3. 收货地址表
CREATE TABLE IF NOT EXISTS addresses (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    receiver   TEXT,
    phone      TEXT,
    region     TEXT,
    detail     TEXT,
    tag        TEXT,
    is_default INTEGER
);

-- 4. 文创商城订单表
CREATE TABLE IF NOT EXISTS shop_orders (
    order_no        TEXT PRIMARY KEY,
    receiver        TEXT,
    phone           TEXT,
    address         TEXT,
    items_summary   TEXT,
    cover_image     TEXT,
    total_amount    INTEGER,
    discount_amount INTEGER,
    status          TEXT,
    pay_method      TEXT,
    tracking_no     TEXT,
    created_at      TEXT,
    items_json      TEXT
);

-- 5. 景区电子门票预约订单表
CREATE TABLE IF NOT EXISTS ticket_orders (
    id             TEXT PRIMARY KEY,
    spot_id        TEXT,
    spot_name      TEXT,
    visit_date     TEXT,
    session_slot   TEXT,
    ticket_type    TEXT,
    count          INTEGER,
    visitor_name   TEXT,
    phone          TEXT,
    id_card_masked TEXT,
    email          TEXT,
    total_price    INTEGER,
    status         TEXT,
    created_at     TEXT
);

-- 6. 智能规划已存行程表
CREATE TABLE IF NOT EXISTS trips (
    id         TEXT PRIMARY KEY,
    title      TEXT,
    created_at TEXT,
    plan_json  TEXT
);

-- 7. 旅行记账表
CREATE TABLE IF NOT EXISTS expenses (
    id       INTEGER PRIMARY KEY AUTOINCREMENT,
    category TEXT,
    title    TEXT,
    amount   REAL,
    date     TEXT
);

-- 8. 智能出行装备清单表
CREATE TABLE IF NOT EXISTS packing_items (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    name               TEXT,
    category           TEXT,
    checked            INTEGER,
    related_product_id TEXT
);

-- 9. 旅拍社区游记表
CREATE TABLE IF NOT EXISTS user_notes (
    id             TEXT PRIMARY KEY,
    title          TEXT,
    author         TEXT,
    avatar_tag     TEXT,
    city           TEXT,
    spot_id        TEXT,
    category       TEXT,
    cover          TEXT,
    local_uri      TEXT,
    likes          INTEGER,
    comments_count INTEGER,
    date           TEXT,
    tags_json      TEXT,
    content        TEXT
);

-- 10. 游记评论表
CREATE TABLE IF NOT EXISTS note_comments (
    id      INTEGER PRIMARY KEY AUTOINCREMENT,
    note_id TEXT,
    author  TEXT,
    content TEXT,
    time    TEXT
);

-- 11. 游记点赞记录表
CREATE TABLE IF NOT EXISTS liked_notes (
    note_id TEXT PRIMARY KEY
);

-- 12. 华夏足迹打卡表
CREATE TABLE IF NOT EXISTS footprints (
    spot_id    TEXT PRIMARY KEY,
    visited_at TEXT
);

-- 13. 自定义离线 RAG 攻略表
CREATE TABLE IF NOT EXISTS custom_guides (
    id            TEXT PRIMARY KEY,
    guide_id      TEXT,
    guide_title   TEXT,
    category      TEXT,
    section_title TEXT,
    content       TEXT
);

-- 14. 本地安全认证用户表 (PBKDF2-HMAC-SHA256 加盐口令存储)
CREATE TABLE IF NOT EXISTS users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    phone         TEXT UNIQUE NOT NULL,
    username      TEXT UNIQUE,
    nickname      TEXT NOT NULL,
    bio           TEXT,
    password_salt TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role          TEXT DEFAULT 'USER',
    created_at    TEXT
);

-- 15. OkHttp 网络接口响应缓存表 (支持断网回退 SQLite 缓存)
CREATE TABLE IF NOT EXISTS network_cache (
    cache_key    TEXT PRIMARY KEY,
    payload_json TEXT NOT NULL,
    source_url   TEXT,
    updated_at   INTEGER NOT NULL
);

-- 16. 搜索历史记录表 (驱动原生 ListView + BaseAdapter)
CREATE TABLE IF NOT EXISTS search_history (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    keyword      TEXT UNIQUE NOT NULL,
    result_count INTEGER DEFAULT 0,
    searched_at  TEXT NOT NULL
);

-- 常用查询索引
CREATE INDEX IF NOT EXISTS idx_ticket_orders_spot ON ticket_orders (spot_id);
CREATE INDEX IF NOT EXISTS idx_note_comments_note ON note_comments (note_id);
CREATE INDEX IF NOT EXISTS idx_custom_guides_gid ON custom_guides (guide_id);
CREATE INDEX IF NOT EXISTS idx_users_phone ON users (phone);
CREATE INDEX IF NOT EXISTS idx_search_history_kw ON search_history (keyword);

-- 初始化基础数据
INSERT INTO addresses (receiver, phone, region, detail, tag, is_default)
VALUES ('林漫游', '13800138000', '北京市海淀区', '中关村南大街27号漫游大厦808室', '学校', 1);

INSERT INTO packing_items (name, category, checked, related_product_id) VALUES
    ('身份证 / 学生证（半价必备）', '证件', 0, ''),
    ('高原医用便携氧气瓶', '高原装备', 0, 'p_oxygen_can'),
    ('手机磁吸 CPL 偏振镜', '摄影器材', 0, 'p_cpl_filter'),
    ('20000mAh 可登机快充充电宝', '数码电子', 1, 'p_powerbank'),
    ('三合一防风防水冲锋衣', '衣物穿戴', 0, 'p_jacket_3in1'),
    ('SPF50+ 高倍防晒冰袖套装', '护肤防晒', 0, 'p_sunscreen_kit');

INSERT INTO expenses (category, title, amount, date) VALUES
    ('交通', '往返高铁/机票', 860.0, '2026-12-01'),
    ('住宿', '古城特色客栈 2 晚', 520.0, '2026-12-01'),
    ('门票', '景区联票预约', 395.0, '2026-12-01'),
    ('餐饮', '当地美食夜市', 310.0, '2026-12-01'),
    ('购物', '文创伴手礼', 207.0, '2026-12-01');

INSERT OR IGNORE INTO footprints (spot_id, visited_at) VALUES
    ('gugong', '2026-11-18'),
    ('westlake', '2026-11-18'),
    ('xian', '2026-11-18');
