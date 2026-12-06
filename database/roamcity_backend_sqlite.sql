-- 山河行（ShanHeXing）FastAPI 后端 SQLite 数据库建表与示例初始化脚本
-- 对应 ORM 模型：backend/app/db/models.py（默认连接 sqlite+aiosqlite:///./roamcity.db）

-- 1. 用户与 JWT 认证表
CREATE TABLE IF NOT EXISTS users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    username      VARCHAR(64) NOT NULL UNIQUE,
    phone         VARCHAR(20) NOT NULL UNIQUE,
    nickname      VARCHAR(64) NOT NULL,
    bio           VARCHAR(255) DEFAULT '探索山河湖海 · 记录每一程风景',
    password_salt VARCHAR(64) NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    role          VARCHAR(20) DEFAULT 'USER',
    created_at    DATETIME NOT NULL
);

-- 2. 景点与乐观锁余票表
CREATE TABLE IF NOT EXISTS spots (
    id             VARCHAR(64) PRIMARY KEY,
    name           VARCHAR(128) NOT NULL,
    en_name        VARCHAR(128) NOT NULL,
    city           VARCHAR(64) NOT NULL,
    category       VARCHAR(32) NOT NULL,
    rating         FLOAT DEFAULT 4.8,
    price          INTEGER DEFAULT 0,
    days_label     VARCHAR(32) DEFAULT '1天',
    duration_hours FLOAT DEFAULT 4.0,
    views          INTEGER DEFAULT 0,
    scene          VARCHAR(128) NOT NULL,
    gallery_json   TEXT DEFAULT '[]',
    description    TEXT NOT NULL,
    tags_json      TEXT DEFAULT '[]',
    lat            FLOAT NOT NULL,
    lng            FLOAT NOT NULL,
    daily_stock    INTEGER DEFAULT 200,
    version        INTEGER DEFAULT 1
);

-- 3. Hybrid RAG 攻略知识块表
CREATE TABLE IF NOT EXISTS guide_chunks (
    id             VARCHAR(80) PRIMARY KEY,
    guide_id       VARCHAR(64) NOT NULL,
    guide_title    VARCHAR(200) NOT NULL,
    category       VARCHAR(32) NOT NULL,
    section_title  VARCHAR(128) NOT NULL,
    content        TEXT NOT NULL,
    metadata_json  TEXT DEFAULT '{}',
    embedding_json TEXT DEFAULT '[]'
);

-- 4. 门票预约订单表
CREATE TABLE IF NOT EXISTS booking_orders (
    id           VARCHAR(32) PRIMARY KEY,
    spot_id      VARCHAR(64) NOT NULL,
    spot_name    VARCHAR(128) NOT NULL,
    visit_date   VARCHAR(16) NOT NULL,
    session_slot VARCHAR(64) NOT NULL,
    ticket_type  VARCHAR(32) NOT NULL,
    count        INTEGER NOT NULL,
    visitor_name VARCHAR(64) NOT NULL,
    phone        VARCHAR(20) NOT NULL,
    id_card      VARCHAR(24) DEFAULT '',
    email        VARCHAR(128) DEFAULT '',
    total_price  INTEGER NOT NULL,
    status       VARCHAR(20) DEFAULT 'CONFIRMED',
    created_at   DATETIME NOT NULL
);

-- 5. Agent 多轮对话历史表
CREATE TABLE IF NOT EXISTS chat_turns (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id  VARCHAR(64) NOT NULL,
    role        VARCHAR(16) NOT NULL,
    content     TEXT NOT NULL,
    intent_json TEXT DEFAULT '{}',
    created_at  DATETIME NOT NULL
);

-- 6. 收藏景点表
CREATE TABLE IF NOT EXISTS favorite_spots (
    spot_id    VARCHAR(64) PRIMARY KEY,
    created_at DATETIME NOT NULL
);

-- 7. 应用运行配置表
CREATE TABLE IF NOT EXISTS app_settings (
    key        VARCHAR(64) PRIMARY KEY,
    value      TEXT DEFAULT '',
    updated_at DATETIME NOT NULL
);

-- 索引
CREATE INDEX IF NOT EXISTS ix_users_username ON users (username);
CREATE INDEX IF NOT EXISTS ix_users_phone ON users (phone);
CREATE INDEX IF NOT EXISTS ix_spots_city ON spots (city);
CREATE INDEX IF NOT EXISTS ix_spots_category ON spots (category);
CREATE INDEX IF NOT EXISTS ix_guide_chunks_guide_id ON guide_chunks (guide_id);
CREATE INDEX IF NOT EXISTS ix_guide_chunks_category ON guide_chunks (category);
CREATE INDEX IF NOT EXISTS ix_booking_orders_spot_id ON booking_orders (spot_id);
CREATE INDEX IF NOT EXISTS ix_booking_orders_status ON booking_orders (status);
CREATE INDEX IF NOT EXISTS ix_chat_turns_session_id ON chat_turns (session_id);

-- 示例景点种子数据（完整 766 处景点与 59 条 RAG 攻略在应用首次启动时由 backend/app/db/seed.py 自动入库）
INSERT OR IGNORE INTO spots (
    id, name, en_name, city, category, rating, price, days_label,
    duration_hours, views, scene, description, tags_json, lat, lng, daily_stock, version
) VALUES
    ('gugong', '北京 · 故宫博物院', 'The Palace Museum', '北京', '人文历史', 4.9, 60, '1天', 5.0, 99800, 'gugong.jpg',
     '明清两代皇家宫殿，中轴线红墙琉璃瓦建筑群。', '["世界遗产","中轴线","古建"]', 39.9163, 116.3972, 300, 1),
    ('jiuzhaigou', '九寨沟', 'Jiuzhaigou Valley', '四川阿坝', '自然山水', 5.0, 335, '1天', 7.0, 102400, 'jiuzhaigou.jpg',
     '翠海、叠瀑、彩林、雪峰、藏情五绝俱全的人间仙境。', '["钙华彩池","五花海","藏族风情"]', 33.2600, 103.9186, 150, 1);
