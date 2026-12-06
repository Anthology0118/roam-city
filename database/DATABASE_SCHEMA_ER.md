# 山河行（ShanHeXing）数据库设计与 ER 关系文档

> 本文档对应系统最新持久化架构：**Android 本地 SQLite v4（`roamcity_app.db`，共 22 张表 · 含显式 `FOREIGN KEY` 外键约束、11 条查询索引、18 城景区自提驿站与 20 条初始真实评价）** 与 **FastAPI 后端 SQLite（`roamcity.db`，共 7 张表 · 含 9 条查询索引）**。
>
> 配套可执行建表脚本：[Android 建表脚本](roamcity_android_sqlite.sql) ｜ [Backend 建表脚本](roamcity_backend_sqlite.sql)

---

## 一、可视化架构图（PNG 高清图）

### 1. 全平台实体关系图（ER Diagram）

![山河行数据库实体关系图](../images/database-er-diagram.png)

### 2. 全量 29 张数据表结构总览

![山河行全量数据表结构总览](../images/database-tables-overview.png)

---

## 二、Mermaid 实体关系代码（可直接用于答辩/论文渲染）

### 1. Android 客户端 SQLite v4（22 张表）

```mermaid
erDiagram
    users {
        INTEGER id PK
        TEXT phone UK
        TEXT username UK
        TEXT nickname
        TEXT bio
        TEXT password_salt
        TEXT password_hash
        TEXT role
        TEXT created_at
    }
    pickup_points {
        TEXT id PK
        TEXT name
        TEXT city
        TEXT spot_id
        TEXT address
        TEXT business_hours
        TEXT contact_phone
    }
    favorites {
        TEXT spot_id PK
        INTEGER user_id FK
        INTEGER created_at
    }
    cart {
        INTEGER id PK
        INTEGER user_id FK
        TEXT product_id
        TEXT title
        TEXT spec
        TEXT image
        INTEGER price
        INTEGER count
        INTEGER selected
    }
    addresses {
        INTEGER id PK
        INTEGER user_id FK
        TEXT receiver
        TEXT phone
        TEXT region
        TEXT detail
        TEXT tag
        INTEGER is_default
    }
    shop_orders {
        TEXT order_no PK
        INTEGER user_id FK
        TEXT pickup_point_id FK
        TEXT receiver
        TEXT phone
        TEXT address
        TEXT items_summary
        TEXT cover_image
        INTEGER total_amount
        INTEGER discount_amount
        TEXT status
        TEXT pay_method
        TEXT tracking_no
        TEXT created_at
        TEXT items_json
        TEXT delivery_mode
        TEXT pickup_point_name
        TEXT pickup_address
        TEXT pickup_code
        TEXT pickup_slot
        TEXT verified_at
    }
    shop_order_items {
        INTEGER id PK
        TEXT order_no FK
        TEXT product_id
        TEXT title
        TEXT spec
        TEXT image
        INTEGER unit_price
        INTEGER quantity
    }
    pickup_verifications {
        INTEGER id PK
        TEXT order_no FK
        TEXT pickup_point_id FK
        TEXT pickup_code
        TEXT verifier_note
        TEXT verified_at
    }
    ticket_orders {
        TEXT id PK
        INTEGER user_id FK
        TEXT spot_id
        TEXT spot_name
        TEXT visit_date
        TEXT session_slot
        TEXT ticket_type
        INTEGER count
        TEXT visitor_name
        TEXT phone
        TEXT id_card_masked
        TEXT email
        INTEGER total_price
        TEXT status
        TEXT created_at
    }
    trips {
        TEXT id PK
        INTEGER user_id FK
        TEXT title
        TEXT created_at
        TEXT plan_json
    }
    expenses {
        INTEGER id PK
        INTEGER user_id FK
        TEXT category
        TEXT title
        REAL amount
        TEXT date
    }
    packing_items {
        INTEGER id PK
        INTEGER user_id FK
        TEXT name
        TEXT category
        INTEGER checked
        TEXT related_product_id
    }
    user_notes {
        TEXT id PK
        INTEGER user_id FK
        TEXT title
        TEXT author
        TEXT avatar_tag
        TEXT city
        TEXT spot_id
        TEXT category
        TEXT cover
        TEXT local_uri
        INTEGER likes
        INTEGER comments_count
        TEXT date
        TEXT tags_json
        TEXT content
    }
    note_comments {
        INTEGER id PK
        INTEGER user_id FK
        TEXT note_id
        TEXT author
        TEXT content
        TEXT time
    }
    liked_notes {
        TEXT note_id PK
        INTEGER user_id FK
    }
    footprints {
        TEXT spot_id PK
        INTEGER user_id FK
        TEXT visited_at
    }
    custom_guides {
        TEXT id PK
        TEXT guide_id
        TEXT guide_title
        TEXT category
        TEXT section_title
        TEXT content
    }
    network_cache {
        TEXT cache_key PK
        TEXT payload_json
        TEXT source_url
        INTEGER updated_at
    }
    search_history {
        INTEGER id PK
        TEXT keyword UK
        INTEGER result_count
        TEXT searched_at
    }
    reviews {
        INTEGER id PK
        INTEGER user_id FK
        TEXT target_type
        TEXT target_id
        TEXT order_ref
        TEXT author
        INTEGER rating
        TEXT content
        TEXT tags
        TEXT created_at
    }
    user_coupons {
        TEXT id PK
        INTEGER user_id FK
        TEXT title
        INTEGER threshold
        INTEGER discount
        TEXT expire_date
        TEXT desc
        TEXT status
        TEXT claimed_at
        TEXT used_order_no
        TEXT used_at
    }
    ai_chat_messages {
        INTEGER id PK
        INTEGER user_id FK
        TEXT session_id
        INTEGER is_user
        TEXT mode_tag
        TEXT content
        TEXT traces_json
        TEXT plan_json
        TEXT created_at
    }

    users ||--o{ favorites : "收藏景点 (user_id)"
    users ||--o{ cart : "持有购物车 (user_id)"
    users ||--o{ addresses : "维护地址 (user_id)"
    users ||--o{ shop_orders : "下单购买 (user_id)"
    users ||--o{ ticket_orders : "预约门票 (user_id)"
    users ||--o{ trips : "保存行程 (user_id)"
    users ||--o{ expenses : "记录账单 (user_id)"
    users ||--o{ packing_items : "勾选装备 (user_id)"
    users ||--o{ user_notes : "发布游记 (user_id)"
    users ||--o{ note_comments : "发表评论 (user_id)"
    users ||--o{ liked_notes : "点赞游记 (user_id)"
    users ||--o{ footprints : "点亮足迹 (user_id)"
    users ||--o{ reviews : "撰写评价 (user_id)"
    users ||--o{ user_coupons : "领取卡券 (user_id)"
    users ||--o{ ai_chat_messages : "历史对话 (user_id)"

    pickup_points ||--o{ shop_orders : "预约自提 (pickup_point_id)"
    pickup_points ||--o{ pickup_verifications : "现场核销 (pickup_point_id)"
    shop_orders ||--o{ shop_order_items : "包含商品明细 (order_no)"
    shop_orders ||--o{ pickup_verifications : "生成核销流水 (order_no)"
```

### 2. FastAPI 后端 SQLite（7 张表）

```mermaid
erDiagram
    users {
        INTEGER id PK
        VARCHAR username UK
        VARCHAR phone UK
        VARCHAR nickname
        VARCHAR bio
        VARCHAR password_salt
        VARCHAR password_hash
        VARCHAR role
        DATETIME created_at
    }
    spots {
        VARCHAR id PK
        VARCHAR name
        VARCHAR en_name
        VARCHAR city
        VARCHAR category
        FLOAT rating
        INTEGER price
        VARCHAR days_label
        FLOAT duration_hours
        INTEGER views
        VARCHAR scene
        TEXT gallery_json
        TEXT description
        TEXT tags_json
        FLOAT lat
        FLOAT lng
        INTEGER daily_stock
        INTEGER version
    }
    guide_chunks {
        VARCHAR id PK
        VARCHAR guide_id
        VARCHAR guide_title
        VARCHAR category
        VARCHAR section_title
        TEXT content
        TEXT metadata_json
        TEXT embedding_json
    }
    booking_orders {
        VARCHAR id PK
        VARCHAR spot_id
        VARCHAR spot_name
        VARCHAR visit_date
        VARCHAR session_slot
        VARCHAR ticket_type
        INTEGER count
        VARCHAR visitor_name
        VARCHAR phone
        VARCHAR id_card
        VARCHAR email
        INTEGER total_price
        VARCHAR status
        DATETIME created_at
    }
    chat_turns {
        INTEGER id PK
        VARCHAR session_id
        VARCHAR role
        TEXT content
        TEXT intent_json
        DATETIME created_at
    }
    favorite_spots {
        VARCHAR spot_id PK
        DATETIME created_at
    }
    app_settings {
        VARCHAR key PK
        TEXT value
        DATETIME updated_at
    }

    spots ||--o{ booking_orders : "景点预约 (spot_id 逻辑关联)"
    spots ||--o| favorite_spots : "云端心愿单 (spot_id 逻辑关联)"
```

---

## 三、Android 客户端 SQLite v3 详细数据字典（22 张表）

> 数据库名：`roamcity_app.db` · `DB_VERSION = 3` · 启用 `PRAGMA foreign_keys = ON`。

### 域 1：核心账号、智能行程与旅行工具域（8 张表）

#### 1. `users` — 本地安全认证用户表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 用户自增主键 |
| `phone` | `TEXT` | `UNIQUE NOT NULL` | 手机号（登录账号） |
| `username` | `TEXT` | `UNIQUE` | 用户名（唯一） |
| `nickname` | `TEXT` | `NOT NULL` | 显示昵称 |
| `bio` | `TEXT` | — | 个人简介签名 |
| `password_salt` | `TEXT` | `NOT NULL` | PBKDF2-HMAC-SHA256 随机盐 |
| `password_hash` | `TEXT` | `NOT NULL` | 加密后的口令摘要 |
| `role` | `TEXT` | `DEFAULT 'USER'` | 角色标识 |
| `created_at` | `TEXT` | — | 创建时间 |

#### 2. `trips` — 智能规划已存行程方案表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `TEXT` | `PRIMARY KEY` | 行程方案唯一 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `title` | `TEXT` | — | 行程标题 |
| `created_at` | `TEXT` | — | 保存时间 |
| `plan_json` | `TEXT` | — | 完整分日路线与交通测算 JSON |

#### 3. `ticket_orders` — 景区电子门票预约订单表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `TEXT` | `PRIMARY KEY` | 预约单号 |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 下单用户 |
| `spot_id` | `TEXT` | — | 关联景点 ID |
| `spot_name` | `TEXT` | — | 景点名称快照 |
| `visit_date` | `TEXT` | — | 游览日期（`YYYY-MM-DD`） |
| `session_slot` | `TEXT` | — | 预约场次（如上午场/下午场） |
| `ticket_type` | `TEXT` | — | 票种（成人票/学生票/优待票） |
| `count` | `INTEGER` | — | 购票张数 |
| `visitor_name` | `TEXT` | — | 实名游客姓名 |
| `phone` | `TEXT` | — | 联系电话 |
| `id_card_masked` | `TEXT` | — | 脱敏身份证号 |
| `email` | `TEXT` | — | 电子凭证邮箱 |
| `total_price` | `INTEGER` | — | 实付金额（元） |
| `status` | `TEXT` | — | 状态（`CONFIRMED` / `REFUNDED`） |
| `created_at` | `TEXT` | — | 创建时间 |

#### 4. `ai_chat_messages` — AI 行程助手对话历史表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 消息流水主键 |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `session_id` | `TEXT` | `NOT NULL` | 会话标识 |
| `is_user` | `INTEGER` | `NOT NULL` | `1`=用户提问，`0`=AI 回复 |
| `mode_tag` | `TEXT` | — | 引擎标签（如云端流式/端侧引擎） |
| `content` | `TEXT` | `NOT NULL` | Markdown 正文 |
| `traces_json` | `TEXT` | — | 攻略检索与工具追踪 JSON |
| `plan_json` | `TEXT` | — | 联动生成的结构化路线 JSON |
| `created_at` | `TEXT` | `NOT NULL` | 记录时间戳 |

#### 5. `favorites` — 景点心愿收藏表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `spot_id` | `TEXT` | `PRIMARY KEY` | 景点 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `created_at` | `INTEGER` | — | 收藏毫秒时间戳 |

#### 6. `footprints` — 华夏集章足迹打卡表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `spot_id` | `TEXT` | `PRIMARY KEY` | 打卡景点 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `visited_at` | `TEXT` | — | 打卡日期 |

#### 7. `expenses` — 旅行记账流水表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 账单流水 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `category` | `TEXT` | — | 支出分类（交通/住宿/门票/餐饮/购物） |
| `title` | `TEXT` | — | 消费摘要 |
| `amount` | `REAL` | — | 金额（元） |
| `date` | `TEXT` | — | 消费日期 |

#### 8. `packing_items` — 智能出行装备清单表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 清单项主键 |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `name` | `TEXT` | — | 装备名称 |
| `category` | `TEXT` | — | 分类（证件/高原装备/摄影器材等） |
| `checked` | `INTEGER` | — | 是否已备妥（`0`/`1`） |
| `related_product_id` | `TEXT` | — | 关联文创/户外商品 ID |

---

### 域 2：文创商城、见面自提核销与卡券评价域（8 张表）

#### 9. `pickup_points` — 景区自提驿站 / 见面取货点表（预置 6 大景区驿站）
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `TEXT` | `PRIMARY KEY` | 驿站 ID（如 `pk_gugong`） |
| `name` | `TEXT` | `NOT NULL` | 驿站名称（如故宫神武门文创驿站） |
| `city` | `TEXT` | `NOT NULL` | 所在城市 |
| `spot_id` | `TEXT` | — | 对应景区 ID |
| `address` | `TEXT` | `NOT NULL` | 详细取货定位说明 |
| `business_hours` | `TEXT` | `NOT NULL` | 营业核销时段 |
| `contact_phone` | `TEXT` | — | 驿站值班电话 |

#### 10. `shop_orders` — 文创商城订单主表（快递邮寄 + 见面自提双模式）
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `order_no` | `TEXT` | `PRIMARY KEY` | 商城订单编号 |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 下单用户 |
| `receiver` | `TEXT` | — | 收货/取货人姓名 |
| `phone` | `TEXT` | — | 联系手机号 |
| `address` | `TEXT` | — | 收货地址或驿站地址摘要 |
| `items_summary` | `TEXT` | — | 商品清单概览文本 |
| `cover_image` | `TEXT` | — | 订单首图资源名 |
| `total_amount` | `INTEGER` | — | 订单实付金额 |
| `discount_amount` | `INTEGER` | — | 优惠券减免金额 |
| `status` | `TEXT` | — | 状态（待发货/待收货/待自提/已完成） |
| `pay_method` | `TEXT` | — | 支付方式 |
| `tracking_no` | `TEXT` | — | 快递单号 |
| `created_at` | `TEXT` | — | 下单时间 |
| `items_json` | `TEXT` | — | 商品快照 JSON |
| `delivery_mode` | `TEXT` | `DEFAULT 'EXPRESS'` | 履约方式：`EXPRESS` 快递 / `PICKUP` 见面自提 |
| `pickup_point_id` | `TEXT` | `FK -> pickup_points(id)` | 选定景区自提驿站 ID |
| `pickup_point_name` | `TEXT` | — | 驿站名称快照 |
| `pickup_address` | `TEXT` | — | 驿站地址快照 |
| `pickup_code` | `TEXT` | — | 6 位数字见面取货核验码 |
| `pickup_slot` | `TEXT` | — | 预约取货日期与时段 |
| `verified_at` | `TEXT` | — | 见面扫码/输码核销完成时间 |

#### 11. `shop_order_items` — 文创商城订单商品明细子表（1NF 规范化）
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 明细自增主键 |
| `order_no` | `TEXT` | `NOT NULL`, `FK -> shop_orders(order_no)` | 关联主订单号 |
| `product_id` | `TEXT` | — | 商品 ID |
| `title` | `TEXT` | `NOT NULL` | 商品标题 |
| `spec` | `TEXT` | — | 所选规格 |
| `image` | `TEXT` | — | 商品缩略图 |
| `unit_price` | `INTEGER` | `NOT NULL` | 下单单价 |
| `quantity` | `INTEGER` | `NOT NULL` | 购买数量 |

#### 12. `pickup_verifications` — 见面取货核销审计流水表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 核销流水主键 |
| `order_no` | `TEXT` | `NOT NULL`, `FK -> shop_orders(order_no)` | 关联自提订单 |
| `pickup_point_id` | `TEXT` | `FK -> pickup_points(id)` | 核销驿站 ID |
| `pickup_code` | `TEXT` | `NOT NULL` | 核验通过的 6 位取货码 |
| `verifier_note` | `TEXT` | — | 现场交接/核验备注 |
| `verified_at` | `TEXT` | `NOT NULL` | 核销完成时间戳 |

#### 13. `cart` — 文创商城购物车表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 购物车条目 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `product_id` | `TEXT` | — | 商品 ID |
| `title` | `TEXT` | — | 商品名称 |
| `spec` | `TEXT` | — | 规格 |
| `image` | `TEXT` | — | 配图 |
| `price` | `INTEGER` | — | 单价 |
| `count` | `INTEGER` | — | 数量 |
| `selected` | `INTEGER` | — | 结算勾选标志 |

#### 14. `addresses` — 收货地址簿表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 地址主键 |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 所属用户 |
| `receiver` | `TEXT` | — | 收件人 |
| `phone` | `TEXT` | — | 手机号 |
| `region` | `TEXT` | — | 省市区 |
| `detail` | `TEXT` | — | 详细门牌地址 |
| `tag` | `TEXT` | — | 标签（家/公司/学校） |
| `is_default` | `INTEGER` | — | 默认地址标志 |

#### 15. `user_coupons` — 用户卡券包与满减核销表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `TEXT` | `PRIMARY KEY` | 优惠券 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 持券用户 |
| `title` | `TEXT` | `NOT NULL` | 券名称 |
| `threshold` | `INTEGER` | `NOT NULL` | 满减门槛（元） |
| `discount` | `INTEGER` | `NOT NULL` | 立减金额（元） |
| `expire_date` | `TEXT` | — | 有效期至 |
| `desc` | `TEXT` | — | 使用说明 |
| `status` | `TEXT` | `DEFAULT 'AVAILABLE'` | 状态：`AVAILABLE` / `USED` |
| `claimed_at` | `TEXT` | — | 领取时间 |
| `used_order_no` | `TEXT` | — | 核销关联商城订单号 |
| `used_at` | `TEXT` | — | 核销使用时间 |

#### 16. `reviews` — 景点与商品真实评价晒单表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 评价 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 评价用户 |
| `target_type` | `TEXT` | `NOT NULL` | 评价目标类型：`SPOT`（景点）/ `PRODUCT`（商品） |
| `target_id` | `TEXT` | `NOT NULL` | 目标景点或商品 ID |
| `order_ref` | `TEXT` | — | 来源订单号 |
| `author` | `TEXT` | `NOT NULL` | 评价人昵称 |
| `rating` | `INTEGER` | `NOT NULL` | 星级评分（1~5） |
| `content` | `TEXT` | `NOT NULL` | 真实体验正文 |
| `tags` | `TEXT` | — | 印象短签（逗号分隔） |
| `created_at` | `TEXT` | `NOT NULL` | 发布日期 |

---

### 域 3：旅拍社区、自定义攻略与缓存检索域（6 张表）

#### 17. `user_notes` — 旅拍社区游记表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `TEXT` | `PRIMARY KEY` | 游记 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 作者用户 ID |
| `title` | `TEXT` | — | 游记标题 |
| `author` | `TEXT` | — | 作者显示名 |
| `avatar_tag` | `TEXT` | — | 头像首字 |
| `city` | `TEXT` | — | 打卡城市 |
| `spot_id` | `TEXT` | — | 关联景点 ID |
| `category` | `TEXT` | — | 分类主题 |
| `cover` | `TEXT` | — | 封面图资源名 |
| `local_uri` | `TEXT` | — | 本地相册封面 URI |
| `likes` | `INTEGER` | — | 点赞数 |
| `comments_count` | `INTEGER` | — | 评论数 |
| `date` | `TEXT` | — | 发布日期 |
| `tags_json` | `TEXT` | — | 标签列表 JSON |
| `content` | `TEXT` | — | 游记正文 |

#### 18. `note_comments` — 游记互动评论表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 评论主键 |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 评论用户 |
| `note_id` | `TEXT` | — | 所属游记 ID |
| `author` | `TEXT` | — | 评论人昵称 |
| `content` | `TEXT` | — | 评论文本 |
| `time` | `TEXT` | — | 评论时间 |

#### 19. `liked_notes` — 游记点赞记录表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `note_id` | `TEXT` | `PRIMARY KEY` | 已点赞游记 ID |
| `user_id` | `INTEGER` | `DEFAULT 1`, `FK -> users(id)` | 点赞用户 |

#### 20. `custom_guides` — 自定义离线 RAG 攻略表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `TEXT` | `PRIMARY KEY` | 攻略切片 ID |
| `guide_id` | `TEXT` | — | 攻略文档分组 ID |
| `guide_title` | `TEXT` | — | 攻略标题 |
| `category` | `TEXT` | — | 分类 |
| `section_title` | `TEXT` | — | 小节标题 |
| `content` | `TEXT` | — | 攻略切片正文（供 BM25+Vector 检索） |

#### 21. `network_cache` — 网络接口响应离线缓存表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `cache_key` | `TEXT` | `PRIMARY KEY` | 缓存业务键（如 `spots_all`） |
| `payload_json` | `TEXT` | `NOT NULL` | 远端 JSON 响应快照 |
| `source_url` | `TEXT` | — | 请求来源端点 |
| `updated_at` | `INTEGER` | `NOT NULL` | 缓存更新毫秒时间戳 |

#### 22. `search_history` — 搜索历史记录表
| 字段名 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | 历史记录 ID |
| `keyword` | `TEXT` | `UNIQUE NOT NULL` | 搜索关键词 |
| `result_count` | `INTEGER` | `DEFAULT 0` | 命中景点数量 |
| `searched_at` | `TEXT` | `NOT NULL` | 最近搜索时间 |

---

## 四、FastAPI 后端 SQLite 详细数据字典（7 张表）

> 数据库名：`roamcity.db` · ORM 定义见 `backend/app/db/models.py`。

| 表名 | 说明 | 主键 | 核心字段与设计要点 |
| --- | --- | --- | --- |
| `users` | 云端用户与 JWT 认证表 | `id (PK)` | `username (UK)`, `phone (UK)`, `nickname`, `bio`, `password_salt`, `password_hash`, `role`, `created_at` |
| `spots` | 全量 766 处景点与乐观锁库存表 | `id (PK)` | `name`, `en_name`, `city`, `category`, `rating`, `price`, `duration_hours`, `views`, `scene`, `gallery_json`（每景 3 张专属实景图 JSON 数组）, `lat`, `lng`, `daily_stock`, `version`（并发订票 CAS 防超卖版本号） |
| `guide_chunks` | Hybrid RAG 攻略知识块表 | `id (PK)` | `guide_id`, `guide_title`, `category`, `section_title`, `content`, `metadata_json`, `embedding_json`（59 条攻略 384 维确定性特征向量） |
| `booking_orders` | 门票预约订单表 | `id (PK)` | `spot_id`, `spot_name`, `visit_date`, `session_slot`, `ticket_type`, `count`, `visitor_name`, `phone`, `id_card`, `email`, `total_price`, `status`, `created_at` |
| `chat_turns` | Agent 多轮对话记忆表 | `id (PK)` | `session_id`, `role`, `content`, `intent_json`, `created_at` |
| `favorite_spots` | 云端景点收藏同步表 | `spot_id (PK)` | `spot_id`, `created_at` |
| `app_settings` | 应用与大模型运行配置表 | `key (PK)` | `key`, `value`, `updated_at` |

---

## 五、索引清单汇总

- **Android SQLite v4 索引（11 条）**：
  - `idx_shop_orders_user (user_id, status)` · `idx_shop_order_items_no (order_no)` · `idx_pickup_verifications_no (order_no)`
  - `idx_ticket_orders_spot (spot_id)` · `idx_note_comments_note (note_id)` · `idx_custom_guides_gid (guide_id)`
  - `idx_users_phone (phone)` · `idx_search_history_kw (keyword)` · `idx_reviews_target (target_type, target_id)`
  - `idx_user_coupons_status (user_id, status)` · `idx_ai_chat_user (user_id, id)`
- **FastAPI Backend SQLite 索引（9 条）**：
  - `ix_users_username` · `ix_users_phone` · `ix_spots_city` · `ix_spots_category`
  - `ix_guide_chunks_guide_id` · `ix_guide_chunks_category` · `ix_booking_orders_spot_id`
  - `ix_booking_orders_status` · `ix_chat_turns_session_id`
