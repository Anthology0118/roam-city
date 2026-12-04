# 漫游城市 AI · RoamCity AI

> **跨端 AI 驱动的全栈旅行规划与 3D 地理沙盘系统**：集 **Web 端（React 18 + TypeScript + Three.js）**、**原生 Android 客户端（Java 8 + XML · 27+ 商业级页面 · 5 套 QQ 风格山河主题皮肤）** 与 **FastAPI + SQLAlchemy Async 后端** 于一体，深度融合 **ReAct 多工具流式 Agent**、**Hybrid RAG（BM25 + 384d 向量 RRF）**、**2-opt TSP 确定性路径规划**、**自然地貌 3D 地形沙盘与 3D 客机航线巡演** 以及 **文旅文创电商与电子门票闭环**，覆盖全国 34 省市 **126 处实景地标**。

## 安装包下载与体验账号

| 获取方式 | 下载地址 / 路径 | 说明 |
| :--- | :--- | :--- |
| **GitHub Releases（推荐）** | [v2.0.0 Release 页面](https://github.com/Anthology0118/roam-city/releases/tag/v2.0.0) | 独立发版页面，直接下载 `RoamCityAI-v2.0.0.apk` |
| **仓库直下（解压即用）** | [release/RoamCityAI-v2.0.0.apk](release/RoamCityAI-v2.0.0.apk) | 随源码仓与 ZIP 归档一并分发（`16.30 MB`），无需重新编译 |

- **默认登录账号**：手机号 / 账号 `13800138000`，密码 `123456`（PBKDF2-HMAC-SHA256 加盐校验，亦支持前端直接注册新账号；内置全部 126 处实景与 3D 沙盘，零网络可离线运行）。

## 系统架构

```mermaid
flowchart TB
    subgraph WEB["Web 全栈展示与交互层 (React 18 + TypeScript + Vite)"]
        UI_Agent["AI 行程规划工作台<br/>SSE 真流式 + 模型实时探测"]
        UI_Map["Three.js 3D 中国沙盘<br/>34省矢量无缝浮雕 + 3套主题 + 飞线"]
        UI_Explore["126 处实景景点 / 视觉图集<br/>防抖检索 + 心愿单 + 灯箱"]
        UI_RAG["RAG 攻略消融实验台<br/>BM25 / Vector / RRF 对比 + 在线入库"]
        UI_Book["门票预约与电子凭证<br/>实名核验 + 退票回滚"]
    end

    subgraph ANDROID["原生 Android 客户端 (Java 8 + XML · 2021 & 2026 AS 双兼容)"]
        AN_Theme["5套 QQ 风格山河视觉皮肤<br/>ScenicButtonView + 动态风景底栏与大树徽章"]
        AN_Sec["安全认证与本地加密层<br/>KeyStore AES-256-GCM · PBKDF2 口令 · HS256 JWT · GPS 权限"]
        AN_Algo["全离线本地智能内核<br/>Java 2-opt TSP + 解结动画 + BM25/RRF RAG"]
        AN_Map["离线 WebGL 3D 中国沙盘<br/>自然卫星地貌 + 真实 3D 客机航线巡演"]
        AN_Native["SQLite 16 表 + 硬件闭环<br/>山河雷达HUD · 摇一摇盲盒 · 语音导游 · 集章护照<br/>ListView 搜索历史 · 事务记账 · A4 PDF 路书"]
    end

    subgraph API["后端服务层 (FastAPI + Uvicorn Async)"]
        Router["REST &amp; SSE 路由网关<br/>/api/auth · /api/agent · /api/spots · /api/guides · /api/bookings"]
        Sec["安全与认证层<br/>HS256 JWT 鉴权 · PBKDF2 哈希 · RateLimit · SSRF 防护"]
        Agent["ReAct Planner Agent<br/>多轮记忆 · Query 改写 · 否定词排除 · Guardrail 自检"]
        Tools["6 大确定性工具集<br/>search_spots · hybrid_search_guides · optimize_route_2opt<br/>prepare_booking_draft · manage_favorites · query_bookings"]
        Algo["2-opt TSP 路径规划引擎<br/>WGS-84 Haversine 球面距离 + 起点锚定 + 预算/时长约束"]
        RAG["Hybrid RAG 检索引擎<br/>BM25 词法 + 384d 向量余弦 + RRF 倒数排名融合"]
    end

    subgraph DATA["持久化与外部模型层"]
        DB[("SQLite / SQLAlchemy Async<br/>后端 7 表 + 安卓 16 表（含 users / network_cache 离线缓存回退）")]
        LLM["OpenAI 兼容大模型 API<br/>DeepSeek / Qwen / OpenRouter / 本地 Ollama<br/>（异常自动降级本地引擎）"]
    end

    WEB <-->|"REST JSON / ReadableStream SSE"| Router
    ANDROID <-->|"OkHttp + AuthInterceptor (Bearer JWT) + SQLite network_cache"| Router
    Router --> Sec
    Router --> Agent
    Router --> Algo
    Router --> RAG
    Router --> DB
    Agent <-->|"stream: true Function Calling"| LLM
    Agent --> Tools
    Tools --> Algo
    Tools --> RAG
    Tools --> DB
    Algo --> DB
    RAG --> DB
```

---

## 原生 Android 客户端展示（Java 8 + XML · 实机截图）

Android 端面向线上应用商店标准构建，内置 `126` 张高清 WebP 实景、`5` 份完整离线数据集、`SQLite + LiveData` 持久化及离线 `Three.js` 3D 沙盘引擎，兼容 **2021 Android Studio（AGP 7.1.3 / Gradle 7.4 / compileSdk 32）** 至 **2026 Android Studio**。

### 1. 五大核心主页与 QQ 风格山河皮肤联动（实机截图）

支持 **千里青绿 / 丹霞熔金 / 晴雪苍穹 / 江南烟雨 / 紫禁秋韵** 5 套山河主题皮肤实时热切换：不仅页面头图、主题色与人格雷达跟随变色，**底部导航栏也化身为整幅风景画卷与独立形状的实景小卡片**，搭配居中「大树」实景悬浮徽章。

<table>
  <tr>
    <td align="center" width="25%">
      <img src="images/android-discover.png" width="205" alt="Android 探索首页 — 千里青绿主题" />
      <br /><sub><b>探索首页（千里青绿）</b><br />实景头图 + 皮肤切换 + 风景卡片网</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-mall.png" width="205" alt="Android 文旅严选商城 — 丹霞熔金主题" />
      <br /><sub><b>文旅严选商城（丹霞熔金）</b><br />3 大风景馆 + 购物车/优惠券/物流</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-ai-planner.png" width="205" alt="Android AI 行程规划师" />
      <br /><sub><b>AI 行程规划（语音+RAG+商城联动）</b><br />语音提问 + RAG 溯源 + 一键配齐装备</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-profile.png" width="205" alt="Android 个人中心 — 晴雪苍穹主题" />
      <br /><sub><b>个人中心（晴雪苍穹）</b><br />皮肤工坊 + 2×2 实景服务 + 六维人格雷达</sub>
    </td>
  </tr>
</table>

### 2. 3D 自然地貌沙盘巡演、算法动画与原生创新能力（实机截图）

<table>
  <tr>
    <td align="center" width="25%">
      <img src="images/android-map3d.png" width="205" alt="Android 3D 中国地形与客机航线巡演" />
      <br /><sub><b>3D 自然地貌沙盘 &amp; 客机巡演</b><br />真实海拔地貌 + 3D 客机尾迹云 + 高反预警</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-two-opt-studio.png" width="205" alt="Android 2-opt 算法解结动画演播室" />
      <br /><sub><b>2-opt TSP 解结动画演播室</b><br />逐帧反转交叉边，直观呈现里程削减</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-radar.png" width="205" alt="Android 山河方位雷达 HUD" />
      <br /><sub><b>山河方位雷达 HUD</b><br />方向传感器驱动，8 扇区测向寻峰与震动锁定</sub>
    </td>
    <td align="center" width="25%">
      <img src="images/android-footprint.png" width="205" alt="Android 华夏电子集章护照" />
      <br /><sub><b>华夏电子集章护照</b><br />打卡/门票核销自动加盖朱红篆印 + 海报生成</sub>
    </td>
  </tr>
</table>

### 3. Android 端核心创新特性一览

| 类别 | 模块 / 类名 | 核心能力说明 |
| --- | --- | --- |
| **安全与认证** | `CryptoVault` / `AuthManager` | Android KeyStore AES-256-GCM 加密保管 JWT 与大模型 API Key；登录/注册双模式（PBKDF2-HMAC-SHA256 加盐验证）及 401 失效拦截回跳 |
| **网络与缓存** | `AuthInterceptor` / `ApiClient` | OkHttp 异步 RESTful JSON + SSE 流式客户端，请求自动注入 Bearer Token；景区拉取写入 SQLite `network_cache` 并在断网时自动回退 |
| **持久化与控件** | `RoamDbHelper` / `TripHubActivity` / `SearchActivity` | 16 张 SQLite 数据表与数据库事务保护（覆盖增删改查全闭环）；`SearchActivity` 采用原生 `ListView` + 自定义 `BaseAdapter (ViewHolder)` 联动 `RecyclerView` |
| **视觉与控件** | `ScenicThemeManager` / `ScenicButtonView` | 5 套 QQ 风格山河皮肤热切换（独立底栏背景、卡片圆角与选项卡缩略图）、真图景深按键与按压弹簧反馈 |
| **硬件传感器与定位** | `RadarCompassActivity` / `DiscoverFragment` | 运行时 `ACCESS_FINE_LOCATION` 权限申请与 `LocationManager` 实时 GPS 坐标测向；旋转矢量雷达 HUD 与加速度计「摇一摇奇遇盲盒」 |
| **语音与导览** | `AudioGuideHelper` / `AiPlannerFragment` | 基于原生中文 `TextToSpeech` 的景点倍速离线语音讲解；AI 对话内置系统语音识别输入 |
| **3D 与算法可视化** | `androidMapEntry.ts` / `TwoOptStudioActivity` | 自然卫星地貌材质、3D 组装客机与高空尾迹航线巡演；`Canvas` 逐帧演示 2-opt 解结过程与高铁省时测算 |
| **商业与出行闭环** | `GearRecommender` / `GearBundleSheet` | 自动识别 AI 路线沿途最高海拔（高反区间）与途经城市，从商城精准匹配户外装备/文创一键加购 |
| **护照、PDF 与微件** | `StampSealView` / `TripPdfExporter` / `widget/*` | ZXing 相册二维码解码核销加盖朱红印章；原生 `PdfDocument` 导出 A4 彩色路书；双桌面小组件（每日一景 / 入园凭证） |
| **AI 个性化画像** | `TravelPersonaEngine` / `RadarChartView` | 综合收藏、足迹、记账与社区偏好绘制 6 维人格雷达图，并在探索页提供「猜你喜欢」智能排序 |

---

## Web 端核心页面展示（React 18 + Three.js + FastAPI）

### 1. AI 模型配置、可用性实测与多轮对话工作台
支持任意 OpenAI 兼容端点（DeepSeek / 通义千问 / SiliconFlow / OpenRouter / Ollama），内置 `/models` 自动发现、并发可用性延迟探测与持久化配置。
![AI 模型配置与多轮对话工作台](images/agent-config.png)

### 2. ReAct 6 工具流式编排 + 确定性 2-opt 排线联动
实时展示 Tool Call / Tool Output 调用链路、零幻觉 Markdown 表格行程单、攻略引用 `[1]` 溯源，并与右侧 3D 沙盘实时联动预览景点实景。
![AI 行程规划与 3D 沙盘联动](images/agent-planner.png)

### 3. Three.js 34 省无缝浮雕 3D 中国沙盘 + 2-opt TSP 实验室
基于 `d3-geo` Mercator 投影与 `Three.js` 构建 34 省自适应三角网细分浮雕地形与解析法线，支持 **海拔阶梯 / 五大气候带 / 星夜全息** 三大主题零延迟切换、省份悬浮高亮抬升、碰撞避让地名标注、126 处真实经纬度水晶光柱与 3D 贝塞尔飞线。
![3D 中国沙盘 — 三级阶梯海拔模式](images/china-3d-map-elevation.png)
![3D 中国沙盘 — 五大气候带与景区实景悬浮预览](images/china-3d-map-climate.png)

### 4. 全国 126 处精选实景地标与心愿单检索
覆盖全国 34 个省级行政区的 126 处真实高清实景摄影地标，支持分类筛选、免费景区过滤、防抖搜索、多维度排序及心愿单云端同步。
![全国 126 处精选实景地标](images/scenic-explorer.png)

### 5. Hybrid RAG 攻略检索、消融对比与动态入库
支持实时切换 `Hybrid RRF` / `仅 BM25` / `仅 384d 向量` 三种检索模式并高亮命中词，支持在线导入自定义攻略自动切片向量化入库。
![Hybrid RAG 攻略检索与原文对照](images/rag-guides.png)

### 6. 山河实景视觉图集
精选高清实景大片卡片流，支持按风光主题筛选、点赞互动与键盘方向键（`←` / `→` / `Esc`）全屏灯箱浏览。
![山河实景视觉图集](images/gallery-view.png)

### 7. 数据库事务门票预约（乐观锁防超卖 + 电子核销凭证）
基于版本号 `version` 实现高并发乐观锁库存扣减（单测验证 8 并发不超卖），支持 18 位实名核验脱敏、两步确认退票回滚库存及电子入园二维码凭证。
![数据库事务门票预约与实时订单](images/booking-desk.png)

## 关键技术指标与离线评测

- **AI Agent 评测**（`backend/eval/eval_agent.py`，6 组多轮约束评测集）：零幻觉落地率 **100.0%（6/6）**、总体约束遵循率 **100.0%（6/6）**。
- **Hybrid RAG 消融评测**（`backend/eval/eval_rag.py`，20 条 QA 评测集）：

| 检索模式 | Recall@1 | Recall@3 | Recall@5 | MRR@5 |
| --- | ---: | ---: | ---: | ---: |
| `bm25` | 100.0% | 100.0% | 100.0% | 1.0000 |
| `vector` | 80.0% | 95.0% | 100.0% | 0.8683 |
| `hybrid` (RRF) | 95.0% | 100.0% | 100.0% | 0.9750 |

- **并发与认证安全测试**（`backend/tests/test_api.py`）：8 项核心单测与集成测试全部通过，覆盖 HS256 JWT 注册/登录/鉴权与 401 拦截校验、以及 8 并发抢票乐观锁防超卖验证。

## 快速开始

### 1. 启动后端（FastAPI）

```bash
cd backend
python -m venv .venv
# Windows: .\.venv\Scripts\pip install -r requirements.txt
# Linux/macOS: ./.venv/bin/pip install -r requirements.txt
./.venv/bin/python -m uvicorn app.main:app --reload --port 8000
```

如需默认接入外部大模型，可复制 `backend/.env.example` 为 `backend/.env` 并填写 `LLM_API_KEY`、`LLM_BASE_URL`、`LLM_MODEL`，或在前端「模型配置与可用性检测」面板中直接配置并保存。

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
- 离线即用：默认自带 126 张 WebP、5 份 JSON 种子数据、离线 Three.js 3D 地形包（支持在「设置」开关远端 FastAPI SSE）。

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

## 目录结构

```text
roam-city/
├─ .github/workflows/       # GitHub Actions CI（pytest/评测/Vite构建）与 Tag 自动发版 Release
├─ database/                # 独立 SQLite DDL 建表与初始化脚本（Android 16 表 + Backend 7 表）
├─ release/                 # 预编译签名安装包 RoamCityAI-v2.0.0.apk（解压即装）
├─ backend/                 # FastAPI + SQLAlchemy Async 后端
│  ├─ app/
│  │  ├─ agent/             # 多轮记忆 + Query 改写 + 6 工具流式 ReAct Agent
│  │  ├─ algo/              # Haversine + 2-opt TSP 确定性路径规划
│  │  ├─ api/               # REST & SSE 路由（JWT 认证 / 模型探测 / RAG 入库 / 乐观锁预约 / 心愿单）
│  │  ├─ core/              # Settings 配置 + auth.py (HS256 JWT/PBKDF2) + security.py (SSRF/限流)
│  │  ├─ db/                # SQLAlchemy Async 7 张数据表与 126 景点 / 17 攻略切片种子数据
│  │  └─ rag/               # BM25 + 384d 向量 RRF 混合检索引擎
│  ├─ eval/                 # RAG 消融与 AI Agent 多轮约束评测集
│  └─ tests/                # Pytest 算法、JWT 安全拦截、并发防超卖与多轮 Agent 测试
├─ frontend/                # React 18 + TypeScript + Vite 前端
│  ├─ public/scenes/        # 126 处全国实景地标高清摄影资源
│  └─ src/
│     ├─ api/               # REST 客户端与 ReadableStream SSE 流式解析
│     ├─ components/        # AI 工作台 / 3D 中国沙盘 / 精选景点 / RAG 实验台 / 图集 / 门票预约
│     ├─ androidMapEntry.ts # Android 离线 3D 沙盘 + 真实 3D 客机巡演构建入口
│     └─ utils/             # 34 省无缝浮雕地形网格与解析梯度法线着色引擎
├─ android/                 # 原生 Android 客户端（Java 8 + XML · 27+ 商业级页面）
│  ├─ app/src/main/assets/  # 126 张 WebP 实景 + 5 份 JSON 数据集 + 离线 Three.js 3D 沙盘包
│  └─ app/src/main/java/com/roamcity/ai/
│     ├─ algo/              # 2-opt TSP 与解结历史、BM25+Vector RRF、海拔装备推荐、旅行人格画像
│     ├─ data/              # SQLiteOpenHelper (16表/事务) + LiveData Repository + 全套业务模型
│     ├─ net/               # OkHttp 异步 REST/SSE 客户端 + AuthInterceptor (Bearer JWT + 401拦截)
│     ├─ security/          # CryptoVault (KeyStore AES-256-GCM / PBKDF2) + AuthManager 会话管理
│     ├─ ui/                # 登录注册 / 探索(ListView+RecyclerView) / 商城 / AI规划 / 雷达定位 / 3D沙盘 / 我的
│     ├─ utils/             # 原生 PdfDocument 路书导出 / TTS 语音导览 / ZXing 二维码 / 海报生成
│     ├─ view/              # ScenicButtonView / ScenicThemeStripView / 山河雷达 / 2-opt 画布 / 篆刻印章 / 六维雷达
│     └─ widget/            # 双 Android 桌面小组件（每日华夏一景 / 入园凭证倒计时）
└─ images/                  # Web 端与 Android 端实机展示截图（共 16 张）
```

## 安全与开源协议

- **安全防护**：内置 HTTP 安全响应头（`X-Frame-Options` / `X-Content-Type-Options` / `Referrer-Policy`）、外部 LLM 端点 **SSRF 拦截校验**、关键写接口 **IP 滑动窗口限流**、乐观锁并发防超卖与敏感字段脱敏，详见 [SECURITY.md](SECURITY.md)。
- **开源协议**：本项目基于 [MIT License](LICENSE) 开源，仅限技术学习与合法合规演示使用，禁止用于未授权探测或恶意滥用。
