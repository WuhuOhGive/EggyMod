# 蛋仔模组 / EggyMod

Minecraft **1.20.1** Fabric 模组（整合版），内置 MMD Skin 1.0.5 的模型渲染与 VMD 动画引擎、
魔鬼蛋、蛋小黑、蛋小蓝与蛋仔的五套 3D 模型（`mgd`、`dxhei`、`dxlan`、`su00`–`su02`）以及它们的 VMD 动画，围绕蛋仔模型和
滚动疾跑动画。原先独立的「爆破师苏语音」（suvoice）、「炸弹」（bomber）和前置模组 MmdSkin
都已合并进本模组，只需装这一个 jar（外加 Fabric API）。

- **蛋仔本体**：音效、滚动战斗、挥击保持、TACZ 持枪适配、蛋仔模型动画（原 eggymod，F9 设置）
- **爆破师苏语音**：跳跃 / 滚动 / 受伤 / 撞击语音（原 suvoice，F10 设置）
- **炸弹**：大招炸弹、跟踪炸弹与粘性炸弹的实体与渲染（原 bomber，F8 设置；实体 id 仍是 `bomber:*`）。背包里不再有炸弹物品（`bomber:bomb` / `tracking_bomb` / `sticky_bomb` 及其配方、创造栏条目已移除），炸弹改由 MOBA 爆破师的技能投掷；仅保留一个内部物品 `bomber:held_bomb` 用于第一/三人称手持渲染，不会出现在背包或创造栏
- **属性与伤害公式**：所有蛋仔角色默认物理攻击 = 法术攻击 = 10（卡牌的「物理攻击 / 法术攻击提高」加在这个总值上），技能伤害 = 固定值 + 比例 × 物理攻击：
  - 魔鬼蛋：普攻 100%、1 技能（炮拳）10 + 60%、2 技能（冲刺）10 + 75%、绝招（过肩摔）25 + 135%
  - 蛋小黑：普攻 100%、1 技能（咸鱼棒）10 + 100%、2 技能（隐身强化咸鱼棒）10 + 155%、绝招（惊吓箱）10 + 100%
  - 蛋小蓝：普攻 100% 物理攻击、1 技能（引力炸弹）28 + 50% 法术攻击、2 技能（高能激光）25 + 160% 法术攻击、3 技能（头脑风暴）每 0.5 秒 45 + 50% 法术攻击（法术攻击按「法术攻击」属性计算）
  - 爆破师：普攻（跟踪炸弹引爆）110%、1 技能（粘性炸弹）12 + 75%、3 技能（大招炸弹）30 + 100%
  - 卡牌按「普攻 / 技能」区分的效果（蓄力重击 +140%、光子速击弩每 4 次暴击双倍、夺魂之镰额外伤害与回血等）由各技能按上表标记后生效
- **粘性炸弹（爆破师 1 技能）**：MOBA 爆破师右键单击投掷（冷却 5 秒，受冷却缩减影响，不消耗背包物品）。抛出时播放 `moba_skill1` 动画并略向上向前飞，命中生物即附着（落地或撞墙则消失）；附着后炸弹消失、仅在头顶上方显示正向炸弹标记 `01`（随层数 01→04）、移动速度 -30%，投掷者获得 +30% 攻速，5 秒后爆炸造成 12 + 75% 物理攻击；爆炸前投掷者每对该生物造成一次伤害叠 1 层（标记 01→04，每层让炸弹伤害 +25%，最多 4 层），第 4 层立刻引爆并清除标记
- **MOBA 模式**：魔鬼蛋（`mgd`）、蛋小黑（`dxhei`）、蛋小蓝（`dxlan`）以及爆破师的三套 MOBA 版模型（`su00moba` / `su01moba` / `su02moba`，对应原版 / 粉蓝 / 紫绿皮肤，已内置模型文件）激活时处于 MOBA 模式：禁用物品栏，禁止挖方块、放方块、互动、蹲下，不触发滚动（爆破师不禁止疾跑，疾跑照常）；主手仍显示拿着炸弹（第一/三人称均显示，不占背包）。原版 `su00`–`su02` 模型为普通角色，不再进入 MOBA 模式。MOBA 模式下**饱食度始终保持满（20）且隐藏饥饿条**，离开 MOBA 模式后恢复正常。MOBA 模式下**原版快捷栏与经验条隐藏，底部中央改为三个技能指示器槽位**：每个槽位显示技能编号、技能名与状态——冷却中为灰色边框并显示剩余秒数（自下而上的冷却遮罩随倒计时缩短），就绪为金色边框显示「就绪」，正在释放 / 隐身 / 大招持续 / 疾跑中为青色边框显示「生效」或剩余持续秒数；三技能依次为：魔鬼蛋（冲刺 / 过肩摔 / 炮拳）、蛋小黑（咸鱼 / 隐身 / 惊吓箱）、蛋小蓝（引力炸弹 / 高能激光 / 头脑风暴）、爆破师 MOBA（粘性炸弹 / 疾跑 / 大招炸弹）。
- **MOBA 爆破师操作（技能式）**：**左键单击 = 普攻**，自动锁定 20 格内最近的生物并每 0.5 秒投出一颗追踪炸弹（间隔随攻速提高而缩短，最短 0.12 秒；连点左键不会加快频率，目标死亡或超距会自动换目标，无目标则停手）；**右键单击 = 1 技能**粘性炸弹（冷却 5 秒）；**长按左键 ≥0.5 秒 = 3 技能大招炸弹**，每 0.5 秒一颗（同样随攻速缩短间隔），松开左键提前结束，持续满 5 秒后进入 5 秒冷却；**疾跑**：不限制疾跑，按原版疾跑键 + 前进即可正常疾跑（无技能、无冷却，疾跑时循环播放 `moba_skill2` 动画）。大招冷却受冷却缩减影响；卡牌攻速加成同时影响投掷间隔与普攻动画播放速度（各角色的普攻动画随攻速加速或减速）。
- **选卡（仅 MOBA 模式的蛋仔角色生效）**：工作台合成蓝卡券 / 紫卡券 / 彩卡券 / 装备卡券（配方见下）。手里拿着卡券切换为 MOBA 爆破师（`su00moba` / `su01moba` / `su02moba`）、魔鬼蛋（`mgd`）、蛋小黑（`dxhei`）或蛋小蓝（`dxlan`）时，屏幕弹出三张**同品质**随机卡片，鼠标点击选一张（Esc 取消不消耗）；选中的卡只作用于该角色（各角色独立，存档于 `config/eggymod/cards.properties`），并消耗 1 张卡券。已选的卡只在 MOBA 模式生效（从 MOBA 爆破师切回普通 `su00`–`su02` 模型等退出 MOBA 模式期间卡牌效果失效，重新进入 MOBA 模式后立即恢复）。内置首批 19 张卡（蓝卡 4、紫卡 6、彩卡 5、装备卡 4）：暴击为每次攻击触发概率（暴击伤害为原伤害 150%），爆破师 / 蛋小黑 / 魔鬼蛋均为物理攻击角色，普攻指左键空手攻击（爆破师的跟踪炸弹引爆也按普攻计）；卡片效果文字直接印在卡片贴图上。后续新卡只需在 `CardDefs` 加一条定义并把卡片 PNG 放入 `assets/eggymod/textures/cards/`
  - 蓝卡券：纸 + 青金石 + 纸竖排；紫卡券：纸 + 紫水晶碎片 + 纸竖排；彩卡券：青金石 + 钻石 + 紫水晶碎片横排；装备卡券：铁锭 + 纸 + 铁锭竖排
- **选卡音效**：三张卡片弹出时播放弹出音效，点击选中卡片时播放选卡音效（`assets/eggymod/cardsfx/pop.wav`、`select.wav`）
- **蛋仔面板（属性界面）**：按键盘 `=` 键打开。顶部可一键快速切换蛋仔模型（只列出蛋仔模型，中文名显示：魔鬼蛋 / 蛋小黑 / 蛋小蓝 / 爆破师（原版、粉蓝、紫绿）/ 爆破师MOBA（原版、粉蓝、紫绿），当前模型高亮），并可快速打开语音配置、音效配置与蛋仔设置面板；下方实时显示当前激活蛋仔角色的物理攻击、法术攻击、暴击率、暴击伤害、攻击速度、冷却缩减、最大生命、反弹比例、跳跃高度，以及已选卡牌（缩略图、品质色、名称与效果描述，滚轮滚动；Esc 关闭）
- **伤害飘字**：对生物造成伤害时在该生物头顶弹出伤害数字（暴击为橙色放大显示，约 0.95 秒内上浮淡出，只对造成伤害的玩家自己可见）
- **普攻扫击**：空手普攻挥击期间（挥击前摇窗口内）普攻范围（身前 3 格、120° 扇区）持续判定，生物每次从范围外**进入**范围的那一瞬间立即受到一次普攻伤害并清空受击无敌帧；快速转身让同一生物反复进出扇区即可多次命中
- **蛋小黑**：把模型切到 `dxhei` 自动激活——咸鱼棒（点按左键，10 + 100% 物理攻击 + 小击退）、惊吓箱（按住左键 ≥0.5 秒，6 秒冷却，3 格内生物 10 + 100% 物理攻击并 2 秒停止攻击、背离箱子走）、投掷咸鱼（点按右键，10 + 100% 物理攻击，3 秒冷却，飞行中快速横转）、隐身（按住右键 ≥0.5 秒，10 秒模型消失、移动速度 +30% 且任何生物无法发现，隐身中左键为强化咸鱼棒 10 + 155% 物理攻击并在落点范围击退，任何攻击立刻解隐，结束后冷却 5 秒）；期间禁用物品栏 / 丢弃 / 换手 / 潜行 / 交互 / 挖放 / 疾跑，并切换到蛋小黑语音与专属音效
- **蛋小蓝**：把模型切到 `dxlan` 自动激活——角色漂浮移动（待机 / 移动都是漂浮动画，不触发滚动），禁疾跑、蹲下、挖放方块、互动与物品栏，进入 MOBA 模式；**智能平板**（单击左键开关自动连发）：自动锁定 20 格内最近的生物，每 1 秒（随攻速加快）发射一个追踪数码魔方，每发 100% 物理攻击，目标死亡 / 离开范围或释放技能时停火；**引力炸弹**（点按右键，7 秒冷却）：向前水平飞出约 1.6 秒后爆炸（或再次点按右键提前引爆），把 5 格内的生物吸向球心并造成 28 + 50% 法术攻击；**高能激光**（按住右键 ≥0.5 秒，7 秒冷却）：沿视线发射 20 格激光，命中直线上第一个生物造成 25 + 160% 法术攻击，同时引爆场上已有的引力炸弹；**头脑风暴**（按住左键 ≥0.5 秒，15 秒冷却）：向前扔出六边形风暴球，贴地滑行约 6 格或撞到方块 / 生物后展开，展开区域保持 5 秒、每 0.5 秒对范围内生物造成 45 + 50% 法术攻击；**漂浮**：落入水中会浮在水面不会下沉，可在水面漂浮移动；配有蛋小蓝语音与专属音效
- **设置入口**：ModMenu 的「配置」按钮打开统一入口，再进入上面三个面板

作者：WuhuOhGive　·　贡献者：deepseek（AI 协作）

- **滚动音效**：起手音与循环音在同一 tick 叠放，停止/跳跃/撞墙时 0.35 秒淡出
- **跳跃音效**：离地且向上速度 > 0.08 时播放（创造飞行不算）；受伤击退不会误触发
- **受伤音效**：血量下降时从两个文件随机播一个，500ms 冷却
- **滚动撞击**：滚动中把身边生物撞开，不造成伤害，每撞到一个播一次受伤音效
- **滚动免伤**：滚动中免疫伤害
- **挥击持物**：把挥击动画层延长到动画播完，收手时物品不会突然跳回手上
- **游戏内设置**：**按键绑定**里注册了「蛋仔模组 → 打开设置」（默认 F9），三个页签覆盖音效 / 碰撞 / 其他，改完即时生效
- 当疾跑动画是**跑步**时，滚动音效、撞击、免伤全部关闭；跳跃和受伤音效照常
- **移动端 / FCL 兼容**：内置 MMD Skin 的原生引擎包含 Android arm64 / amd64 与 Windows / Linux / macOS 全部平台；在 FCL、Pojav 等安卓启动器上，模组语音与音效（滚动 / 跳跃 / 受伤 / 撞击、苏语音、魔鬼蛋、蛋小黑、蛋小蓝、选卡）预编码为 Ogg 并注册到 `assets/eggymod/sounds.json`，直接交给 Minecraft 自身的 `SoundManager` / `SoundEngine` 播放（与原版音效完全同一条音频链路，避免移动端自建 OpenAL/Java Sound 桥接导致的爆音失真）；`config/eggymod/audio_backend.txt` 可写 `vanilla` / `java` / `openal` 切换后端，桌面端仍默认 Java Sound

## 安装

把 `eggymod-2.4.3.jar` 丢进 `mods/`，并删掉独立的 `suvoice-1.0.0.jar` / `bomber-1.0.0.jar`
以及 `mmdskin-*.jar`（`build.py --deploy` 会自动把它们挪到 `out/removed_rollsound/` 和
`out/removed_mmdskin/`）。**唯一硬性前置是 Fabric API**（`"fabric-api": "*"`），缺了 Fabric 会在启动时
直接报缺依赖。Cloth Config 也已内置在这个 jar 里（见下），不用单独安装。

- **MmdSkin 已内置**：`third_party/mmdskin-fabric-1.0.5-1.20.1-universal.jar`（MIT，作者 shiroha233 等）
  的类、`assets/mmdskin`、mixin 配置/refmap 以及全部平台的原生引擎（`natives/android-arm64/libmmd_engine.so`、`libc++_shared.so`、`natives/windows-x64/mmd_engine.dll` 等）在构建时原样并入本 jar
  （`build.py` 的 `merge_mmdskin`）。`fabric.mod.json` 里 `"breaks": {"mmdskin": "*"}` 会阻止和独立版同时加载
  （同名类和 Mixin 重复会崩）。入口仍用原来的 `3d-skin/EntityPlayer/<模型>`、`config/mmdskin`、MmdSkin 自己的
  模型选择界面和按键。
- 原生引擎打包了上游发行的全部平台（Windows x64/arm64、Linux x64/arm64/loongarch64/riscv64、macOS x64/arm64、Android arm64/amd64，含 Android 的 `libc++_shared.so`）；MmdSkin 自己的所有类
  （包括 Cloth Config 设置界面 `ModConfigScreen`、`MobReplacementListEntry`、`MobReplacementModelPickerScreen`）
  都原样并入，没有占位替换。
- **Cloth Config v11 已内置**（`third_party/cloth-config-11.1.136-fabric.jar`，LGPL-3.0）：`build.py` 的
  `bundle_cloth_config()` 把它原样放进本 jar 的 `META-INF/jars/`，`fabric.mod.json` 用 Fabric 标准的
  jar-in-jar（`"jars"`）声明，并在 `depends` 里写 `"cloth-config": ">=11.0.0"`。Fabric 把它当独立模组
  `cloth-config`（`provides: cloth-config2`）加载，它自带的 access widener 和内嵌的 `basic-math` 照常生效；
  其它依赖 Cloth Config 的模组（例如 mcpitanlib 内嵌的 11.1.118）也会满足于内置的 11.1.136。这样
  MmdSkin 配置轮盘里的“模组设置”打开的是完整的 Cloth Config 设置页（渲染 / 性能 / 卡通渲染 / 物理 / 调试 / VR /
  生物替换），不再是点了直接返回的占位。模组列表里会同时出现 eggymod 和 Cloth Config；**不要再单独放
  `cloth-config-*.jar`**（`build.py --deploy` 会自动把它挪到 `out/removed_clothconfig/`）。上游 jar 原样保留，
  LGPL 许可文件 `LICENSE.md` 随嵌套 jar 一起在包里。
- 两个入口点：主入口 `EggyModMain`（调用内置 MmdSkin 的 `MmdSkinFabric.onInitialize`）和客户端入口
  `EggyMod`（开头调用内置 `MmdSkinFabricClient.onInitializeClient`）；`fabric.mod.json` 额外声明了
  `mmdskin-fabric.mixins.json` 与 `mmdskin-maid.mixins.json`。`GameRefs.mmdskinPresent()` 改为
  “独立 mod 已加载 **或** 内置类存在”，启动行会打印 `mmdskin=1.0.5 (bundled)`。
- **模型已内置（仅成品 jar）**：模型文件（`mgd`、`dxhei`、`dxlan`、`su00`、`su01`、`su02` 的 `.pmx`、`.vmd` 与贴图）因版权原因**不随本仓库公开**：
  `eggymod/bundled_models/` 与 `eggymod/3d-skin/` 已加入 `.gitignore`，仓库里只有构建脚本；自行构建前需先在本地
  `eggymod/bundled_models/<模型>/` 放好模型（可在根目录跑 `python sync_bundled_models.py` 从已解包的游戏目录同步）。
  成品 jar 仍内置全部模型：`bundled_models/<模型>/`（共 98 个文件 18.6 MB）由 `build.py` 的 `bundle_models()` 打进 jar 的
  `assets/eggymod/models/` 并生成 `index.txt`（首行是内容戳）。
  客户端入口 `EggyMod.onInitializeClient()` 第一件事就是 `BundledModels.install()`：在 MmdSkin 初始化扫描
  `3d-skin/EntityPlayer` 之前，把缺的/过期的模型解包到 `<游戏目录>/3d-skin/EntityPlayer/<模型>/`，所以全新
  实例只放这一个 jar 就有全部模型，也不会再触发 MmdSkin 首次启动联网下载 `3d-skin.zip`。每个解包出来的模型
  目录里有 `.eggymod_bundled` 标记文件，内容与内容戳相同时整个目录跳过（重启不重写，本地对模型的微调保留）；
  内置模型有改动（内容戳变化）才会覆盖内置文件。游戏里仍用 MmdSkin 自己的轮盘选模型，路径、`config/mmdskin`
  配置都不变。重新转换模型（`deploy_mgd_model.py` / `deploy_t2_model.py`）后在仓库根目录跑
  `python sync_bundled_models.py` 把实例里的模型同步回 `bundled_models/`，再 `python build.py`。
- **许可与第三方声明**：
  - **MMD Skin 1.0.5（MIT）**：上游 [shiroha-233/MC-MMD-rust](https://github.com/shiroha-233/MC-MMD-rust)（tag `v1.0.5-1.20.1`，`Copyright (c) 2026 shiroha`）。本模组把上游 jar 的类、`assets/mmdskin`、mixin 配置/refmap 与全平台原生引擎（Windows / Linux / macOS / Android）合并进单 jar（Fabric 入口 `EggyModMain`/`EggyMod` 启动内置的 `MmdSkinFabric`/`MmdSkinFabricClient`），其余内容未修改，并完整保留上游提供的各平台原生库（含 Android arm64/amd64，供 FCL 等移动端启动器加载）。MIT 许可与修改说明在 jar 内 `META-INF/LICENSE-mmdskin.txt`，上游列出的第三方依赖声明原文在 `META-INF/THIRD_PARTY_LICENSES-mmdskin.txt`。
  - **Cloth Config 11.1.136（LGPL-3.0）**：上游 [shedaniel/ClothConfig](https://github.com/shedaniel/ClothConfig)（`v11` 分支）。原始 jar 未经修改，按 Fabric jar-in-jar 放在 `META-INF/jars/cloth-config-11.1.136-fabric.jar`，LGPL 全文 `LICENSE.md` 随嵌套 jar 分发；修改说明（无）、对应源码与替换方式见 jar 内 `META-INF/LICENSE-clothconfig.txt`。
  - 根目录 `THIRD_PARTY_NOTICES.md` 汇总了全部第三方组件、版本、修改说明与源码获取方式。

ModMenu 可选：装了会在模组列表里多一个「配置」按钮（打开统一设置入口）。

构建：`python build.py`（或 `--deploy`）。suvoice 源码已并入 `src/com/su/suvoice/`；炸弹仍由
`../bomber` 的 Gradle/Loom 构建出 intermediary jar，`build.py` 自动把它的类与资源并进本 jar
（缺失时会尝试运行 `../bomber/build.bat`）。

## 设置界面

入口：

- **选项 → 控制 → 按键绑定 → 蛋仔模组 → 打开设置**（默认 **F9**，可以改成任何键）；语音面板默认 **F10**（苏语音 / 魔鬼蛋语音 / 蛋小黑语音 / 蛋小蓝语音 四套）、炸弹面板默认 **F8**
- 模组列表里本模组那一行的「配置」按钮（装了 ModMenu 才有）：打开统一入口，可进入上述三个面板
- `config/eggymod.properties` / `config/suvoice.properties` / `config/bomber.properties` 里手改，重开游戏生效

Esc 或「完成」关闭（关闭时整份写回 `config/eggymod.properties`）。

| 页签 | 内容 |
|---|---|
| 音效 | 总音量、五类音效各自的开关与音量、只在着地时发声、起步立即叠播循环 |
| 碰撞 | 滚动撞击开关、撞击力度、弹开偏角、撞击冷却、判定半径/高度、滚动免伤、无敌帧 |
| 其他 | 疾跑动画判定（自动/滚动/跑步）、挥击保持与时长、TACZ 持枪适配、受伤音效冷却、续滚间隔、最小位移、调试日志 |
| 物品 | TACZ 持枪姿势开关、朝向 X/Y/Z、物品大小、位移 X/Y/Z（跟手一起动） |

- 所有项都是**即时生效**的：音效状态机和撞击循环每 tick 读的就是这些静态字段。
- 音量滑块**松手后**会用当前音量试听一次；把开关从关拨到开也会试听。
- 除了 `open_key`（下次启动才注册），所有项都即时生效。
- 「恢复默认」把内存里的值全部还原，再关掉界面就会写进文件。
- 热键是真正的按键绑定：撞键就在「按键绑定」里改，会被存进 `options.txt`。
  `open_key` 只是**首次注册时**的默认值（GLFW 键码，`298` = F9、`300` = F11，`0` = 不注册）。

界面本身也是用 intermediary 桩类编译的（`stub/net/minecraft/class_437.java` 等），
不依赖 yarn、不依赖 Mixin，和模组其它部分一个路子。`check_links.py` 会把编译产物里
每个 `net/minecraft/*` 引用拿去和 `mappings.tiny` 对一遍，名字或描述符写错会直接报出来：

```
python check_links.py build/classes
```

## 配置文件

`config/eggymod.properties`，启动时读取一次；进游戏用设置界面改更方便，文件由界面整体重写：

| 键 | 默认 | 说明 |
|---|---|---|
| `volume` | `0.85` | 总音量 0.0 – 1.0 |
| `start_sound` | `true` | 滚动起手音开关 |
| `loop_sound` | `true` | 滚动循环音开关 |
| `start_volume` | `1.0` | 起手音音量（乘在总音量上） |
| `loop_volume` | `1.0` | 循环音音量 |
| `jump_volume` | `1.0` | 跳跃音效音量 |
| `hurt_volume` | `1.0` | 受伤音效音量 |
| `hit_volume` | `1.0` | 撞击音效音量 |
| `ground_only` | `true` | 不在地面时不播滚动音 |
| `min_step_per_tick` | `0.05` | 低于此水平位移视为撞墙 |
| `overlap_start_loop` | `true` | 起手音与循环音同时开始 |
| `jump_sound` | `true` | 起跳音效 |
| `hurt_sound` | `true` | 受伤音效 |
| `hurt_cooldown_ms` | `500` | 两次受伤音效的最小间隔 |
| `jump_suppress_after_hurt_ms` | `300` | 受伤后这段时间不判定起跳（防击退误触发） |
| `resume_without_start_ms` | `900` | 短跳落地不重播起手音 |
| `sprint_style` | `auto` | `auto` 跟随 animations.json；`roll`/`run` 强制指定 |
| `roll_combat` | `true` | 滚动撞击与免伤总开关 |
| `hit_radius` | `0.72` | 撞击半径（格） |
| `hit_height` | `1.35` | 撞击高度（格） |
| `knockback_strength` | `0.7` | 击退强度，原版约 0.4 |
| `knockback_cooldown_ms` | `400` | 同一生物两次被撞的间隔 |
| `knockback_spread_degrees` | `32` | 击退方向相对滚动方向左右偏转的角度 |
| `hit_sound` | `true` | 撞击时播放受伤音效，每撞到一个播一次 |
| `roll_immune` | `true` | 滚动时免疫伤害 |
| `roll_invulnerable_frames` | `20` | 滚动时写入的无敌帧（11–20，20 为原版上限） |
| `swing_hold` | `true` | 把挥击动画层延长到动画播完，物品不再在收手时脱手 |
| `swing_hold_ms` | `900` | 延长的毫秒数，略大于 24 帧（0.8 秒）的挥击动画 |
| `tacz_compat` | `true` | 装 TACZ 时持枪让路：关掉挥击保持，瞄准/换弹/拔枪时停滚动音与撞击 |
| `tacz_pose` | `true` | 用 MmdSkin 叠加层摆持枪/瞄准姿势（面板「物品」页） |
| `cfg_rev` | `1` | 配置语义版本；旧文件没有这个键时，位置偏移会被丢弃（见下文） |
| `item_rot_x` | `0` | 手持物品绕 X 的修正角（度），按物品 id 生效 |
| `item_rot_y` | `-35` | 手持物品绕 Y 的修正角（度），左右偏 |
| `item_rot_z` | `0` | 手持物品绕 Z 的修正角（度），滚转 |
| `item_scale` | `1.5` | 手持物品的大小倍率（0.2–3.0，模型级，所有物品共用） |
| `item_off_x` | `0` | 手的前后位移（格，-1–1），烘进 vmd 的 右腕 position |
| `item_off_y` | `0` | 手的上下位移（格） |
| `item_off_z` | `0` | 手的左右位移（格） |
| `debug_log` | `true` | 输出滚动撞击的诊断日志 |
| `open_key` | `298` | 按键绑定首次注册时的默认键（GLFW：298 = F9，300 = F11，0 = 不注册） |

撞击盒默认值按模型顶点包围盒（21.25 × 21.51 × 18.20 MMD 单位）和 1/16 缩放推算：
宽约 1.34 格、高约 1.33 格。模型缩放不同就调 `hit_radius` / `hit_height`。

击退方向不是单纯的“远离玩家”，而是以**滚动方向**为基准左右偏 `knockback_spread_degrees`：
生物在玩家右手边就往右前飞，在左手边就往左前飞，正中间则左右交替，一排怪会被扇开。
滚动方向取每 tick 的实际位移，位移过小时退回视线朝向。注意原版 `takeKnockback` 是**减去**
传入的向量，所以代码里传的是目标方向的反向。

撞击音效与受伤音效共用 `hurt0.wav` / `hurt1.wav`，但**不受** `hurt_cooldown_ms` 限制：
每撞到一个生物就播一次，同一 tick 撞到多个会同时响（每个音效文件预载两份，互不打断）。
同一只生物 400ms 内只算一次撞击，所以贴着怪滚也不会连续爆音。

## 疾跑姿势怎么判断

`sprint_style=auto` 时读取 `3d-skin/EntityPlayer/<模型>/animations.json` 里的 `sprint` 值：
`roll.vmd` → 滚动模式，`run.vmd` → 跑步模式。按目录名排序取第一个有 `sprint` 的模型。

这个选项**只负责判定，不负责换动画**——真正播哪个 vmd 由 MmdSkin 决定。三个模型现在都是
`roll.vmd`，所以「自动」和「强制滚动」等价；只有「强制跑步」会立刻关掉滚动音效、撞击和免伤。
设置界面按钮上直接写着判定结果（`自动 → 滚动`），改完下一 tick 就生效，不用重启。

用 `..\set_sprint_style.py` 改 `animations.json` 才需要重启：模组按会话缓存文件内容，
游戏运行时改文件它读不到（而且游戏内「动画映射」保存会把旧值写回去）。

## 替换音频

把同名文件放进 `config/eggymod/`，优先于 jar 内置的：

```
config/eggymod/roll_start.wav
config/eggymod/roll_loop.wav
config/eggymod/jump.wav
config/eggymod/hurt0.wav
config/eggymod/hurt1.wav
```

16-bit PCM WAV 最稳；循环文件首尾归零，接缝才听不出来。

## 挥击时物品为什么不再脱手

MmdSkin 用 `LivingEntity.handSwinging` 决定第 1 层（挥击层）要不要留着，而游戏只让这个
标志保持 **6 tick（0.3 秒）**，之后就把整层淡出。挥击动画有 24 帧（0.8 秒），于是动画
放到一半层就被拆了：

- 网格（手）按 0.25 秒混合回待机
- `GetRightHandMat` 是**瞬间**跳回待机姿势的（物品就画在这个矩阵上）

结果是手还在收，物品已经回到手上。原生引擎实测（`nat/T20.java`）：层在半途拆掉时，
矩阵与手部顶点相差 **8.4 单位（约半格）**，并持续整个淡出过程；而当动画播完、
姿势回到待机后再拆层，差值只有 0.99（模型本身的表面偏移），完全看不出来。

`SwingHold` 因此在挥击开始后把 `handSwinging` 继续写回 true，直到 `swing_hold_ms`（默认
900ms，比 0.8 秒的动画多一点余量）才放手，层拆掉时手正好在待机姿势。挥击层本身是循环
播放的，连续攻击时动画会自然接上。

需要注意：这段逻辑假设挥击动画是我们生成的那套 24 帧版本。如果换回原厂 1.5 秒的
`swingRight.vmd`，把 `swing_hold_ms` 调到 `1500`，否则同样会切在半途。

## 去掉 MmdSkin 的过渡动画（模型变扁）

MmdSkin 1.0.5 每次换动画都会向原生引擎要 **0.25 秒的交叉淡入**（`AnimationStateManager`
的层 0/1/2、`MmdSkinRendererPlayerHelper`、女仆桥接全都是 `transitionAnim(..., 0.25f)`）。
淡入期间原生引擎会把两段动画的骨骼轨道线性混合，而本模型的各段 VMD 骨骼集合并不相同
（`idle1` 67 根、`moba_idle` 39 根、`moba_attack1` 51 根……），混合时骨骼矩阵被压扁，
模型就"变扁"一下。

- `MmdTransitionMixin` 挂在 `BaseModelInstance.transitionAnim(JJF)V` 上，用
  `@ModifyVariable` 把 fade 参数固定为 `0`——所有 Java 侧过渡都汇到这一个方法再进原生
  `TransitionLayerTo`，一处改掉全部层、包括 MmdSkin 自己的换动画。
- 原生引擎实测（`nat/T21.java`、`nat/T22.java`）：`TransitionLayerTo(..., 0f)` 就是立即
  切换（下一帧已是新动画），层清空（anim=0）同样立即生效；0.25 秒淡入在骨骼集合不同的
  动画之间能看到包围盒明显收缩（如 `moba_idle → moba_attack1` 宽度 21→15）。
- `AnimHold` / `TaczHold` 里的 `transitionAnim` 调用也一律 `FADE = 0`：切待机/走路、潜行
  的 walk↔sneak_idle、扔炸弹起手与收尾、TACZ 持枪姿势全部硬切。
- 扔炸弹的衔接改为「播到最后一帧的那一 tick 再切」：不再提前 260ms 淡入，一次性 clip
  完整播完才接下一发（排队）或回到待机/走路，因此没有过渡也不会截掉收尾动作。

## 原理与限制

模组锁定 1.20.1，所有游戏成员按 **intermediary** 名字反射绑定，编译时不需要 Minecraft jar：

| 游戏成员 | intermediary |
|---|---|
| `MinecraftClient.getInstance()` | `class_310.method_1551` |
| `MinecraftClient.player` / `.world` | `class_310.field_1724` / `field_1687` |
| `Entity.isSprinting()` / `.isOnGround()` | `class_1297.method_5624` / `method_24828` |
| `Entity.getX()` / `.getY()` / `.getZ()` | `class_1297.method_23317` / `method_23318` / `method_23321` |
| `Entity.getVelocity().y` | `class_1297.method_18798` + `class_243.field_1351` |
| `LivingEntity.getHealth()` | `class_1309.method_6032` |
| `PlayerAbilities.flying` | `class_746.method_31549` + `class_1656.field_7479` |
| `MinecraftServer.getPlayerManager()` | `class_1132.method_3760` |
| `PlayerManager.getPlayerList()` | `class_3324.method_14571` |
| `World.getOtherEntities(Entity, Box)` | `class_1937.method_8335` |
| `LivingEntity.takeKnockback(DDD)` | `class_1309.method_6005` |
| `Entity.timeUntilRegen` | `class_1297.field_6008` |

- 音效走 JDK 的 Java Sound，不经过 Minecraft 的 OpenAL，所以不需要 sound event、资源包或 mixin
- tick 回调通过 `java.lang.reflect.Proxy` 注册，不依赖 Fabric API 的编译期 API
- **滚动撞击和免伤跑在集成服务器上**，因此只对单人游戏有效；连别人的服务器时客户端改不了服务端
- 万一服务端 tick 事件因为别的模组冲突没送达（日志会写
  `server tick event is silent`），客户端 tick 会通过 `MinecraftServer.execute` 把同样的工作
  丢回服务端线程，功能不依赖那个事件
- 免伤用无敌帧实现，所以滚动期间**所有**伤害都会被挡掉（包括火焰、摔落），把
  `roll_combat=false` 或 `roll_invulnerable_frames=0` 可关闭

任何绑定失败都会打印 `[EggyMod] ...` 并跳过对应功能，不会崩游戏。

## TACZ（枪械）兼容

装 TACZ 时自动生效（`tacz_compat`，其他页可关）。全部走反射，没装 TACZ 就是零开销；
启动行会写 `tacz=<版本>` 或 `tacz=absent`。

- **持枪时不再延长挥击**：TACZ 每开一枪都会挥手，而 `swing_hold` 会把 `handSwinging` 拽住
  900ms，两者叠加就是手一直举着不落。主手是 TACZ 枪时挥击保持直接让路。
- **瞄准 / 换弹 / 拔枪时停滚动音与撞击**：这三个状态 TACZ 会取消疾跑，但我们的状态机要晚一
  两 tick 才知道，否则会多响一声、多撞一次。读到 `IGunOperator` 的同步状态就让路。
- 调试日志里状态一变就打一行：`tacz gun aim` / `gun reload` / `gun draw` / `gun idle` /
  `no gun`，用来确认它真的在读，而不是"看起来没反应"。

### 拿着枪点左键挖不动方块

不是创造模式的问题，也不是本模组：TACZ 的 `ClientPreventGunClick` 在主手物品是 `IGun` 时
把左键事件直接 `setCanceled(true)`（左键被它当扳机用），所以**单点一下**既不开枪也不挖方块。
三条出路：

- 换到任意非枪物品（空手也行），立刻恢复
- 按住 TACZ 的 **「持械时互动」**（默认 `O`，按键绑定里可改）再点，事件不拦截，等价于原版左键
- 按住左键不放：TACZ 只拦 `startAttack`（按下那一下），持续挖掘走的是 `continueAttack`，
  另一个注入点只改了挥手返回值，方块照挖

排查用：开 `debug_log` 后每次按下左键，如果这次点击注定没用，日志会写一行
`click blocked: <原因>, hand=<主手物品>`，原因只会是 `cursor is not grabbed` /
`gun in hand, TACZ cancels the click` / `an item is being used` / `riding an entity`。

### 持枪姿势（`tacz_pose`）

拿枪时手臂抬到持枪位，瞄准时换成瞄准位。姿势来自模型目录下的
`anims/tacz_hold.vmd` 与 `anims/tacz_aim.vmd`，用 `gen_hold_pose.py` 生成。

**为什么不能靠 MmdSkin 自己播**：它的道具动画只有
`itemActive_<物品>_<手>_<using|swinging>.vmd` 两个触发点，而 TACZ 右键瞄准走自己的状态机，
从不调 `startUsingItem()`，所以 `using` 那条永远不会触发。它每帧还会主动清掉第一层
（`updateLayer1Animation`：`using`/`swinging`/`hurtTime` 全为假就清）。

**我们怎么接管这一层**：`updateLayer1Animation` 只有在 `stateLayers[1] != Idle` 时才清。
所以把状态槽留在 `Idle`、同时把 `layerAnimationKeys[1]` 指向自己的 clip，MmdSkin 就会走进
"没事可做"那条分支，而 native 那边继续播我们启动的动画。层 0（走/跑/跳）和层 2（潜行）照
常更新，所以姿势是叠加的，不是替换。

那个「状态是 Idle、key 却不是 null」的不一致是**故意**的，别去"修"：把槽改成 `ItemRight`
反而会让 MmdSkin 下一帧把层清掉，姿势变成 20 Hz 闪烁。

### 手持物品的朝向（`item_rot_x/y/z`）

这一组不是枪专用的：键里带的是**当前手持物品的 id**，写谁就只影响谁。它之所以存在，是因为
持枪姿势把手臂抬起来之后，枪的朝向不跟着走 —— MmdSkin 渲染手里的物品时自己拼了一套变换：
手骨矩阵，然后固定的 `rotateX(90°)`、`rotateY(180°)`、10 倍缩放，最后才交给原版 item renderer。
我们转的是 `右腕`，所以模型继承的是**腕**的朝向而不是手臂的朝向，抬平之后枪口就朝下了。

MmdSkin 留了一个口子：模型目录下 `model.properties` 里的
`<物品id>_<Right|Left>_<idle|using|swinging>_<x|y|z>`（单位度），
由 `ItemRenderHelper.applyConfiguredRotation` 在它自己那套固定旋转**之后**应用 —— 正好是修正
的位置。`TaczHold.pushItemAngles` 直接把这三个值写进 `ManagedModel.properties`（公开字段），
不落地成文件：面板「物品」页的滑条一动，下一帧就生效，不用重进世界。

- 物品 id 是 translation key 去掉命名空间：`item.tacz.modern_kinetic_gun` → `tacz.modern_kinetic_gun`
- 六个键（左右手 × idle/using/swinging）写同一个值：TACZ 平时只报 `idle`，但每开一枪
  `handSwinging` 会闪一下，只写 `idle` 的话那几帧枪会弹回原样
- 姿势开关关掉时这三个值会被写回 0，否则物品会保留上一次的角度
- **X 抬 / Y 左右偏 / Z 滚转**，默认 `0 / -35 / 0` 是在 su00 配合 TACZ 实测出来的，
  枪管与手臂齐平；换个手腕朝向不同的模型还得重调，滑条就是干这个的

### 物品大小与位移（`item_scale` / `item_off_x/y/z`）

**大小**走的是 MmdSkin 自己的每模型配置：`PlayerModelRenderCoordinator` 每帧读
`ModelConfigData.heldItemScale`，当成 `10 * scale` 传给物品渲染器。注意 `ModelConfigManager
.getConfig()` 返回的是 **copy**，改它没用 —— `TaczHold` 反射拿 `cache` 这个 Map，直接改缓存
里那个实例，才是下一帧真正读到的对象。这个字段不落盘，值由本模组的 `item_scale` 提供，
所以每次启动都会重新推一次。

它是**模型级**的：一个数字同时管枪、剑和方块，这是 MmdSkin 的设计，不是漏。也正因为如此，
`pushItemScale` 放在「手里是不是枪」的判断之前 —— 拿着别的物品也能调。

**位移**没有别的口子：`ItemRenderHelper` 拼变换时只有 `handMatrix * rotateX(90) *
rotateY(180) * <配置旋转> * scale`，一行 translate 都没有。唯一能动的就是 `右腕` 骨骼本身，
所以偏移写进 VMD 的 **position 通道**，手和手里的东西一起走：

- 面板单位是「格」，内部乘 `16/10` 换成 MMD 单位（模型 16 单位 = 1 格，MmdSkin 再放大 10 倍）
- 拖动时不会立刻写盘：值稳定 10 tick（0.5 秒）后才重写 `anims/tacz_hold.vmd` 和
  `tacz_aim.vmd`，然后 `AnimationLibrary.invalidate()` 丢掉旧 handle 让 MmdSkin 重读
- 写完后把 `appliedKey` 清空，下一 tick 用新 handle 重新 `transitionAnim`；不清的话播的
  还是内存里那份旧 clip
- 进世界第一次拿枪会先读一次文件里现有的 position，跟配置一致就不动它（不白清一次动画库）
- position 是**骨骼局部坐标**，会跟着手臂姿态转 —— 拖的时候看方向，别看名字
- 生效范围是**正在播我们 clip 的时候**，也就是 TACZ 的持枪/瞄准姿势；走原版动作的物品不受影响
- `cfg_rev` 是配置语义版本：位置从「挪枪」改成「推手腕」时升到 1（旧文件的位置值丢弃），
  键名从 `tacz_gun_*` 改成 `item_*` 时升到 2（旧键名照样能读出来）。关一次面板就写出当前版本

**已知限制**：

- 全部走反射（`ClientRenderRuntime` → `ModelRepository.loadedModels()` → `ManagedModel`），
  MmdSkin 升级改名就失效；`check_tacz.py` 会对真实 jar 校验这 43 个目标，失效时先跑它
- TACZ 所有枪共用一个物品 id（`tacz:modern_kinetic_gun`，枪种在 NBT 里），所以只有一套通用
  姿势；要按枪种区分得读 NBT，工作量另算
- 模型的手臂只有一根 `右腕`（没有肘），手只能落在以腕为球心、臂长为半径的球面上，所以手臂
  一定是直的；`gen_hold_pose.py` 里的目标点是往球面上投影后的结果
- 姿势好不好看只能进游戏看，离线只能验证"触发的是哪段动画"

## 构建

```
python build.py            # -> dist/eggymod-2.4.3.jar
python build.py --deploy   # 同时复制到主实例 1.20.1-Fabric2-2/mods/，并移走旧的 rollsound jar
```

`--deploy` 只写主实例（`GAME_DIRS` 里只留这一条）。`1.20.1-Fabric-test` 没装 MmdSkin，
而本模组硬依赖它，部署过去只会换来「缺少依赖」启动失败。

构建输入：`src/`（含 suvoice）、`third_party/mmdskin-fabric-1.0.5-1.20.1-universal.jar`（内置 MmdSkin）、
`third_party/cloth-config-11.1.136-fabric.jar`（jar-in-jar 内置 Cloth Config）、
`bundled_models/`（内置模型）、`res/`，以及 `../bomber/build/libs/bomber-1.0.0.jar`。
模型更新流程：`python deploy_mgd_model.py` / `python deploy_t2_model.py`（部署到实例）→
`python sync_bundled_models.py`（实例 → `eggymod/bundled_models/`）→
`cd eggymod && python build.py --deploy`。只改 `bundled_models/` 里的文件再 build 也可以，内容戳会自动变。

需要 JDK 17+ 的 `javac`。源码在 `src/com/su/eggymod/`，游戏类的编译期桩在 `stub/net/minecraft/`。

两个自检脚本（都不需要启动游戏）：

```
python check_links.py build/classes   # 编译产物里每个 net/minecraft 引用都对一遍 mappings.tiny
cd tmp_gui && javac -d classes $(find net -name "*.java") GuiSim.java ../src/com/su/eggymod/*.java
java -cp classes sim.GuiSim           # 假 GUI 类驱动真实 ConfigScreen：布局、开关、滑块、保存
cd tmp_sim && java -cp classes Sim    # 假客户端/假服务端跑音效状态机、撞击、持枪让路、分层姿势
python check_tacz.py                  # TACZ 兼容层 + MmdSkin 分层接口，40 个反射目标对真实 jar 校验
python ../gen_hold_pose.py            # 重新生成 anims/tacz_hold.vmd 与 tacz_aim.vmd
```
