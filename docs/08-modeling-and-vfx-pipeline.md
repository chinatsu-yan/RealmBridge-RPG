# 08 · 全品类建模、武器装备与战斗特效生产方案

> 本文档综合确立本项目在 **Minecraft `26.1.2` + NeoForge `26.1.2`（Java 25）· 100% 原生渲染零外部骨骼/特效库** 约束下的全链路美术与建模生产方案，覆盖**工具链选型、怪物/Boss/NPC、武器/副手/防具/法宝/UI、动作战斗特效/地面预警/粒子与光影兼容**。  
> 配套规范：Boss 1 打样细则与参数化脚本见 [07-monster-modeling-spec.md](07-monster-modeling-spec.md) 与 `tools/modeling/`。  
> 当前状态：**V1 生产管线方案已定稿**。

---

## 1. 工具链全景选型与本机环境对照

### 1.1 推荐工具链与职责边界

| 工具 | 定位与职责 | 核心产出物 | 费用 / 备选 | 本机当前状态 |
| :--- | :--- | :--- | :--- | :--- |
| **Blockbench**（**必装核心**） | ① 怪物 / Boss / 机关 / 3D 盔甲外扩层建模与关键帧动画（`modded_entity`）；② 武器 / 副手 / 法宝 / 飞剑 3D 建模与 Display 姿态调校（`Java Block/Item`） | `.bbmodel`、`models/item/*.json`、Java `LayerDefinition` | 免费开源（安装支持 MC 1.21.11+ 多轴旋转的新版） | 未检测到（**优先安装**） |
| **Aseprite**（像素主力） | 32×32 物品/技能/宝石图标、双层实体贴图（漫反射 + 自发光对齐）、64×32 / 128×64 盔甲贴图、HUD/Nine-Slice 切图、6~12 帧粒子序列帧 | `.aseprite`、`.png`、`.png.mcmeta` | 付费主力；免费开源平替 **Pixelorama** / **LibreSprite** | 未检测到（建议选装其一） |
| **Adobe Photoshop 2025** / **Krita** | 法阵/八卦对称纹样（128×128）、刀光条带（256×64）、NPC 对话立绘/头像、高分图转像素前期整理与调色板控制 | `.psd` / `.kra`、`.png` | PS 2025 本机已装；**Krita** 免费开源（极坐标/多轴镜像笔刷画法阵极高效） | **PS 2025 已安装**（`D:\software\Adobe\PS`） |
| **`tools/modeling/`**（仓库既有 Python 管线） | 白模参数化起稿、整数 Box-UV 自动打包、基础程序化材质、批量同构换色（宝石/元素法阵）、多视角离线质检图、一键导出 `.bbmodel` / Java / 动画 JSON | `.bbmodel`、`.png`、Java 模型/动画、质检图 | 仓库自有（Python + Pillow） | **已就绪**（`tools/modeling/`） |
| **ComfyUI**（本地 + **Colab GPU**） | 概念正交三视图定型、技能图标构图草稿、NPC 立绘底稿、风格化贴图重绘底图（严禁直出塞包，须锁色板精修） | 正交三视图、概念草图、重绘底图 | 本地免费 + **Colab GPU 加速**（支持 Flux / SDXL 高清生成） | **本地已装**（`E:\ComfyUI`）；**`colab` CLI 已登录就绪** |
| **Colab GPU 云端管线**（**`colab` CLI 已就绪**） | ① **概念三视图**（Flux / SDXL / ComfyUI）；② **AI 3D 雕刻参照 + 无头 Blender 烘焙**（Hunyuan3D-2 / TRELLIS 出 3D 比例参照，无头 Blender Cycles 烘焙干净 AO/大面光影转无噪点 32px 像素贴图）；③ **GPU 批量渲染特效序列帧与电影级转盘验模** | 正交三视图、`.glb` 参照网格、AO 烘焙贴图、序列帧、验模转盘 | 通过本机已登录的 **`colab` CLI**（`google-colab-cli`）直接开/控/停 A100/L4/T4 会话，零额外面板依赖 | **已登录可用**（`colab.exe`，余额 `996.15` CU） |
| **Blender**（本地可选 + **Colab 无头主力**） | ① **实体/怪物走顶级精修体素（不导三角网格入游戏）**，但用 **Colab 无头 Blender** 做 AO/棱边光影烘焙、电影级验模渲染与特效序列帧渲染；② 仅 ≤10% 圆弧法宝（丹炉/聚灵葫/阴阳镜/龙心宝珠）可导出三角化低模 `.obj` | AO/光影烘焙图、特效序列帧、验模图、少量低模 `.obj` | 免费开源（Colab 云端免本地配置） | 云端无头一键运行；本地按需安装 |

### 1.2 Blender `.obj` 融入方块风的 5 条硬红线
1. **面数预算**：单件法宝/武器 `150 ~ 400` 三角面内，圆柱/圆环用 `8 ~ 12` 边硬折面，拒绝高模细分。
2. **禁止写实 PBR**：全 Flat Shading（硬边）+ 手绘 Nearest 像素贴图，严禁平滑法线与写实高光烘焙。
3. **像素密度对齐**：表面 Texel Density 对齐体素武器（`16 ~ 32 px/格`）。
4. **导出铁律**：导出必勾 **Triangulate Faces**、保留 UV 与同名 `.mtl`，模型 JSON 中配置 `"flip_v": true`。
5. **占比上限**：V1 阶段 **90%+ 武器/副手走 Blockbench 体素 JSON**，OBJ 仅作圆弧法宝点缀（`≤10%`）。

---

## 2. MC `26.1.2` / NeoForge `26.1.2` 原生渲染 API 基线（必守避坑）

MC `1.21.4 ~ 26.1.2` 相比 1.20/1.21.1 有多项破坏性重构，建模与渲染代码统一以此为准：

1. **命名与去混淆**：`ResourceLocation` 已正式更名为 **`net.minecraft.resources.Identifier`**；MC 26.1 无混淆，直接使用 Mojang 官方类名。
2. **双阶段提取 + 延迟提交（Deferred Submission）**：
   - 实体/外饰层不再直接操作 `MultiBufferSource`：改为 `extractRenderState` → `submit(..., SubmitNodeCollector, ...)`；玩家渲染器统一为 **`AvatarRenderer` / `AvatarRenderState`**（经 `RegisterRenderStateModifiersEvent` + `ContextKey` 注入自定义外饰态）。
   - 世界级特效（预警/刀光/残影/飘字/光柱）：在 `ExtractLevelRenderStateEvent` 写入快照至 `LevelRenderState`，在 `RenderLevelStageEvent` 子类（`AfterTranslucentBlocks` / `AfterEntities` / `AfterParticles`）读取并批量提交。
3. **管线与 `RenderType` 重构**：
   - `RenderType` 迁至 `net.minecraft.client.renderer.rendertype.RenderType`，标准工厂集中在 **`RenderTypes`**（`entityCutout`、`eyes`、`entityTranslucentEmissive`、`beaconBeam`、`energySwirl`）。
   - 自定义管线废弃旧 Shader JSON 与 `CompositeState`，改由 `RenderPipeline.builder()`（`RegisterRenderPipelinesEvent` 注册）+ `RenderSetup.builder(pipeline)` 创建。
4. **物品模型与盔甲重构**：
   - 移除 `ArmorItem`、旧 `models/item` `overrides` 与 `BlockEntityWithoutLevelRenderer`（BEWLR）。
   - 物品全面走 **`assets/<modid>/items/*.json`（Item Model Definition）** + `DataComponents.ITEM_MODEL`；自定义属性经 `RegisterRangeSelectItemModelPropertyEvent` / `RegisterSelectItemModelPropertyEvent` 注册。
   - 盔甲全面走 `Item.Properties#humanoidArmor(...)` + `DataComponents.EQUIPPABLE` + **`assets/<modid>/equipment/*.json`**（贴图放 `textures/entity/equipment/humanoid/` 与 `humanoid_leggings/`，不再用 `_layer_1/_layer_2`）。
5. **实体动画与粒子重构**：
   - 实体动画采用构造器预烘焙 **`AnimationDefinition#bake(ModelPart root)` → `KeyframeAnimation`**，并强烈推荐配合 **NeoForge 原生实体动画 JSON 加载器**（`assets/<modid>/neoforge/animations/entity/<id>/<clip>.json`，支持客户端 `F3+T` 热重载调动画）。
   - 粒子 `TextureSheetParticle` 合并入 **`SingleQuadParticle`**，取消 `getRenderType()`，改覆写 `getLayer()`；GUI 绘制类由 `GuiGraphics` 变更为 `GuiGraphicsExtractor`；热重载事件为 `AddClientReloadListenersEvent` / `AddServerReloadListenersEvent`。

> **既有 Boss 1 打样代码审计（M0 接入必改 3 处）**：  
> `assets/models/boss_alkas/java/` 现有打样中：① `BossAlkasRenderer.java` 需将旧包 `net.minecraft.client.renderer.RenderType` / `RenderType.eyes` 迁至 `rendertype.RenderType` / `RenderTypes.eyes`，并升级为支持动态 ARGB 脉动的 `RpgEmissiveLayer`；② `BossAlkasModel.java` 移除手动 `resetPose()`（26.1.2 `super.setupAnim` 已内置）；③ `extractRenderState` 补齐 `state.xxxState.copyFrom(entity.xxxState)` 状态安全拷贝。

---

## 3. 怪物 / Boss / NPC 建模与原生动画管线

### 3.1 统一标准与分层级预算（延续 `07-monster-modeling-spec.md`）
- **统一像素密度（Texel Density）**：全实体生态锁定 **`32px / 格`（2× 原版密度）** 与 **1:1 世界比例（`16u = 1 block`）**，通过 `LayerDefinition` UV 空间 `W×H` 绑定 `2W×2H` 实际 PNG 实现；严禁靠暴力放大 `PoseStack.scale(2.5f)` 造 Boss（仅词缀精英允许 `1.08× ~ 1.15×` 气场缩放）。

| 对象层级 | 身高（格） | 方块数预算 | 骨骼上限 | UV 空间 → PNG | 动画数 | 关键机制 |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **小型普通怪**（哥布林/妖狼/山精） | `0.9 ~ 1.6` | `25 ~ 45` | `6 ~ 12` | `64×64` → `128×128` | `4 ~ 5` | 收敛为 4 套基础骨架池复用 |
| **标准人形 / 精英怪** | `2.0 ~ 2.6` | `50 ~ 75` | `12 ~ 20` | `128×128` → `256×256` | `6 ~ 7` | 实现 `ArmedModel` 直接挂武器与护甲 |
| **核心机制 Boss**（3 大 Boss） | `3.4 ~ 4.5` | `90 ~ 140` | `22 ~ 38` | `256×256` → `512×512` | `8 ~ 10` | 双层发光 + 部位显隐 + `socket_*` 空骨挂特效 |
| **Boss 配套机关**（符文柱/阵眼/剑碑） | `1.5 ~ 3.0` | `18 ~ 35` | `2 ~ 6` | `64×64` → `128×128`（精细柱 `128→256`） | `2 ~ 3` | 状态切贴图（休眠/激活/碎裂） |
| **主城 / 野外 NPC** | `1.8 ~ 2.0` | 原版 `PlayerModel` + `8~20` 配饰 | 原版 6 骨 + `1~4` 配饰 | 皮肤 `128×128`（对齐 32px/格） | `3 ~ 4` | 单实体 `RpgNpcEntity` + JSON 皮肤/配饰组合量产 |

### 3.2 原生实体四大工程机制
1. **模型代码 + JSON 动画热重载分工**：骨骼几何 `LayerDefinition` 走 Java 代码（编译期校验、零解析耗时）；复杂 Boss 关键帧动画导出为 NeoForge 原生 JSON（`neoforge/animations/entity/*.json`），美术在 Blockbench 调完帧直接 `F3+T` 游戏内即时预览。
2. **双档自发光层（Emissive Layer）**：
   - 小怪眼瞳/静态符文柱：原生 `EyesLayer`（`RenderTypes.eyes`）。
   - Boss 呼吸魔焰 / 双相变色 / 破防熄灭：统一封装 `RpgEmissiveLayer`，经 `SubmitNodeCollector#order(1).submitModel(..., RenderTypes.entityTranslucentEmissive(tex), LightTexture.FULL_BRIGHT, ..., argbTint, ...)` 动态控制明暗与双色染色。
3. **部位显隐与双相变身**：`ModelPart.visible = false`（连子骨隐藏，适合羽翼/煞环/飞剑组切换）；`ModelPart.skipDraw = true`（保留矩阵仅隐藏自身，适合定位空骨 `socket_*` 或破壳露核）。
4. **多部位判定分级**：常规怪、人形 Boss 1（阿尔卡斯）与 Boss 3（玄霄）保持单 AABB + 服务端几何判定；**仅异形巨兽 Boss 2（裂界双相兽）** 启用 NeoForge 原生 `PartEntity<T>`（拆头弱点/躯干/双爪）。

### 3.3 三大 Boss、野外怪池与 NPC 低成本高辨识度方案
- **Boss 1「烬羽领主 · 阿尔卡斯」**：已完成标杆打样（[07-monster-modeling-spec.md](07-monster-modeling-spec.md)）；双段 1u 薄片羽翼拉大剪影，P2 靠展翼动画 + 发光脉动提升实现，重甲骨架可缩尺复用于西幻精英骑士。
- **Boss 2「裂界双相兽 · 溟炎魔尊」**：半直立不对称共生巨兽（左西幻熔岩甲+断角 / 右东方玄墨骨+悬浮青铜煞环）；**单模型 + 局部骨显隐/缩放 + 黑白自发光图实时红/青双相染色**（50% 暴走两侧全开双色齐亮），零重模成本。
- **Boss 3「太虚镇岳剑灵 · 玄霄」**：悬浮修长道袍+下摆虚化灵体（省去复杂双腿步态）+ 背部太虚剑匣 + 环绕 6 柄独立子骨飞剑（**6 剑 UV 共用 1 把剑区域**极省贴图）；P2 抬升 `root` + 代码驱动剑环匀速旋转。
- **野外小怪 4 原型池**：① 矮小敏捷型（哥布林/山精）、② 四足兽型（腐化狼/妖狼）、③ 标准人形近战/法系型（骷髅/散修/符傀/剑鬼/骑士）、④ 浮空构造体型（魔法傀儡/剑魂），靠换贴图 + 特征骨显隐 + 换持武器低成本衍生 15+ 种怪物。
- **NPC 模块化量产**：全局共用 1 个 `RpgNpcEntity` + 宽/细臂 `PlayerModel`，通过 JSON 配置 `128×128` 皮肤（Aseprite 分层母版拼接）+ 3D 配饰件（道冠/铁匠围裙/披风/剑匣）+ 手持物品，单 NPC 美术耗时可控制在 `15~30` 分钟。

### 3.4 原生动画能力边界与铁律
- **无 Molang / Bezier / Step**：Blockbench 仅用 `Linear` 与 `Catmull-Rom`（Bezier 导出按 24fps 烘焙为线性帧）；光环/飞剑持续自转放 `setupAnim` 代码层叠加。
- **防炸骨（同骨不叠播）**：`walk` 与攻技禁止同时写同一骨骼；招式首尾 `0.15s` 回中立态，必要时基类加 `100ms` 轻量姿态插值缓存。
- **服务端时间轴绝对权威**：原生动画无事件帧，一切前摇、判定、音效、粒子以**服务端 World Tick 技能时间轴**为准，动画长度严格等于 `ticks / 20.0F`；CI / 导出脚本强制校验动画骨名 ⊆ 模型骨名，防止 `bake()` 崩溃。

---

## 4. 武器 / 副手 / 防具 / 饰品法宝与 HUD/UI 资产管线

### 4.1 武器与副手：3D 手持 vs 2D GUI 分离 + 强化动态外观
- **零新增 Item 类架构**：通用 `RpgWeaponItem` / `RpgOffhandItem` 依托 `DataComponents.ITEM_MODEL` 指向 `assets/<modid>/items/<template_id>.json`。
- **大尺寸长武器规范**：
  - 坐标严守 `[-16, 32]` 边界，利用 MC `1.21.11+` 多轴浮点旋转塑形；握柄中心固定对齐 `[8, 8, 8]`。
  - `display.scale` 分视角调校：第三人称大剑/法杖 `1.25×`、长枪 `1.45×`（拉出 `2.5~3.5` 格 ARPG 气势）；第一人称压至 `0.75~0.95×` 并向右下平移，防止遮挡视野超过 `20%`。
- **GUI 2D 精绘图标与 3D 模型分离**：在 `assets/<modid>/items/*.json` 内通过 `minecraft:select(property: "minecraft:display_context")` 令 `gui / fixed` 走 32×32 精绘 2D 图标，其余视角走 3D 模型；长弓通过 `using_item` + `use_duration` 切三阶 3D 拉弓帧。
- **`+5 / +10 / +15` 强化外观分层（零 Shader、光影 100% 兼容）**：
  - 通过 `RegisterRangeSelectItemModelPropertyEvent` 暴露 `enhance_level`：
    - `+0~+4`：基础 3D 模型；
    - `+5~+9`：`minecraft:composite` 叠加微光包边叠层（`light_emission: 10`）；
    - `+10~+14`：叠加专属高能灵纹/魔纹叠层（`light_emission: 15` + `.png.mcmeta` 流光帧动画）；
    - `+15`：满阶发光灵纹 + 微弱附魔流光（`ENCHANTMENT_GLINT_OVERRIDE`）+ 轻量剑锋/杖端环境粒子（可关闭）。
- **V1 六分支主副手表现（优化左手遮挡痛点）**：
  - **直接手持副手**：圣骑士（大剑 + 盾牌）、元素使（法杖 + 展开魔导书）、丹医灵修（玉笛/拂尘 + 微型悬空丹炉）。
  - **背负/挂载型副手**（第一人称隐藏左手避免挡屏，第三人称由玩家 `AvatarRenderer` 自定义 `RenderLayer` 渲染）：神射手（长弓 + **背后斜背箭袋**）、问心剑客（青锋剑 + **背后剑匣**）、霸王枪修（长枪 + **枪身红缨/金穗或腰佩**）。
- **量产降本（同模异色 + 3 梯队）**：V1 每分支只需精雕 `3` 套 3D 骨架（Lv.1-10 新手 → Lv.11-20 进阶 → Lv.21-30 毕业传说），全 V1 3D 武器建模总量控制在 **`18~24` 个核心模型**内，所有 `items/*.json` 由 NeoForge Datagen / Python 脚本自动生成。

### 4.2 防具套装与 4 个 RPG 扩展饰品槽
- **「2D 贴身 `equipment` + 精选 3D 外扩轮廓层」混合管线**：
  - 普通散件采用 2D `equipment` 贴图（`64×32`）；副本毕业套用 `128×64` 底图 + 精选 3D 外扩层（通过 `IClientItemExtensions#getHumanoidArmorModel` 或 `AvatarRenderer` 自定义 `RenderLayer` 挂载，仅做决定剪影的肩甲、头冠、披风、云肩、玉佩下摆与 4 件套背饰）：
    - **西幻 · 圣辉 / 烬羽套**（同 3D 骨架换两套贴图：亮银圣金 vs 黑曜熔岩自发光）。
    - **东方 · 太虚 / 御霄套**（同 3D 骨架换两套贴图：月白青金 vs 玄黑紫金云雷纹）。
- **4 扩展饰品槽分级**：
  - **项链、左戒、右戒（3 槽）**：纯 `32×32` 精绘 2D 图标（避免 1~2px 手指/脖颈穿模）。
  - **法宝 / 圣物（1 核心槽）**：过渡品用 2D 图标 + 触发粒子；**代表性史诗/传说圣物法宝**（如余烬徽章、阴阳双生核、太虚镜、聚灵葫）额外配轻量 3D 模型，通过 `AvatarRenderState` 在**角色右肩后方上下呼吸悬浮缓转**（提供客户端隐藏开关）。

### 4.3 像素美术、品质边框与 HUD/GUI 切图规范
- **统一 `32×32` 图标规范**：所有 2D 装备、宝石/灵石、饰品、技能图标统一 `32×32`（四周留白 `2px`，核心绘制在 `28×28` 安全区内；武器统一右上 45° 对角构图）；严禁把 5 档品质框画死在贴图里，品质框统一由 GUI 独立精灵（`gui/sprites/rarity/frame_<tier>.png`）动态叠加。
- **宝石/灵石量产**：西幻魔晶与东方五行灵石各建 4 档品阶剪影母版，按 7 元素色板批量换色即可产出 `56+` 颗图标。
- **Nine-Slice UI 切图**：全部窗口、按钮、血条底座、Tooltip 背景置于 `textures/gui/sprites/` 并配 `.png.mcmeta` 九宫格参数，代码侧统一走 `GuiGraphicsExtractor#blitSprite`。
- **东西视觉统合色板**：共用冷靛黑阴影底座（`#161821 ~ #242838`，禁用纯黑 `#000` 死描边）与星澜暗石 UI 基底（`#1B1E28` + 淡金细框 `#C8A86B`），上层高光清晰分化西幻（圣辉金/余烬红/秘法蓝）与东方（青金玉/松石青/朱砂红/宣纸白）。

---

## 5. 动作战斗特效、地面预警与光影兼容渲染管线

> **单机暂停一致性铁律**：所有地面预警进度、刀光寿命、残影消散、飘字与粒子动画一律由 **`clientLevelTicks + partialTick`** 驱动，严禁 `System.currentTimeMillis()`，确保单机按 `Esc` 暂停时所有特效完美冻结。

### 5.1 制作分工与零重启热调参闭环
- **贴图与网格分工**：
  - 序列帧粒子（`16×16` 基础火花/毒泡/冰屑、`32×32` 爆发/符箓/丹火，`6~12` 帧）：Aseprite / Pixelorama 制作。
  - 地面法阵/八卦纹样（`128×128` 灰度可染色）与刀光条带（`256×64` 横向笔触）：PS 2025 / Krita 制作，配合 Python 批产元素变体。
  - **Blockbench 低模 VFX**：飞剑弹幕剑体（`6~10` cubes）、剑阵浮剑、圣火符文柱、法宝微缩物。
  - **代码程序化网格**：全部 5 种地面预警、刀光弧面/丝带拖尾、掉落光柱圆柱、护盾 UV 球、破韧扩张环与任务路径光带。
- **数据驱动与零重启预览**：
  - 服务端技能 JSON 仅存 `vfx_id` 与判定几何参数；客户端 `assets/<modid>/vfx/<vfx_id>.json` 定义视觉配方，由 `VfxDefinitionManager`（`AddClientReloadListenersEvent`）加载。
  - `/rpg reload` 触发服务端重载并同步客户端**仅增量刷新 VFX JSON 缓存（`< 20ms`）**，无需每次 `F3+T` 重烘全图集；配套 `/rpg vfx preview` 与 `/rpg vfx telegraph` 游戏内即时调参。

### 5.2 五大核心特效原生渲染方案

| 特效类别 | 几何与挂载阶段 | 视觉与性能关键技巧 |
| :--- | :--- | :--- |
| **1. 五种地面预警**（圆 / 扇 / 直线矩形 / 环形 / 点名追踪圈） | 程序化网格，挂载于 `AfterTranslucentBlocks`（浮于水面/地面之上、位于角色脚下） | **双层纹理防冲突**：底层轮廓法阵（`groundY+0.025`，`TRANSLUCENT`）+ 顶层进度填充（`groundY+0.030`，`ADDITIVE`/光影安全回退 `TRANSLUCENT+FULL_BRIGHT`），进度 `>=88%` 高频脉动；追踪圈末 `8~10` ticks 锁定闪烁提示极限闪避时机。生成时一次性采样 `0.5~1.0` 格步长 `VoxelShape.max(Y)` 缓存贴合楼梯/缓坡（落差 `>1.5` 格截断防拉丝），同层合批 `1~2` Draw Calls。 |
| **2. 刀光 / 剑气 / 拖尾与霸体** | 普攻/重斩主力走**程序化双层弧面网格（Swept Arc）**；飞剑/箭矢/突刺辅以 **8~12 帧动态丝带（Ribbon Trail）** | **防白天糊白双层混合**：先 `TRANSLUCENT` 画暗色衬底外缘（水墨黑/焦紫/暗红），再叠窄层 `ADDITIVE` / `ENTITY_TRANSLUCENT_EMISSIVE` 亮刃芯，昼夜均锐利。**霸体金光**直接挂实体 `RenderTypes.energySwirl` 外扩 `1.04×` 滚动金纹，免建模自动贴合骨骼。 |
| **3. 闪避残影与极限闪避** | 零假实体！翻滚窗口每 `2` ticks 采样 `1` 帧轻量 `AfterimageSnapshot`（仅存 6 肢体 `36 floats`，`<256B/帧`，单次 3~4 帧），于 `AfterEntities` 复用共享 `PlayerModel` 渲染 | 绑定单色柔化剪影贴图 + `RenderTypes.entityTranslucentEmissive`（`depthWrite=false`，Alpha `0.55→0`）。极限闪避叠加 8-tick 十字星芒 Billboard + **2D HUD 四角 6-tick 高光瞬闪**（零 Post Shader，100% 兼容光影）+ 玉磬/金属清脆音效。 |
| **4. 序列帧粒子与带宽优化** | 注册 `ParticleType<RpgParticleOptions>` + `SingleQuadParticle`（`getLayer()` 返回 `TRANSLUCENT` + `FULL_BRIGHT`） | **严禁服务端循环 `sendParticles`！** 全走 `28~40 bytes` 的 `S2C_VfxTriggerPacket`（含距离分流 40/64 格），由客户端查 `VfxDefinitionManager` 本地展开球/环/螺旋/扇形发射器，**降低 95%+ 技能网络带宽**。 |
| **5. 光柱 / 飘字 / 护盾 / 光环 / 指引** | 掉落光柱走 `RenderTypes.beaconBeam` 双层圆柱（蓝 3.5 / 紫 5.5 / 橙 8.0 格，仅归属玩家可见）；3D 飘字走上限 `100` 的零 GC 环形池；护盾走 192 面 UV 球 | **零 Shader 护盾 Fresnel 边缘光**：CPU 按顶点数计算 `pow(1 - abs(dot(N, viewDir)), 2)` 写顶点 Alpha！高频 DOT 飘字 `0.15s` 短窗聚合防堆叠；任务指引沿前方 `2~24` 格局部采样地表流光，零 A* 卡顿。 |

### 5.3 西幻 vs 东方双体系视觉语言严格隔离

| 维度 | 西幻体系（剑与魔法） | 东方体系（东方玄幻） | 融合 Boss 2（裂界双相兽） |
| :--- | :--- | :--- | :--- |
| **核心色板** | 黑炎熔烬 `#2A0D30→#B8280F→#FF6418→#FFE27A`；圣金 `#F4D584`；霜蓝 `#38BDF8`；奥雷 `#818CF8` | 剑意青金 `#0F3D3E→#14B8A6→#67E8F9`；朱砂道符 `#DC2626→#F59E0B`；丹青 `#10B981` + 焦墨 `#111827` | 严格**双相撞色隔离**（炽魔红金 vs 幽煞青紫，绝不混脏色）；50% 暴走左右半场分色阵 |
| **地面纹样** | 同心圆、六/八芒星、哥特尖齿、卢恩符文环，硬朗刚直 | 八卦方位刻度、云雷回纹、太极弧线、朱砂符印、莲瓣外缘，流畅飘逸 | 切相瞬间由哥特尖齿裂变为阴阳云纹 |
| **刀光与粒子** | 宽幅锯齿火焰/圣光弧；余烬火星、菱形圣星、锐利冰棱、厚重烟团 | 细长月牙青锋（黑墨外缘+白亮刃芯）；飘散墨点、青莲花瓣、纸符、缥缈丹雾 | 近身重拍熔岩裂波；远程追踪幽煞魂箭 |
| **动作节奏** | 蓄压顿挫（`easeInQuad`）→ 重砸爆裂 → 缓慢余烬 | 疾闪起手（`easeOutExpo`）→ 弧线连绵穿插 → 拉丝水墨消散 | 切相中心爆震切换节奏 |

### 5.4 性能预算、防光污染开关与 Iris / Sodium 光影兼容铁律
- **客户端硬预算与优先级**：自定义 RPG 活跃粒子上限 `1,500`（单人常规 `<=600`），按 `Boss预警/破韧(P0) > 己方技能(P1) > 怪物技能(P2) > 队友技能(P3) > 环境光环(P4)` 动态淘汰；并发预警 `<=24`、全局残影 `<=20`、3D 飘字 `<=100`。
- **必备客户端设置项（`rpg-client.toml` + 游戏内快捷项）**：
  - 四档画质（`HIGH` / `MEDIUM` 默认 / `LOW` / `MINIMAL` 竞技模式——任何档位均 100% 保留 Boss 地面预警与掉落光柱）。
  - **队友技能特效不透明度滑块**（默认 `40%`，可调 `0%~100%`，根治 4 人本光污染遮挡红圈）。
  - 飘字聚合模式、镜头震动开关、悬浮法宝显隐开关、光影安全模式。
- **Iris / Sodium 光影兼容三层策略（核心铁律：V1 严禁写私有 Core Shader 与全屏 Post Shader）**：
  1. **Tier 1（90% 特效）**：直接复用原版 `RenderTypes`（`beaconBeam` / `eyes` / `entityTranslucentEmissive` / `energySwirl` / `SingleQuadParticle.Layer.TRANSLUCENT`），Iris 100% 原生映射。
  2. **Tier 2（少量 Additive 刀光/预警填充）**：自定义 `RenderPipeline` 仅改混合态与 `depthWrite=false`，着色器复用原版片段且保留完整顶点格式（含 `NORMAL` 与 `LIGHTMAP`）；软检测 Iris 后经 `IrisApi.assignPipeline` 映射至 `ENTITIES_TRANSLUCENT`，或在光影安全模式平滑回退 Tier 1。
  3. **Tier 3（深度防穿帮）**：所有半透明/叠加 VFX 强制 `depthWrite = false`，杜绝破坏光影水面、体积雾与 Bloom 泛光。

---

## 6. 全量资产标准目录树（对齐 MC 26.1.2）

```text
E:\GameProject\MCPlugins\
├── assets/
│   ├── concepts/                          # [开发期源] Colab/本地生成的 Boss/武器/套装正交三视图与色板定稿
│   ├── ref_3d/                            # [开发期源] Colab Hunyuan3D-2/TRELLIS 生成的 3D 比例参照 .glb/.obj
│   └── models/                            # [开发期源，不打包入 jar] .bbmodel / .aseprite / Blender AO 烘焙源 / previews
├── tools/modeling/                        # Box-UV 打包、AO 量化像素化、批量换色、Colab Notebook 与资产校验脚本
└── src/main/resources/assets/<modid>/     # [运行时打包资源]
    ├── items/                             # [1.21.4+] Item Model Definition（Datagen/脚本自动生成）
    ├── models/item/
    │   ├── icon/                          # 32×32 2D 精绘图标模型
    │   ├── 3d/                            # Blockbench 武器/副手/法宝 3D JSON & 极少量 .obj/.mtl
    │   └── 3d/overlay/                    # +5/+10/+15 自发光强化灵纹叠层
    ├── equipment/                         # [1.21.4+] 盔甲装备资产定义
    ├── neoforge/animations/entity/        # NeoForge 原生实体关键帧动画 JSON（支持 F3+T 热重载）
    ├── particles/                         # 序列帧粒子定义 JSON
    ├── vfx/                               # 客户端数据驱动特效配方 JSON（/rpg reload 增量热重载）
    └── textures/
        ├── entity/
        │   ├── mob/ | boss/ | prop/ | npc/     # 32px/格漫反射 + 同名 *_emissive.png
        │   └── equipment/humanoid/ & humanoid_leggings/
        ├── item/                          # 32×32 2D 图标（weapon/offhand/armor/accessory/gem）
        ├── item_3d/                       # 3D 武器与法宝 UV 贴图（32×32 / 64×64）
        ├── particle/                      # 16×16 / 32×32 粒子序列帧
        ├── vfx/                           # telegraph/ | slash/ | beam/ | shield/ | npc/
        └── gui/sprites/                   # Nine-Slice UI、HUD、5 档品质框、10 槽水印与技能图标
```

---

## 7. Colab GPU 算力全链路赋能管线（`colab` CLI 直连方案）

为彻底告别“盲拼呆板方墩 + 程序化随机噪点贴图”，并把怪物/Boss/武器/特效质感稳定拉升至 **Cataclysm / Mowzie's Mobs 级顶级精修体素水准**，本项目直接沿用本机已认证的 **`colab` CLI**（`google-colab-cli`，不走 `agy-colab-panel` 面板）调度 Google Colab GPU，配合 `colab upload / exec / download`（大批量归档可选 `colab drivemount` / `gdrive`）完成全链路云端生产。

### 7.1 三大核心云端工作流

| 工作流 | Colab 推荐 GPU 规格 | 运行技术栈 | 输入 → 输出 | 解决的核心痛点 |
| :--- | :--- | :--- | :--- | :--- |
| **W1 · 概念三视图与贴图重绘** | `L4` / `A100`（高显存优先） | Flux.1 / SDXL + ControlNet（OpenPose/Depth）或 ComfyUI Headless | 角色/武器设定词 + 色板 → **正/侧/背正交三视图**、NPC 立绘草图、干净手绘风格贴图底图 | **先定型后建模**，彻底杜绝盲写坐标拼出比例崩坏的“方铁箱” |
| **W2 · AI 3D 雕刻参照 + 无头 Blender 烘焙管线** | `A100`（跑 3D 生成） / `T4`（跑无头烘焙省 CU） | **Hunyuan3D-2 / TRELLIS** + **Blender 4.x Headless（Cycles GPU）** + Python 像素限色脚本 | ① 三视图 → 高张力 3D 雕刻参考网格（`.glb`，供 Blockbench 叠底精确对齐宽肩窄腰/羽翼弧度）；<br>② 成品 `.bbmodel` 网格 → 无头 Blender 烘焙 **AO 环境光遮蔽 + 棱边高光 + 方向主光大面渐变** 到 Box-UV → 量化锁色板为**零噪点 32px/格高阶像素贴图**；<br>③ 少量圆弧法宝 → 自动减面至 `150~400` 面 Flat Shading 导出 `neoforge:obj` | **根治程序化随机噪点脏糊问题**，赋予体素模型真实的立体缝隙阴影与干净金属大面过渡 |
| **W3 · 批量特效序列帧与电影级验模渲染** | `T4` / `L4` | Blender Cycles/EEVEE GPU + 粒子/流体/几何节点 | ① 刀光/破韧震荡波/黑炎爆发/八卦法阵 → 正交透明 `8~16` 帧 PNG → 限色锐化为 `32×32`/`64×64`/`128×128` 精灵序列；<br>② 成品 `.bbmodel` + `*_emissive.png` → 暗色地牢打光 + Bloom 自发光 360° 转盘与动作表 | 低成本产出电影张力特效帧，并在进游戏前用统一高标验模拦截不合格模型 |

### 7.2 `colab` CLI 调度、产物回传与成本控制规范
1. **标准命令生命周期（PowerShell 5.1 用 `;` 分隔，不用 `&&`）**：
   - 开工核查：`colab usage` / `colab sessions` 确认余额与无残留会话。
   - 按需开卡：重型生成（Flux / Hunyuan3D-2 / TRELLIS）优先 **`colab new --gpu L4 -s <name>`** 或 **`--gpu A100`**；纯无头 Blender AO 烘焙与序列帧渲染优先 **`--gpu T4`**（或 L4）控制 CU 消耗；一次性脚本也可直接用 `colab run` 跑完自动释放。
   - 传稿与执行：`colab upload -s <name> <local> <remote>` 上传脚本/模型；耗时超过数分钟的批处理通过轻量 launcher 以 `subprocess.Popen(..., start_new_session=True)` 后台解耦执行（`colab exec -s <name> -f launcher.py`），避免长连接中断。
   - 稳健拉取与立刻停机：用 `colab download -s <name> <remote> <local>`（内置 `4~6` 次重试循环兜底偶发 SSL `BAD_RECORD_MAC` 抖动）将产物拉回本地 `assets/concepts/`、`assets/ref_3d/`、`assets/models/<id>/`；校验无损后**第一时间执行 `colab stop -s <name>` 释放 GPU**，杜绝空跑扣 CU。
2. **四道硬质检闸门（Boss / 核心武器必过）**：
   - ① **三视图剪影比例验收**（人工 + 视觉审核通过才准进 3D）；
   - ② **Blockbench 多轴斜角白模验收**（杜绝宽方箱体、方块人脸、纸板羽翼）；
   - ③ **无头 Blender AO 烘焙去噪大面验收**（严守 70/20/10 干净配色律，消灭随机像素噪点）；
   - ④ **Bloom 暗场转盘 + 全招式无穿模验收**，通过后才导出正式 MC `26.1.2` 运行时资源。
