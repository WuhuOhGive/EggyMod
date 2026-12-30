# 蛋仔模组 / EggyMod 2.4.5 · Forge 1.20.1 整合版

一个 jar 包含全部内容：蛋仔本体（滚动音效 / 翻滚撞击与免伤 / 动画接管 / 持枪与物品微调）、
爆破师苏语音、炸弹（大招炸弹与跟踪炸弹）、魔鬼蛋（`mgd` 模型与四技能）、蛋小黑（`dxhei` 模型与四技能）、蛋小蓝（`dxlan` 模型与漂浮玩法），
并内置 MMD Skin 1.0.5（Forge，MIT）、Cloth Config 11.1.165（Forge，LGPL-3.0）以及
`mgd` / `dxhei` / `dxlan` / `su00` / `su01` / `su02` / `su00moba` / `su01moba` / `su02moba` 九个模型，**只需这一个 jar**（外加 Forge 本身），不再需要单独安装前置。

作者：WuhuOhGive　·　贡献者：deepseek（AI 协作）

## 功能

- **滚动音效**：起手音与循环音在同一 tick 叠放，停止/跳跃/撞墙时 0.35 秒淡出
- **跳跃 / 受伤 / 撞击语音**：苏语音独立开关、音量（最高 200%）、概率与最小间隔
- **滚动撞击与免伤**：滚动中把身边生物撞开（不伤害），滚动中免疫伤害
- **持枪姿势与物品微调**：朝向 / 大小 / 位移写进模型配置
- **炸弹**：大招炸弹（抛弧线，撞方块即爆，3 技能伤害 30 + 100% 物理攻击，不自伤、无限使用）、跟踪炸弹（追踪最近生物，引爆伤害按普攻 110% 物理攻击）与 1 技能「粘性炸弹」的实体与渲染（实体 id 仍是 `bomber:*`）。背包里不再有炸弹物品（`bomber:bomb` / `tracking_bomb` / `sticky_bomb` 及其配方、创造栏条目已移除），炸弹改由 MOBA 爆破师的技能投掷；仅保留一个内部物品 `bomber:held_bomb` 用于第一/三人称手持渲染，不会出现在背包或创造栏
- **属性与伤害公式**：所有蛋仔角色默认物理攻击 = 法术攻击 = 10（卡牌的「物理攻击 / 法术攻击提高」加在这个总值上），技能伤害 = 固定值 + 比例 × 物理攻击：
  - 魔鬼蛋：普攻 100%、1 技能（炮拳）10 + 60%、2 技能（冲刺）10 + 75%、绝招（过肩摔）25 + 135%
  - 蛋小黑：普攻 100%、1 技能（咸鱼棒）10 + 100%、2 技能（隐身强化咸鱼棒）10 + 155%、绝招（惊吓箱）10 + 100%
  - 蛋小蓝：普攻 100% 物理攻击、1 技能（引力炸弹）28 + 50% 法术攻击、2 技能（高能激光）25 + 160% 法术攻击、3 技能（头脑风暴）每 0.5 秒 45 + 50% 法术攻击
  - 爆破师：普攻（跟踪炸弹引爆）110%、1 技能（粘性炸弹）12 + 75%、3 技能（大招炸弹）30 + 100%
  - 卡牌按「普攻 / 技能」区分的效果（蓄力重击 +140%、光子速击弩每 4 次暴击双倍、夺魂之镰额外伤害与回血等）由各技能按上表标记后生效
- **粘性炸弹（爆破师 1 技能）**：MOBA 爆破师右键单击投掷（冷却 5 秒，受冷却缩减影响，不消耗背包物品）。抛出时播放 `moba_skill1` 动画并略向上向前飞，命中生物即附着（落地或撞墙则消失）；附着后炸弹消失、仅在头顶上方显示正向炸弹标记 `01`（随层数 01→04）、移动速度 -30%，投掷者获得 +30% 攻速，5 秒后爆炸造成 12 + 75% 物理攻击；爆炸前投掷者每对该生物造成一次伤害叠 1 层（标记 01→04，每层让炸弹伤害 +25%，最多 4 层），第 4 层立刻引爆并清除标记
- **魔鬼蛋**：把模型切到 `mgd` 自动激活——右勾拳（点按左键，100% 物理攻击）、炮拳（按住左键 ≥0.5 秒，10 + 60% 物理攻击 + 击退）、冲刺（疾跑键，8 格 / 1.2 秒，10 + 75% 物理攻击）、过肩摔（右键，3 格内最近生物，25 + 135% 物理攻击并钉住）；期间禁用物品栏 / 丢弃 / 换手 / 潜行 / 交互 / 挖放，冲刺减伤 50%，并切换到魔鬼蛋语音与专属音效
- **MOBA 模式**：魔鬼蛋（`mgd`）、蛋小黑（`dxhei`）、蛋小蓝（`dxlan`）以及爆破师的三套 MOBA 版模型（`su00moba` / `su01moba` / `su02moba`，对应原版 / 粉蓝 / 紫绿皮肤，已内置模型文件）激活时处于 MOBA 模式：禁用物品栏，禁止挖方块、放方块、互动、蹲下，不触发滚动（爆破师不禁止疾跑，疾跑照常）；主手仍显示拿着炸弹（第一/三人称均显示，不占背包）。原版 `su00`–`su02` 模型为普通角色，不再进入 MOBA 模式。MOBA 模式下**饱食度始终保持满（20）且隐藏饥饿条**，离开 MOBA 模式后恢复正常。MOBA 模式下**原版快捷栏与经验条隐藏，底部中央改为三个技能指示器槽位**：每个槽位显示技能编号、技能名与状态——冷却中为灰色边框并显示剩余秒数（自下而上的冷却遮罩随倒计时缩短），就绪为金色边框显示「就绪」，正在释放 / 隐身 / 大招持续 / 疾跑中为青色边框显示「生效」或剩余持续秒数；三技能依次为：魔鬼蛋（冲刺 / 过肩摔 / 炮拳）、蛋小黑（咸鱼 / 隐身 / 惊吓箱）、蛋小蓝（引力炸弹 / 高能激光 / 头脑风暴）、爆破师 MOBA（粘性炸弹 / 疾跑 / 大招炸弹）。
- **MOBA 爆破师操作（技能式）**：**左键单击 = 普攻**，自动锁定 20 格内最近的生物并每 0.5 秒投出一颗追踪炸弹（间隔随攻速提高而缩短，最短 0.12 秒；连点左键不会加快频率，目标死亡或超距会自动换目标，无目标则停手）；**右键单击 = 1 技能**粘性炸弹（冷却 5 秒）；**长按左键 ≥0.5 秒 = 3 技能大招炸弹**，每 0.5 秒一颗（同样随攻速缩短间隔），松开左键提前结束，持续满 5 秒后进入 5 秒冷却；**疾跑**：不限制疾跑，按原版疾跑键 + 前进即可正常疾跑（无技能、无冷却，疾跑时循环播放 `moba_skill2` 动画）。大招冷却受冷却缩减影响；卡牌攻速加成同时影响投掷间隔与普攻动画播放速度（各角色的普攻动画随攻速加速或减速）。
- **选卡（仅 MOBA 模式的蛋仔角色生效）**：工作台合成蓝卡券 / 紫卡券 / 彩卡券 / 装备卡券（配方见下）。手里拿着卡券切换为 MOBA 爆破师（`su00moba` / `su01moba` / `su02moba`）、魔鬼蛋（`mgd`）、蛋小黑（`dxhei`）或蛋小蓝（`dxlan`）时，屏幕弹出三张**同品质**随机卡片，鼠标点击选一张（Esc 取消不消耗）；选中的卡只作用于该角色（各角色独立，存档于 `config/eggymod/cards.properties`），并消耗 1 张卡券。已选的卡只在 MOBA 模式生效（从 MOBA 爆破师切回普通 `su00`–`su02` 模型等退出 MOBA 模式期间卡牌效果失效，重新进入 MOBA 模式后立即恢复）。内置首批 19 张卡（蓝卡 4、紫卡 6、彩卡 5、装备卡 4）：暴击为每次攻击触发概率（暴击伤害为原伤害 150%），爆破师 / 蛋小黑 / 魔鬼蛋均为物理攻击角色，普攻指左键空手攻击（爆破师的跟踪炸弹引爆也按普攻计）；卡片效果文字直接印在卡片贴图上。后续新卡只需在 `CardDefs` 加一条定义并把卡片 PNG 放入 `assets/eggymod/textures/cards/`
  - 蓝卡券：纸 + 青金石 + 纸竖排；紫卡券：纸 + 紫水晶碎片 + 纸竖排；彩卡券：青金石 + 钻石 + 紫水晶碎片横排；装备卡券：铁锭 + 纸 + 铁锭竖排
- **选卡音效**：三张卡片弹出时播放弹出音效，点击选中卡片时播放选卡音效（`assets/eggymod/cardsfx/pop.wav`、`select.wav`）
- **蛋仔面板（属性界面）**：按键盘 `=` 键打开。顶部可一键快速切换蛋仔模型（只列出蛋仔模型，中文名显示：魔鬼蛋 / 蛋小黑 / 蛋小蓝 / 爆破师（原版、粉蓝、紫绿）/ 爆破师MOBA（原版、粉蓝、紫绿），当前模型高亮），并可快速打开语音配置、音效配置与蛋仔设置面板；下方实时显示当前激活蛋仔角色的物理攻击、法术攻击、暴击率、暴击伤害、攻击速度、冷却缩减、最大生命、反弹比例、跳跃高度，以及已选卡牌（缩略图、品质色、名称与效果描述，滚轮滚动；Esc 关闭）
- **伤害飘字**：对生物造成伤害时在该生物头顶弹出伤害数字（暴击为橙色放大显示，约 0.95 秒内上浮淡出，只对造成伤害的玩家自己可见）
- **普攻扫击**：空手普攻挥击期间（挥击前摇窗口内）普攻范围（身前 3 格、120° 扇区）持续判定，生物每次从范围外**进入**范围的那一瞬间立即受到一次普攻伤害并清空受击无敌帧；快速转身让同一生物反复进出扇区即可多次命中
- **蛋小黑**：把模型切到 `dxhei` 自动激活——咸鱼棒（点按左键，10 + 100% 物理攻击 + 小击退）、惊吓箱（按住左键 ≥0.5 秒，6 秒冷却，3 格内生物 10 + 100% 物理攻击并 2 秒停止攻击、背离箱子走）、投掷咸鱼（点按右键，10 + 100% 物理攻击，3 秒冷却）、隐身（按住右键 ≥0.5 秒，10 秒模型消失、移动速度 +30% 且无法被生物发现，隐身中左键为强化咸鱼棒 10 + 155% 物理攻击并在落点范围击退，任何攻击立刻解隐，结束后冷却 5 秒）；期间禁用物品栏 / 丢弃 / 换手 / 潜行 / 交互 / 挖放 / 疾跑，并切换到蛋小黑语音
- **蛋小蓝**：把模型切到 `dxlan` 自动激活——角色漂浮移动（待机 / 移动都是漂浮动画，不触发滚动），禁疾跑、蹲下、挖放、互动与物品栏，进入 MOBA 模式；智能平板（单击左键开关自动连发，自动锁定 20 格内最近生物，每 1 秒随攻速加快发射追踪数码魔方，100% 物理攻击）；引力炸弹（点按右键，7 秒冷却，飞出约 1.6 秒后爆炸或再次点按提前引爆，5 格内吸引并造成 28 + 50% 法术攻击）；高能激光（按住右键 ≥0.5 秒，7 秒冷却，20 格直线命中首个生物 25 + 160% 法术攻击并同时引爆引力炸弹）；头脑风暴（按住左键 ≥0.5 秒，15 秒冷却，滑行约 6 格或撞到物体后展开，5 秒内每 0.5 秒对 5 格内生物造成 45 + 50% 法术攻击）；落入水中会浮在水面不下沉；并切换到蛋小蓝语音与专属音效
- **语音设置**：F10 面板顶部可在「苏语音 / 魔鬼蛋语音 / 蛋小黑语音 / 蛋小蓝语音」间切换，切到对应模型时自动选中该角色的语音页
- 疾跑动画是**跑步**时滚动音效/撞击/免伤关闭；跳跃和受伤语音照常
- **移动端 / FCL 兼容**：内置 MMD Skin 的原生引擎包含 Android arm64 / amd64 与 Windows / Linux / macOS 全部平台；在 FCL、Pojav 等安卓启动器上，模组语音与音效（滚动 / 跳跃 / 受伤 / 撞击、苏语音、魔鬼蛋、蛋小黑、蛋小蓝、选卡）预编码为 Ogg 并注册到 `assets/eggymod/sounds.json`，直接交给 Minecraft 自身的 `SoundManager` / `SoundEngine` 播放（与原版音效完全同一条音频链路，避免移动端自建 OpenAL/Java Sound 桥接导致的爆音失真）；`config/eggymod/audio_backend.txt` 可写 `vanilla` / `java` / `openal` 切换后端，桌面端仍默认 Java Sound

## 安装

1. 把 `dist/eggymod-forge-2.4.5.jar` 放进 `versions/1.20.1-Forge2-2/mods/`
   （部署脚本会移除旧的 `eggymod-forge-*.jar`，以及已内置的独立 `mmdskin-forge-*.jar`、`cloth-config-*.jar`）
2. 首次启动时模组会自动把 jar 内的五个模型解包到游戏根目录 `3d-skin/EntityPlayer/<模型名>/`
   （目录内 `.eggymod_bundled` 记录内容戳，内容没变就不重复解包，也不会覆盖本地微调）
3. 配置：`config/eggymod.properties`、`config/suvoice.properties`、`config/bomber.properties`、`config/MmdSkin/`；
   按 F9 / F10 / F8 或从模组「配置」按钮进入统一设置面板

## 按键

| 键 | 功能 |
| --- | --- |
| F9 | 蛋仔本体设置（可改键） |
| F10 | 语音设置：苏语音 / 魔鬼蛋语音 / 蛋小黑语音 / 蛋小蓝语音（可改键） |
| F8 | 炸弹设置面板（可改键） |
| `=` | 打开 / 关闭蛋仔面板：快速切换蛋仔模型 + 语音/音效/蛋仔设置入口 + 角色属性 |

分类都挂在「蛋仔模组」按键分类下。

## 源码结构

- `src/`：eggymod 本体（SRG 名直接编译），含魔鬼蛋 / 蛋小黑 / 蛋小蓝（`DevilEgg` / `DevilCombat` / `DevilSounds` / `DxheiEgg` / `DxheiCombat` / `DxheiSounds` / `DxlanEgg` / `DxlanCombat` / `DxlanSounds` / `BundledModels` / `BundledMmdSkin`）
- `../suvoice-forge/src/`：苏语音（SRG 名，随本工程一起编译进同一 jar）
- `src-moj/`：bomber 部分（用 Mojmap 成员名书写）
- `res/`：全部资源 + `eggymod.mixins.json` / `bomber.mixins.json`
- `third_party/`：`mmdskin-forge-1.0.5-1.20.1-universal.jar`、`cloth-config-11.1.165-forge.jar`（构建输入，原样保留）

## 构建

`build.py` 先分步编译，再合并内置内容，最后打包：

1. `src-moj/` 的 bomber 源码对着 `../forge-tools/remap/` 里的 Mojmap 版 Forge 客户端/通用/Minecraft jar 编译；
2. 用 ForgeAutoRenamingTool 按 `../forge-tools/moj2srg.tsrg2` 把 bomber 类文件重映射回 SRG；
3. 把 `src/` + `../suvoice-forge/src/` 对着 SRG 罐编译，并把重映射后的 bomber 类与全部资源打进 jar；
4. 合并内置内容：MMD Skin 类/assets/mixins/refmap/`natives/**` 全平台原生引擎（`mmd_engine.dll` / `libmmd_engine.so` / `libmmd_engine.dylib`，含 Android arm64/amd64 的 `libmmd_engine.so` 与 `libc++_shared.so`；丢弃两个 `@Mod` 入口类，
   由 `BundledMmdSkin` 在 eggymod 的 Forge 生命周期事件里反射调用同样的注册钩子）；Cloth Config 的 `me/**` 类、
   assets、access transformer 与 LICENSE（不打包它的 `mods.toml`）；九个模型打进 `assets/eggymod/models/` 并生成索引。
   MANIFEST 带 `MixinConfigs: eggymod.mixins.json,bomber.mixins.json,mmdskin-forge.mixins.json`。

```bash
python build.py            # 生成 dist/eggymod-forge-2.4.5.jar
python build.py --deploy   # 部署到 1.20.1-Forge2-2/mods 并清理旧 jar/独立前置
python tools/check_handles.py  # 反射句柄自检
```

生成 remap 用 jar 的工具：`../forge-tools/make_srg_map.py` 生成 `moj2srg.tsrg2`，
再用 FART 对 `client-*-srg.jar`、`forge-*-client.jar`、`forge-*-universal.jar` 加 `--reverse`
重映射出 `remap/mc-moj.jar`、`remap/forge-client-moj.jar`、`remap/forge-universal-moj.jar`。

## 内置模型

模型文件因版权原因**不随本仓库公开**：`eggymod/bundled_models/` 与 `eggymod/3d-skin/` 已加入 `.gitignore`，
仓库只含构建脚本，本地构建前需自备模型（成品 jar 内仍内置九个模型）。在根目录跑 `deploy_mgd_model.py` /
`deploy_t2_model.py` 部署新模型到实例后，执行
`python sync_bundled_models.py` 把五个模型同步回 `eggymod/bundled_models/`，再在 `eggymod-forge` 里
`python build.py --deploy`（Fabric 端同理在 `eggymod/` 下构建）。

## 许可证与第三方声明

- **MMD Skin 1.0.5（Forge，MIT）**：上游 [shiroha-233/MC-MMD-rust](https://github.com/shiroha-233/MC-MMD-rust)（tag `v1.0.5-1.20.1`，`Copyright (c) 2026 shiroha`）。修改说明：把上游 jar 的类、`assets/mmdskin`、mixin 配置/refmap 与全平台原生引擎（Windows / Linux / macOS / Android）合并进本 jar；省略两个 Forge `@Mod` 入口类（`MmdSkinForge` / `MmdSkinForgeClient`），改由 `BundledMmdSkin` 在 eggymod 的 Forge 生命周期事件里反射调用同样的注册钩子；其余内容未修改，并完整保留上游提供的各平台原生库（含 Android arm64/amd64，供 FCL 等移动端启动器加载）。MIT 许可全文与修改说明见 jar 内 `META-INF/LICENSE-mmdskin.txt`；上游列出的第三方依赖声明原文见 `META-INF/THIRD_PARTY_LICENSES-mmdskin.txt`。
- **Cloth Config 11.1.165（Forge，LGPL-3.0）**：上游 [shedaniel/ClothConfig](https://github.com/shedaniel/ClothConfig)（`v11` 分支）。修改说明：仅打包方式变化——把上游 jar 的 `me/**`、`architectury_inject_*/**` 类、`assets/cloth-config2/**`、`META-INF/accesstransformer.cfg` 与 `LICENSE.md`（放在本 jar 根目录）原样合并进本 jar，不打包其 `mods.toml`；类与资源内容未修改。源码获取与替换方式（原始上游 jar 保留在 `third_party/`）见 jar 内 `META-INF/LICENSE-clothconfig.txt`。
- 根目录 `THIRD_PARTY_NOTICES.md` 汇总了全部第三方组件、版本、修改说明与源码获取方式。

## 已知限制

- 内置 MMD Skin 已带全平台原生渲染引擎（Windows / Linux / macOS / Android）；其它 CPU 架构需另装官方 MmdSkin
- 只看本地玩家与整合服务端：别人滚动不会撞人/免伤
- TACZ 是软依赖，仅按类名反射适配
- 滚动免伤改 `timeUntilRegen` 等字段，是客户端侧宽容
