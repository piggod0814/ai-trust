# STORY.md — 开题报告叙事逻辑

## ① 意图对齐

- **目标受众**：人工智能学院开题答辩评审老师（导师杨伟 + 答辩组）。
- **核心目标**：让老师相信"AI 生成内容真假难辨、缺乏可信标识"是真问题，且"用区块链做内容可信标识"是可行、有据、可落地的方案。听完记住三件事：① 问题真实且紧迫；② 方案逻辑自洽（指纹上链存证）；③ 我有能力做完（技术栈已跑通）。
- **PPT 长度**：11 页（封面 + 目录 + 4 章内容 + 结尾）。Hero 页 3 页（封面、背景、结尾），占比约 27%。
- **视觉调性**：学术严谨 / 蓝白克制 / 证据驱动 / 结构清晰。
- **内容边界**：必讲——背景痛点、需求分析、技术方案、功能模块、难点对策、进度。不讲——具体代码实现细节、部署运维、商业变现。禁碰——虚假数据、未证实的夸大结论、与项目无关的区块链科普。

## ② 页面布局骨架

**章节划分（4 章）：**
- 第 01 章「选题背景与意义」：第 3、4、5 页
- 第 02 章「需求分析」：第 6 页
- 第 03 章「技术方案」：第 7、8、9 页
- 第 04 章「难点与进度」：第 10 页

**目录 ↔ 章节扉页契约：**
- 目录声明 4 章 → 需 4 个 section 扉页。但精简版 11 页里，为避免扉页占太多页，改用「章节标题条 + 连续内容页」的方式，目录 4 章对应 4 组内容页（每章第一页顶部有章节标题条标注）。**本 PPT 不设独立章节扉页**，目录条目与内容页章节标题条一一对应。

**页面清单（11 页）：**

| 页 | 标题 | type | role | rhythm | layout |
|---|---|---|---|---|---|
| 1 | 封面 | cover | hero | peak | 全屏视觉+大标题 |
| 2 | 目录 | catalog | supporting | valley | 左标题+右内容 |
| 3 | 选题背景：AI 生成内容真假难辨 | content | supporting | peak | 左大图+右侧文字 |
| 4 | 问题痛点：可信标识缺失 | content | supporting | valley | 非对称双栏 |
| 5 | 研究意义与目标 | content | supporting | transition | 巨型数字+洞察 |
| 6 | 需求分析 | content | supporting | valley | 左标题+右内容 |
| 7 | 技术方案：总体架构 | content | supporting | peak | 上大图+下方卡片 |
| 8 | 核心技术：指纹 + 存证 | content | supporting | valley | 非对称双栏 |
| 9 | 系统功能模块 | content | supporting | valley | 左标题+右内容 |
| 10 | 技术难点与对策 | content | supporting | transition | 非对称双栏 |
| 11 | 进度安排 + 结束 | ending | hero | peak | 全屏视觉+大标题 |

**Hero 页定位**：第 1（封面）、第 11（结尾）默认 Hero；中段第 5 页「研究意义」作视觉高潮 Hero。共 3 个 Hero，占比 27%，符合 20-30%。

**rhythm 曲线**：peak(1) → valley(2) → peak(3) → valley(4) → transition(5) → valley(6) → peak(7) → valley(8) → valley(9) → transition(10) → peak(11)。无连续 ≥3 页 valley。

**非对称版式预算**：非对称页 = 3、4、5、6、7、8、9、10 共 8 页，占比 73%（≥40% ✅）。对称页 = 1、2、11 共 3 页（>2 页，但其中 1、11 是 cover/ending 的 Hero，2 是目录，属仪式段，允许）。

**对称版式预算**：目录(2) 用对称；封面(1)、结尾(11) 是全屏 Hero 非卡片。实际"卡片类对称"仅目录 1 页，合规。

## ③ 页面大纲

### 第 1 页 — 封面
- title: 基于区块链的 AI 生成内容可信标识系统
- type: cover / role: hero / rhythm: peak / layout: 全屏视觉+大标题
- visual: L1 深蓝学术底 + 抽象区块链/指纹 SVG（背景氛围）
- visual_role: atmosphere
- density: 字数约 60 / 图 0 张 / 留白约 35%
- anti_pattern: 禁党政红金、禁人物大头照、禁烟花金装饰
- description: 中文主标 + 英文副标 + 汇报人/队友/导师/学院/日期。

### 第 2 页 — 目录
- title: 目录
- type: catalog / role: supporting / rhythm: valley / layout: 左标题+右内容
- visual: L3 章节编号
- visual_role: evidence
- density: 字数约 60 / 图 0 张 / 留白约 25%
- anti_pattern: 禁圆球编号、禁英文比中文抢眼
- description: 4 个章节条目：01 选题背景与意义 / 02 需求分析 / 03 技术方案 / 04 难点与进度。

### 第 3 页 — 选题背景（Hero 感，含真实数据）
- title: 选题背景：AI 生成内容真假难辨
- type: content / role: supporting / rhythm: peak / layout: 左大图+右侧文字
- visual: L1 原图 vs AI 图对比（留占位框，用户自放图）
- visual_role: anchor
- density: 字数约 180 / 图 1 张 / 留白约 25%
- anti_pattern: 禁 50:50 等分双栏；禁把对比图缩小成 200×70
- description: 数据 + 判断：人类区分 AI 图与真图的准确率约 48.2%（PNAS 2022）、68% 消费者难区分（MIT/Adobe 2024）——人类肉眼已无法可靠识别 AI 生成内容，亟需技术手段。

### 第 4 页 — 问题痛点
- title: 问题痛点：缺乏可信的内容标识
- type: content / role: supporting / rhythm: valley / layout: 非对称双栏
- visual: L2 痛点示意图（SVG）
- visual_role: evidence
- density: 字数约 200 / 图 1 张 / 留白约 20%
- anti_pattern: 禁等宽卡片横排；禁上下等分
- description: 三大痛点：① 内容可篡改、无防伪；② 中心化标识不透明、可被单方修改；③ 缺乏可验证的生成溯源。

### 第 5 页 — 研究意义与目标（Hero）
- title: 研究意义与目标
- type: content / role: hero / rhythm: transition / layout: 巨型数字+洞察
- visual: 大数字（如 48.2% / 17000%）
- visual_role: anchor
- density: 字数约 120 / 图 0 张 / 留白约 30%
- anti_pattern: 禁 N 卡片横排；禁把数字塞角落
- description: 目标：构建一套"AI 内容生成即上链存证、查询可验真"的可信标识系统，让每段 AI 内容都有可追溯、不可篡改的数字凭证。

### 第 6 页 — 需求分析
- title: 需求分析
- type: content / role: supporting / rhythm: valley / layout: 左标题+右内容
- visual: L3 图标
- visual_role: evidence
- density: 字数约 220 / 图 0 张 / 留白约 20%
- anti_pattern: 禁等宽四卡；禁单栏线性列表
- description: 功能需求：内容指纹提取、上链存证、链上查证、存在性判断、生成溯源。非功能需求：指纹鲁棒性、存证不可篡改、查询高效、系统可扩展。

### 第 7 页 — 技术方案总体架构（Hero 感）
- title: 技术方案：系统总体架构
- type: content / role: supporting / rhythm: peak / layout: 上大图+下方卡片
- visual: L1 架构图（SVG，占上 55%）
- visual_role: anchor
- density: 字数约 150 / 图 1 张 / 留白约 20%
- anti_pattern: 禁 N 卡片横排；禁单栏线性列表
- description: 分层架构：前端 Vue3 → 后端 SpringBoot → FISCO BCOS 链（Solidity 合约）+ 指纹服务。数据流：内容 → 指纹 → 存证上链 → 查证。

### 第 8 页 — 核心技术
- title: 核心技术：内容指纹 + 区块链存证
- type: content / role: supporting / rhythm: valley / layout: 非对称双栏
- visual: L2 指纹/存证流程（SVG）
- visual_role: evidence
- density: 字数约 200 / 图 1 张 / 留白约 20%
- anti_pattern: 禁 50:50 等分；禁上下分栏
- description: 指纹（simhash/CLIP 64 位）+ 智能合约存证（mapping 登记表）+ FISCO BCOS（PBFT 共识、国密/非国密）。指纹串作为键，元数据作为值，上链不可篡改。

### 第 9 页 — 系统功能模块
- title: 系统功能模块
- type: content / role: supporting / rhythm: valley / layout: 左标题+右内容
- visual: L3 模块图标
- visual_role: evidence
- density: 字数约 200 / 图 0 张 / 留白约 20%
- anti_pattern: 禁等宽卡片横排
- description: 内容上传 → 指纹提取 → 上链存证 → 链上查证 → 结果展示。五大模块，形成完整闭环。

### 第 10 页 — 技术难点与对策
- title: 技术难点与对策
- type: content / role: supporting / rhythm: transition / layout: 非对称双栏
- visual: L2 难点对策对照（SVG）
- visual_role: evidence
- density: 字数约 220 / 图 1 张 / 留白约 20%
- anti_pattern: 禁等宽卡片横排；禁上下等分
- description: 难点：指纹鲁棒性（对抗篡改）、链上存证性能、前后端+链联调、证书/版本兼容。对策：感知哈希抗轻微修改、元数据精简上链、分层解耦、版本对齐。

### 第 11 页 — 进度安排 + 结束
- title: 进度安排与感谢
- type: ending / role: hero / rhythm: peak / layout: 全屏视觉+大标题
- visual: L1 深蓝底 + 进度时间轴（SVG）
- visual_role: atmosphere
- density: 字数约 80 / 图 1 张 / 留白约 30%
- anti_pattern: 禁烟花金装饰、禁堆砌
- description: 进度时间轴（已完成/进行中/待完成）+ 致谢语"恳请各位老师批评指正"。
