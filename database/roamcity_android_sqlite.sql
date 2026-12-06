-- 山河行 (ShanHeXing) Android 客户端 SQLite 数据库建表与初始化脚本 (DB_VERSION = 3)
-- 数据库文件：roamcity_app.db
-- 共 22 张表（含外键关联、索引与基础初始化数据）

PRAGMA foreign_keys = ON;

-- 1. 本地安全认证用户表 (PBKDF2-HMAC-SHA256 加盐口令存储)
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

-- 2. 景区自提驿站 / 见面取货点表
CREATE TABLE IF NOT EXISTS pickup_points (
    id             TEXT PRIMARY KEY,
    name           TEXT NOT NULL,
    city           TEXT NOT NULL,
    spot_id        TEXT,
    address        TEXT NOT NULL,
    business_hours TEXT NOT NULL,
    contact_phone  TEXT
);

-- 3. 景点收藏表
CREATE TABLE IF NOT EXISTS favorites (
    spot_id    TEXT PRIMARY KEY,
    user_id    INTEGER DEFAULT 1,
    created_at INTEGER,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 4. 商城购物车表
CREATE TABLE IF NOT EXISTS cart (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER DEFAULT 1,
    product_id TEXT,
    title      TEXT,
    spec       TEXT,
    image      TEXT,
    price      INTEGER,
    count      INTEGER,
    selected   INTEGER,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 5. 收货地址表
CREATE TABLE IF NOT EXISTS addresses (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER DEFAULT 1,
    receiver   TEXT,
    phone      TEXT,
    region     TEXT,
    detail     TEXT,
    tag        TEXT,
    is_default INTEGER,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 6. 文创商城订单主表（支持快递邮寄与见面自提双模式）
CREATE TABLE IF NOT EXISTS shop_orders (
    order_no          TEXT PRIMARY KEY,
    user_id           INTEGER DEFAULT 1,
    receiver          TEXT,
    phone             TEXT,
    address           TEXT,
    items_summary     TEXT,
    cover_image       TEXT,
    total_amount      INTEGER,
    discount_amount   INTEGER,
    status            TEXT,
    pay_method        TEXT,
    tracking_no       TEXT,
    created_at        TEXT,
    items_json        TEXT,
    delivery_mode     TEXT DEFAULT 'EXPRESS',
    pickup_point_id   TEXT,
    pickup_point_name TEXT,
    pickup_address    TEXT,
    pickup_code       TEXT,
    pickup_slot       TEXT,
    verified_at       TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id),
    FOREIGN KEY (pickup_point_id) REFERENCES pickup_points (id)
);

-- 7. 文创商城订单商品明细表（1NF 规范化子表）
CREATE TABLE IF NOT EXISTS shop_order_items (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    order_no   TEXT NOT NULL,
    product_id TEXT,
    title      TEXT NOT NULL,
    spec       TEXT,
    image      TEXT,
    unit_price INTEGER NOT NULL,
    quantity   INTEGER NOT NULL,
    FOREIGN KEY (order_no) REFERENCES shop_orders (order_no)
);

-- 8. 见面取货核销流水表（6 位核验码与扫码交接审计记录）
CREATE TABLE IF NOT EXISTS pickup_verifications (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    order_no        TEXT NOT NULL,
    pickup_point_id TEXT,
    pickup_code     TEXT NOT NULL,
    verifier_note   TEXT,
    verified_at     TEXT NOT NULL,
    FOREIGN KEY (order_no) REFERENCES shop_orders (order_no),
    FOREIGN KEY (pickup_point_id) REFERENCES pickup_points (id)
);

-- 9. 景区电子门票预约订单表
CREATE TABLE IF NOT EXISTS ticket_orders (
    id             TEXT PRIMARY KEY,
    user_id        INTEGER DEFAULT 1,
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
    created_at     TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 10. 智能规划已存行程表
CREATE TABLE IF NOT EXISTS trips (
    id         TEXT PRIMARY KEY,
    user_id    INTEGER DEFAULT 1,
    title      TEXT,
    created_at TEXT,
    plan_json  TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 11. 旅行记账表
CREATE TABLE IF NOT EXISTS expenses (
    id       INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id  INTEGER DEFAULT 1,
    category TEXT,
    title    TEXT,
    amount   REAL,
    date     TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 12. 智能出行装备清单表
CREATE TABLE IF NOT EXISTS packing_items (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id            INTEGER DEFAULT 1,
    name               TEXT,
    category           TEXT,
    checked            INTEGER,
    related_product_id TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 13. 旅拍社区游记表
CREATE TABLE IF NOT EXISTS user_notes (
    id             TEXT PRIMARY KEY,
    user_id        INTEGER DEFAULT 1,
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
    content        TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 14. 游记评论表
CREATE TABLE IF NOT EXISTS note_comments (
    id      INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER DEFAULT 1,
    note_id TEXT,
    author  TEXT,
    content TEXT,
    time    TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 15. 游记点赞记录表
CREATE TABLE IF NOT EXISTS liked_notes (
    note_id TEXT PRIMARY KEY,
    user_id INTEGER DEFAULT 1,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 16. 华夏足迹打卡表
CREATE TABLE IF NOT EXISTS footprints (
    spot_id    TEXT PRIMARY KEY,
    user_id    INTEGER DEFAULT 1,
    visited_at TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 17. 自定义离线攻略表
CREATE TABLE IF NOT EXISTS custom_guides (
    id            TEXT PRIMARY KEY,
    guide_id      TEXT,
    guide_title   TEXT,
    category      TEXT,
    section_title TEXT,
    content       TEXT
);

-- 18. 网络接口响应缓存表
CREATE TABLE IF NOT EXISTS network_cache (
    cache_key    TEXT PRIMARY KEY,
    payload_json TEXT NOT NULL,
    source_url   TEXT,
    updated_at   INTEGER NOT NULL
);

-- 19. 搜索历史记录表
CREATE TABLE IF NOT EXISTS search_history (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    keyword      TEXT UNIQUE NOT NULL,
    result_count INTEGER DEFAULT 0,
    searched_at  TEXT NOT NULL
);

-- 20. 景点与商品真实评价晒单表
CREATE TABLE IF NOT EXISTS reviews (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id     INTEGER DEFAULT 1,
    target_type TEXT NOT NULL,
    target_id   TEXT NOT NULL,
    order_ref   TEXT,
    author      TEXT NOT NULL,
    rating      INTEGER NOT NULL,
    content     TEXT NOT NULL,
    tags        TEXT,
    created_at  TEXT NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 21. 用户卡券包与核销状态表
CREATE TABLE IF NOT EXISTS user_coupons (
    id            TEXT PRIMARY KEY,
    user_id       INTEGER DEFAULT 1,
    title         TEXT NOT NULL,
    threshold     INTEGER NOT NULL,
    discount      INTEGER NOT NULL,
    expire_date   TEXT,
    desc          TEXT,
    status        TEXT DEFAULT 'AVAILABLE',
    claimed_at    TEXT,
    used_order_no TEXT,
    used_at       TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 22. AI 行程助手对话历史表
CREATE TABLE IF NOT EXISTS ai_chat_messages (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id     INTEGER DEFAULT 1,
    session_id  TEXT NOT NULL,
    is_user     INTEGER NOT NULL,
    mode_tag    TEXT,
    content     TEXT NOT NULL,
    traces_json TEXT,
    plan_json   TEXT,
    created_at  TEXT NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 常用查询索引
CREATE INDEX IF NOT EXISTS idx_shop_orders_user ON shop_orders (user_id, status);
CREATE INDEX IF NOT EXISTS idx_shop_order_items_no ON shop_order_items (order_no);
CREATE INDEX IF NOT EXISTS idx_pickup_verifications_no ON pickup_verifications (order_no);
CREATE INDEX IF NOT EXISTS idx_ticket_orders_spot ON ticket_orders (spot_id);
CREATE INDEX IF NOT EXISTS idx_note_comments_note ON note_comments (note_id);
CREATE INDEX IF NOT EXISTS idx_custom_guides_gid ON custom_guides (guide_id);
CREATE INDEX IF NOT EXISTS idx_users_phone ON users (phone);
CREATE INDEX IF NOT EXISTS idx_search_history_kw ON search_history (keyword);
CREATE INDEX IF NOT EXISTS idx_reviews_target ON reviews (target_type, target_id);
CREATE INDEX IF NOT EXISTS idx_user_coupons_status ON user_coupons (user_id, status);
CREATE INDEX IF NOT EXISTS idx_ai_chat_user ON ai_chat_messages (user_id, id);

-- 初始化默认账号、驿站与业务示例数据
INSERT OR IGNORE INTO users (id, phone, username, nickname, bio, password_salt, password_hash, role, created_at)
VALUES (1, '13800138000', 'roamer', '山河旅人', '探索山河湖海 · 记录每一程风景', 'seed_salt', 'seed_hash', 'USER', '2026-12-01 09:00');

INSERT OR IGNORE INTO pickup_points (id, name, city, spot_id, address, business_hours, contact_phone) VALUES
    ('pk_gugong', '故宫神武门文创驿站', '北京', 'gugong', '北京市东城区景山前街4号神武门出口东侧文创屋', '08:30 - 18:00', '010-85007421'),
    ('pk_westlake', '西湖断桥风物自提点', '杭州', 'westlake', '杭州市西湖区白堤东口文创服务亭 2 号窗', '09:00 - 20:00', '0571-87179617'),
    ('pk_xian', '西安大唐不夜城取货驿站', '西安', 'terracotta', '西安市雁塔区慈恩路大唐不夜城步行街中段驿站', '09:30 - 22:00', '029-85512900'),
    ('pk_jiuzhaigou', '九寨沟游客中心服务柜', '阿坝', 'jiuzhaigou', '阿坝州九寨沟县漳扎镇游客中心大厅东侧 3 号柜', '07:30 - 18:30', '0837-7739753'),
    ('pk_lijiang', '丽江古城四方街文创屋', '丽江', 'lijiang', '丽江市古城区大研街道四方街北口花巷 12 号', '09:00 - 21:30', '0888-5121234'),
    ('pk_chengdu', '成都宽窄巷子蜀韵驿站', '成都', 'sanxingdui', '成都市青羊区宽巷子东入口文创自提中心', '09:00 - 21:00', '028-86259233');

INSERT INTO addresses (user_id, receiver, phone, region, detail, tag, is_default)
VALUES (1, '林知行', '13800138000', '北京市海淀区', '中关村南大街27号山河大厦808室', '学校', 1);

INSERT INTO packing_items (user_id, name, category, checked, related_product_id) VALUES
    (1, '身份证 / 学生证（半价必备）', '证件', 0, ''),
    (1, '高原医用便携氧气瓶', '高原装备', 0, 'p_oxygen_can'),
    (1, '手机磁吸 CPL 偏振镜', '摄影器材', 0, 'p_cpl_filter'),
    (1, '20000mAh 可登机快充充电宝', '数码电子', 1, 'p_powerbank'),
    (1, '三合一防风防水冲锋衣', '衣物穿戴', 0, 'p_jacket_3in1'),
    (1, 'SPF50+ 高倍防晒冰袖套装', '护肤防晒', 0, 'p_sunscreen_kit');

INSERT INTO expenses (user_id, category, title, amount, date) VALUES
    (1, '交通', '往返高铁/机票', 860.0, '2026-12-01'),
    (1, '住宿', '古城特色客栈 2 晚', 520.0, '2026-12-01'),
    (1, '门票', '景区联票预约', 395.0, '2026-12-01'),
    (1, '餐饮', '当地美食夜市', 310.0, '2026-12-01'),
    (1, '购物', '文创伴手礼', 207.0, '2026-12-01');

INSERT OR IGNORE INTO footprints (spot_id, user_id, visited_at) VALUES
    ('gugong', 1, '2026-11-18'),
    ('westlake', 1, '2026-11-18'),
    ('xian', 1, '2026-11-18');

INSERT OR IGNORE INTO user_coupons (id, user_id, title, threshold, discount, expire_date, desc, status, claimed_at) VALUES
    ('cp_new_15', 1, '新人文旅专享券', 99, 15, '2026-12-31', '商城全品类满 ¥99 立减 ¥15', 'AVAILABLE', '2026-12-01 09:00'),
    ('cp_culture_35', 1, '山河文创满减券', 199, 35, '2026-12-31', '满 ¥199 减 ¥35，支持自提与快递订单', 'AVAILABLE', '2026-12-01 09:00');

INSERT INTO reviews (user_id, target_type, target_id, order_ref, author, rating, content, tags, created_at) VALUES
    (1, 'SPOT', 'gugong', '', '林知行', 5, '早上 8 点半从午门进几乎不用排队，中轴线雪景加朱红宫墙拍照绝美，语音讲解也非常清晰。', '风景绝美,服务贴心', '2026-11-28'),
    (1, 'SPOT', 'jiuzhaigou', '', '清风行者', 5, '五花海的水色真的名不虚传，建议早上先坐观光车上长海再一路往下步行栈道。', '高原必去,空气清冽', '2026-11-25'),
    (1, 'SPOT', 'westlake', '', '江南一隅', 5, '断桥傍晚散步很舒服，在西湖风物点顺便自提了明前龙井礼盒，不用提着重物逛一天。', '出片圣地,自提方便', '2026-12-02'),
    (1, 'PRODUCT', 'p_gugong_fan', '', '浅夏旅人', 5, '宣纸洒金加上红墙烫金细节很高级，选了神武门驿站见面自提，核验码一扫 10 秒取货！', '做工精致,自提超快', '2026-12-03'),
    (1, 'PRODUCT', 'p_westlake_tea', '', '宋韵寻茶', 5, '铁罐密封很严实，拆开就是干爽的豆香，明前嫩芽冲泡后清甜回甘，送长辈很有面子。', '茶香浓郁,性价比高', '2026-12-01'),
    (1, 'PRODUCT', 'p_oxygen_can', '', '川西自驾侠', 5, '去稻城亚丁海拔 4600 米全靠它续命，面罩一体化按压特别顺手，景区现场买贵一半。', '高原救星,出行必备', '2026-11-30');
