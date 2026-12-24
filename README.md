# 山河行 · ShanHeXing

> **跨端 AI 驱动的全栈智能旅行规划与 3D 地理沙盘系统**：集 **原生 Android 客户端（Java 8 + XML · 30+ 商业级页面 · 6 套视觉主题皮肤）**、**Web 全栈工作台（React 18 + TypeScript + Three.js）** 与 **FastAPI + SQLAlchemy Async 后端** 于一体，深度融合 **ReAct 多工具流式 Agent 与端侧直连 OpenAI 兼容大模型**、**Hybrid RAG（BM25 + 384d 向量 RRF）**、**2-opt TSP 确定性路径规划**、**自然地貌 3D 地形沙盘与 3D 客机航线巡演**、**景区见面自提 6 位核验码商城闭环** 及 **22 张 Android SQLite v4 + 7 张云端表架构**，全端覆盖全国 34 省市 **766 处精选实景地标**。

---

## 核心升级亮点一览

| 维度 | 核心能力与规格 |
| :--- | :--- |
| **全国 766 景 × 2,298 张一景三图** | 全端（Android + Web + FastAPI）严格同步 **766 处** 全国 34 省市精选景点（自然山水 283 · 人文历史 253 · 古城古镇 153 · 海岛海滨 77），每处景点均配备 **3 张互不重复的专属真实实景图（共 2,298 张）**，支持详情页多图轮播画廊、缩略图快切与全屏沉浸浏览，外加 10 大地理分区（含华中独立分区）快筛、实用出行贴士与周边 6 景 Haversine 自动推荐 |
| **6 套视觉皮肤 + 居中行程徽章** | 保留 **千里青绿 / 丹霞熔金 / 晴雪苍穹 / 江南烟雨 / 紫禁秋韵** 5 套实景风景底栏皮肤，新增第 6 套 **原生极简** 主题（极简纯净白底蓝青点缀），搭配居中独立山河鎏金「行程」悬浮徽章与 8 帧首页精选轮播 |
| **端侧直连 OpenAI 兼容大模型** | 客户端与后端均支持自定义 Base URL / API Key、`GET /models` 在线拉取模型列表、延迟实测、真流式打字输出与随时中止，并由 Android SQLite `ai_chat_messages` 持久化多轮会话 |
| **文创双履约（64 款商品 + 18 城自提）** | 商城扩充至 **64 款文创非遗与极地装备**（博物馆文创 18 · 地方特产 18 · 非遗手作 14 · 户外装备 14），支持限时秒杀倒计时与 **快递邮寄 / 18 城景区见面自提** 双模式：接入北京、武汉、长沙、天津、杭州等 18 座景文创驿站、生成 **6 位数字核验码 + 电子二维码凭证**，并写入 `pickup_verifications` 审计流水 |
| **20 条初始评价 + 8 张满减神券** | 商品、景点与订单完成后均支持星级晒单与印象标签；「领券中心」内置 **8 张专享券** 并支持一键全部领取与结算自动最优抵扣；旅拍社区与百科同步扩充至 **36 篇四类游记**与 **10 大地区板块** |
| **29 张规范化数据表与 ER 模型** | Android 本地 **22 张 SQLite v4 数据表**（含显式 `FOREIGN KEY` 外键约束、11 条索引、18 城驿站与 20 条真实评价种子） + FastAPI 后端 **7 张 SQLite 数据表**（含乐观锁库存与 9 条索引） |

---

## 安装包下载与体验账号

| 获取方式 | 下载地址 / 路径 | 说明 |
| :--- | :--- | :--- |
| **GitHub Releases** | [v3.0.0 Release 页面](https://github.com/Anthology0118/roam-city/releases/tag/v3.0.0) | 独立发版页面，提供最新编译安装包 |
| **仓库直下（解压即用）** | [release/ShanHeXing-v3.0.0.apk](release/ShanHeXing-v3.0.0.apk) | 随源码仓与压缩归档一并分发（`67.61 MiB` / `70.89 MB`），无需重新编译 |
| **项目设计文档** | [docs/山河行项目设计文档.md](docs/山河行项目设计文档.md) | 面向公开阅读的完整架构、搭建流程、模块设计、数据库与优化说明 |

- **默认体验账号**：手机号 / 账号 `13622223333`，密码 `123456`（PBKDF2-HMAC-SHA256 加盐校验，亦支持前端直接注册新账号；全量 **766 处景点数据**、**2,298 张专属实景图**、离线 Three.js 3D 沙盘与 22 张本地 SQLite 表开箱即用，零网络也可完整运行）。

---

## 系统架构

```mermaid
flowchart TB
    subgraph ANDROID["原生 Android 客户端 · 山河行 (Java 8 + XML · SQLite v4 22表)"]
        AN_Theme["6 套主题皮肤与底栏体系<br/>5套风景实景底栏 + 原生极简 + 山河鎏金「行程」徽章"]
        AN_Discover["首页探索与详情闭环<br/>8帧高清精选轮播 · 10大分区 · 8榜TOP50 · 周边6景推荐"]
        AN_LLM["端侧直连 OpenAI 兼容大模型<br/>/models 在线拉取 · 延迟探测 · 流式输出/中止 · ai_chat_messages"]
        AN_Mall["文旅商城与 18 城见面自提闭环<br/>64款好物(4大馆) · 18城驿站 · 8张满减券 · 6位核验码 · 晒单"]
        AN_Map["离线 WebGL 3D 中国沙盘 + 2-opt 实验室<br/>766处真实经纬度(InstancedMesh) · 3D 客机航线巡演 · 雷达HUD · 12档集章护照 · A4 PDF"]
    end

    subgraph WEB["Web 全栈工作台 (React 18 + TypeScript + Vite + Three.js · 7大核心页签)"]
        UI_Agent["AI 行程规划工作台<br/>ReAct 6工具 SSE 真流式 + 模型配置与延迟探测"]
        UI_Map["Three.js 3D 中国沙盘<br/>34省矢量无缝浮雕 + 3套地形主题 + InstancedMesh 766地标与飞线"]
        UI_Explore["766 景精选检索 / 文旅严选商城 / 动态视觉画廊<br/>64款商品自提结算 · 766×3三视角灯箱 · 防抖快搜"]
        UI_RAG["RAG 攻略消融实验台<br/>BM25 / 384d Vector / Hybrid RRF 对比 + 在线切片入库"]
        UI_Book["门票预约与电子凭证<br/>766景模糊定位 + 乐观锁并发防超卖 + 实名核验脱敏"]
    end

    subgraph API["后端服务层 (FastAPI + SQLAlchemy Async)"]
        Router["REST & SSE 路由网关<br/>/api/auth · /api/agent · /api/spots · /api/products · /api/pickup-points · /api/bookings"]
        Sec["安全与认证层<br/>HS256 JWT · PBKDF2 加盐哈希 · RateLimit · SSRF 防护"]
        Agent["ReAct Planner Agent<br/>多轮记忆 · Query 改写 · Guardrail 自检 · 6 大确定性工具"]
        Algo["2-opt TSP 路径规划引擎<br/>WGS-84 Haversine 球面距离 + 起点锚定 + 预算约束"]
        RAG["Hybrid RAG 检索引擎<br/>BM25 词法 + 384d 向量余弦 + RRF 倒数排名融合"]
    end

    subgraph DATA["持久化与外部模型层"]
        DB[("双端持久化数据库（共 29 张表）<br/>Android SQLite v4 (22表) + Backend SQLite (7表)")]
        LLM["OpenAI 兼容大模型 API<br/>DeepSeek / Qwen / SiliconFlow / OpenRouter / Ollama"]
    end

    WEB <-->|"REST JSON / ReadableStream SSE"| Router
    ANDROID <-->|"OkHttp AuthInterceptor + SQLite network_cache 回退"| Router
    ANDROID <-.->|"端侧直连 stream: true / GET /models"| LLM
    Router --> Sec
    Router --> Agent
    Router --> Algo
    Router --> RAG
    Router --> DB
    Agent <-->|"Function Calling"| LLM
```

---

## 数据库架构与 ER 图（22 张 Android 表 + 7 张后端表）

> 完整 Mermaid 源码、字段约束与索引设计见详细文档：[database/DATABASE_SCHEMA_ER.md](database/DATABASE_SCHEMA_ER.md)
> 可执行建表脚本：[Android SQLite v3 脚本（22 表）](database/roamcity_android_sqlite.sql) ｜ [Backend SQLite 脚本（7 表）](database/roamcity_backend_sqlite.sql)

### 1. 全平台实体关系图（ER Diagram）

![山河行全平台数据库实体关系图](images/database-er-diagram.png)

### 2. 全量 29 张数据表结构总览

![山河行全量数据表结构总览](images/database-tables-overview.png)

---

## 原生 Android 客户端展示（实机截图与核心模块）

Android 端面向线上应用商店标准构建，内置 **766 处景点元数据**、**2,298 张一景三视角专属 WebP 实景图与 8 张 960×540 精选轮播大图**、离线 `Three.js` 3D 沙盘引擎及 `SQLite v3 (22表) + LiveData` 持久化，兼容 **2021 Android Studio（AGP 7.1.3 / Gradle 7.4 / compileSdk 32）** 至 **2026 Android Studio**。

### 1. 核心主页与视觉主题体系（实机截图）

<table>
  <tr>
    <td align="center" width="25%">
      <img src="images/android-discover.png" width="205" alt="Android 探索首页 — 千里青绿主题" />
      <br /><sub><b>探索首页</b><br />6帧精选轮播 + 10大地理分区 + 766景卡片</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-mall.png" width="205" alt="Android 文旅严选商城 — 丹霞熔金主题" />
      <br /><sub><b>文旅严选商城</b><br />领券中心 + 快递/见面自提 + 6位核验码</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-ai-planner.png" width="205" alt="Android AI 行程规划师" />
      <br /><sub><b>AI 行程规划</b><br />端侧大模型流式生成 + RAG 溯源 + 装备联动</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-profile.png" width="205" alt="Android 个人中心 — 晴雪苍穹主题" />
      <br /><sub><b>个人中心（6套皮肤工坊）</b><br />5套实景风景底栏 + 原生极简 + 卡券包 + 雷达</sub>
    </td>
  </tr>
</table>

### 2. 3D 自然地貌沙盘巡演、算法动画与原生创新能力（实机截图）

<table>
  <tr>
    <td align="center" width="25%">
      <img src="images/android-map3d.png" width="205" alt="Android 3D 中国地形与客机航线巡演" />
      <br /><sub><b>3D 自然地貌沙盘 &amp; 客机巡演</b><br />766处真经纬度 + InstancedMesh + 3D 客机尾迹 + 高反预警</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-two-opt-studio.png" width="205" alt="Android 智能排线解结动画演播室" />
      <br /><sub><b>智能排线解结演播室</b><br />逐帧反转交叉边，直观呈现里程削减</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-radar.png" width="205" alt="Android 山河方位雷达 HUD" />
      <br /><sub><b>山河方位雷达 HUD</b><br />方向传感器驱动，8 扇区测向寻峰与震动锁定</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-footprint.png" width="205" alt="Android 华夏电子集章护照" />
      <br /><sub><b>华夏电子集章护照</b><br />打卡/门票核销自动加盖朱红篆印 + 海报导出</sub>
    </td>
  </tr>
</table>

### 3. Android 端核心模块一览

| 类别 | 核心类 / 布局 | 核心能力说明 |
| --- | --- | --- |
| **安全与配置** | `CryptoVault` / `AuthManager` / `SettingsActivity` | Android KeyStore AES-256-GCM 加密保管 JWT 与大模型 Key；PBKDF2-HMAC-SHA256 口令哈希；设置页支持 Base URL / Key 配置、`/models` 列表拉取与延迟测试 |
| **端侧 AI 对话** | `ApiClient` / `AiPlannerFragment` | 支持直连 OpenAI 兼容 SSE 流式响应、50ms 刷新节流与主动取消（Stop）、语音提问及 `ai_chat_messages` 多轮持久化 |
| **主题与交互** | `ScenicThemeManager` / `ScenicThemeStripView` / `MainActivity` | 5 套实景底栏皮肤 + 第 6 套「原生极简」主题实时热切换；居中「行程」鎏金徽章；返回键先回探索再双击退出防误触 |
| **电商自提闭环** | `MallFragment` / `CheckoutActivity` / `ShopOrdersActivity` | 覆盖 **64 款好物**（2×2 四大主题馆 + 限时秒杀倒计时 + 购物角标）、8 张一键领取满减神券、**18 城景区见面自提驿站**与快递双模式、6 位核验码 + 二维码交接弹窗与 `pickup_verifications` 审计 |
| **持久化与探索** | `RoamDbHelper (DB_VERSION=4)` / `SpotPickerDialog` / `RankListActivity` | 22 张表（18 驿站 / 20 初始评价）与显式外键约束；内置全站可搜索 `SpotPickerDialog` 适配 766 景选择，社区 **36 篇游记**、**10 大地区百科**与 **8 榜 TOP 50** 全面联调，`SearchActivity` 保留原生 `ListView + BaseAdapter` |
| **传感器与 3D 沙盘** | `RadarCompassActivity` / `Map3DActivity` / `TripPdfExporter` | 旋转矢量 HUD 雷达、摇一摇奇遇盲盒、离线 Three.js 766 景（InstancedMesh 批量渲染）地形与 3D 客机巡演、中文 TTS 语音讲解、`PdfDocument` A4 路书与双桌面微件 |

---

## Web 端核心页面展示（React 18 + Three.js + FastAPI）

### 1. AI 模型配置、可用性实测与多轮对话工作台
支持任意 OpenAI 兼容端点（DeepSeek / 通义千问 / SiliconFlow / OpenRouter / Ollama），内置 `/models` 自动发现、并发可用性延迟探测与持久化配置。
![AI 模型配置与多轮对话工作台](images/agent-config.png)

### 2. ReAct 6 工具流式编排 + 确定性 2-opt 排线联动
实时展示 Tool Call / Tool Output 调用链路、零幻觉 Markdown 表格行程单、攻略引用 `[1]` 溯源，并与右侧 3D 沙盘实时联动预览景点实景。
![AI 行程规划与 3D 沙盘联动](images/agent-planner.png)

### 3. Three.js 34 省无缝浮雕 3D 中国沙盘 + 2-opt TSP 实验室
基于 `d3-geo` Mercator 投影与 `Three.js` 构建 34 省自适应三角网细分浮雕地形与解析法线，支持 **海拔阶梯 / 五大气候带 / 星夜全息** 三大主题零延迟切换、内置 `THREE.InstancedMesh` 批量渲染、关键字快速筛选 **766 处** 地标、省份悬浮高亮抬升、碰撞避让地名标注与 3D 贝塞尔飞线。
![3D 中国沙盘 — 三级阶梯海拔模式](images/china-3d-map-elevation.png)
![3D 中国沙盘 — 五大气候带与景区实景悬浮预览](images/china-3d-map-climate.png)

### 4. 全国 766 处精选实景地标与多图画廊检索
覆盖全国 34 个省级行政区的 766 处真实高清实景摄影地标，支持分页增量加载、分类筛选、免费景区过滤、防抖搜索、多维度排序及心愿单云端同步；景点详情弹窗内置 **3 视角实景轮播、左右按钮/方向键切换与缩略图快切**。
![全国 766 处精选实景地标](images/scenic-explorer.png)

### 5. Hybrid RAG 攻略检索、消融对比与动态入库
支持实时切换 `Hybrid RRF` / `仅 BM25` / `仅 384d 向量` 三种检索模式并高亮命中词，支持在线导入自定义攻略自动切片向量化入库。
![Hybrid RAG 攻略检索与原文对照](images/rag-guides.png)

### 6. 山河文旅严选商城、766 景动态视觉图集与模糊搜景预约
Web 工作台全新拓展至 **7 大导航页签**：新增「文旅严选商城」（直连 `/api/products` 64 款商品与 `/api/pickup-points` 18 城自提驿站、含限时倒计时与 6 位核验码结算），视觉图集同步扩充为直连 766 景 × 3 视角的动态画廊与全屏灯箱，门票预约新增 766 景实时模糊快搜与所选景区详情预览。
![山河实景视觉图集](images/gallery-view.png)
![数据库事务门票预约与实时订单](images/booking-desk.png)

---

## 关键技术指标与离线评测

- **AI Agent 评测**（`backend/eval/eval_agent.py`，6 组多轮约束评测集）：零幻觉落地率 **100.0%（6/6）**、总体约束遵循率 **100.0%（6/6）**。
- **Hybrid RAG 消融评测**（`backend/eval/eval_rag.py`，59 份城市与专题攻略切片 / 20 条 QA 评测集）：

| 检索模式 | Recall@1 | Recall@3 | Recall@5 | MRR@5 |
| --- | ---: | ---: | ---: | ---: |
| `bm25` | 100.0% | 100.0% | 100.0% | 1.0000 |
| `vector` | 75.0% | 90.0% | 90.0% | 0.8083 |
| `hybrid` (RRF) | 90.0% | 100.0% | 100.0% | 0.9417 |

- **并发与全端接口测试**（`backend/tests/test_api.py`）：**9 项**核心单测与集成测试全部通过，覆盖 HS256 JWT 注册/登录/鉴权与 401 拦截校验、8 并发抢票乐观锁防超卖验证，以及 64 款文旅商品与 18 城自提驿站接口实测。

---

## 快速开始

### 1. 启动后端（FastAPI）

```bash
cd backend
python -m venv .venv
# Windows: .\.venv\Scripts\pip install -r requirements.txt
# Linux/macOS: ./.venv/bin/pip install -r requirements.txt
./.venv/bin/python -m uvicorn app.main:app --reload --port 8000
```

如需在后端默认接入外部大模型，可复制 `backend/.env.example` 为 `backend/.env` 并填写 `LLM_API_KEY`、`LLM_BASE_URL`、`LLM_MODEL`，或在 Web/Android 设置面板中直接配置并保存。

### 2. 启动 Web 前端（React + TypeScript + Vite）

```bash
cd frontend
npm install
npm run dev
```

浏览器访问 `http://localhost:5173`（Vite 已配置 `/api` 代理转发至 `http://127.0.0.1:8000`）。

### 3. 运行原生 Android 客户端（2021 & 2026 Android Studio 双兼容）

使用 **Android Studio**（支持 **2021.1+ Arctic Fox / Bumblebee** 至 **2026** 新版）打开 `android/` 目录：
- 构建基线：`AGP 7.1.3` + `Gradle 7.4` + `compileSdk 32` + `minSdk 24` + `Java 8 + XML + ViewBinding`
- 离线即用：默认自带 766 处景点数据、2,298 张专属 WebP 实景图、8 张精选轮播大图与离线 Three.js 3D 地形包（支持在「设置」开关端侧直连大模型或切换远端后端）。

### 4. 测试与评测

```bash
# 后端单元测试与并发防超卖测试
cd backend && ./.venv/bin/python -m pytest -v

# RAG 离线消融评测
cd backend && PYTHONPATH=. ./.venv/bin/python -m eval.eval_rag

# AI Agent 多轮约束与零幻觉评测
cd backend && PYTHONPATH=. ./.venv/bin/python -m eval.eval_agent

# 前端 TypeScript 类型检查与生产构建
cd frontend && npm run build
```

---

## 目录结构

```text
roam-city/
├─ .github/workflows/       # GitHub Actions CI（pytest/评测/Vite构建）与 Tag 自动发版 Release
├─ database/                # 数据库文档与 DDL（DATABASE_SCHEMA_ER.md · Android 22表 · Backend 7表）
├─ docs/                    # 面向公开阅读的项目完整设计文档（山河行项目设计文档.md）
├─ release/                 # 预编译签名安装包 ShanHeXing-v3.0.0.apk（解压即装）
├─ backend/                 # FastAPI + SQLAlchemy Async 后端
│  ├─ app/
│  │  ├─ agent/             # 多轮记忆 + Query 改写 + 6 工具流式 ReAct Agent
│  │  ├─ algo/              # Haversine + 2-opt TSP 确定性路径规划
│  │  ├─ api/               # REST & SSE 路由（JWT 认证 / 模型探测 / RAG 入库 / 乐观锁预约 / 心愿单）
│  │  ├─ core/              # Settings 配置 + auth.py (HS256 JWT/PBKDF2) + security.py (SSRF/限流)
│  │  ├─ db/                # SQLAlchemy Async 7 张数据表与 766 景点 / 59 攻略切片种子数据
│  │  └─ rag/               # BM25 + 384d 向量 RRF 混合检索引擎
│  ├─ eval/                 # RAG 消融与 AI Agent 多轮约束评测集
│  └─ tests/                # Pytest 算法、JWT 安全拦截、并发防超卖与多轮 Agent 测试
├─ frontend/                # React 18 + TypeScript + Vite 前端
│  ├─ public/scenes/        # 2,298 张高清实景地标摄影资源（766 处景点 × 3 视角零复用）
│  └─ src/
│     ├─ api/               # REST 客户端与 ReadableStream SSE 流式解析
│     ├─ components/        # AI 工作台 / 3D 中国沙盘 / 766 景弹窗 / 文旅商城 / RAG / 766×3图集 / 模糊搜景预约
│     ├─ androidMapEntry.ts # Android 离线 3D 沙盘 + 真实 3D 客机巡演构建入口
│     └─ utils/             # 34 省无缝浮雕地形网格与解析梯度法线着色引擎
├─ android/                 # 原生 Android 客户端（Java 8 + XML · 山河行）
│  ├─ app/src/main/assets/  # 2,298 张 WebP 实景 + 8 帧轮播 + 766 景/64 商品/36 游记/10 大区/59 攻略 JSON + 3D 沙盘包
│  └─ app/src/main/java/com/roamcity/ai/
│     ├─ algo/              # 2-opt TSP 与解结历史、BM25+Vector RRF、海拔装备推荐、旅行人格画像
│     ├─ data/              # RoamDbHelper (SQLite v4 22表/18驿站/20评价) + LiveData Repository + 全套业务模型
│     ├─ net/               # OkHttp 直连 OpenAI 兼容 SSE 流式/模型探测 + 后端 API 客户端 + 401 拦截
│     ├─ security/          # CryptoVault (KeyStore AES-256-GCM / PBKDF2) + AuthManager 会话管理
│     ├─ ui/                # 探索(8帧轮播/8榜TOP50)/商城(64商品/4馆/8券/18城自提)/AI规划/雷达/3D沙盘/我的(6皮肤)
│     ├─ utils/             # SpotPickerDialog 766景快搜 / PdfDocument 路书 / TTS 语音导览 / 二维码核销 / 12档集章海报
│     ├─ view/              # ScenicButtonView / ScenicThemeStripView / 山河雷达 / 2-opt 画布 / 篆刻印章 / 六维雷达
│     └─ widget/            # 双 Android 桌面小组件（每日华夏一景 / 入园凭证倒计时）
└─ images/                  # 实机展示截图（16 张）+ 数据库 ER 图与表结构总览图（2 张），共 18 张
```

---

## 安全与开源协议

- **安全防护**：内置 HTTP 安全响应头（`X-Frame-Options` / `X-Content-Type-Options` / `Referrer-Policy`）、外部 LLM 端点 **SSRF 拦截校验**、关键写接口 **IP 滑动窗口限流**、乐观锁并发防超卖与敏感字段脱敏，详见 [SECURITY.md](SECURITY.md)。
- **开源协议**：本项目基于 [MIT License](LICENSE) 开源，仅限技术学习与合法合规演示使用，禁止用于未授权探测或恶意滥用。
