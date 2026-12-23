# 爆破师炸弹（bomber）

> **状态：2026-12-15 恢复开发**（12-12 曾归档，用户要求继续）。已重新部署到 `1.20.1-Fabric2-2/mods/bomber-1.0.0.jar`。
>
> 投掷中的 3D 炸弹“破碎（洞 + 拉伸三角面）”已定位并修复 —— **根因是纹理缩小走样**，
> 和 mesh、矩阵、光影都无关：512px 的 diffuse 画到 40~120px 的弹体上，而
> `RenderLayer.getEntityCutoutNoCull` 是 nearest 采样 + 无 mipmap，每个屏幕像素从约 16 个
> texel 里任选一个，整颗炸弹就成了雪花噪点（用户截图里那些“洞”）。
>
> 修法两处：
> 1. `tools/glb_to_mesh.py` 把实体贴图烘成 **128px**（LANCZOS，512→128）。
> 2. `BombMesh` 自建 RenderLayer：`RenderLayer.of(..., DrawMode.TRIANGLES, ...)` +
>    `RenderPhase.Texture(TEXTURE, true, false)`（**双线性**），其余相位照抄 vanilla 的
>    `entity_cutout_no_cull`（`ENTITY_CUTOUT_NONULL_PROGRAM` / NO_TRANSPARENCY / DISABLE_CULLING /
>    ENABLE_LIGHTMAP / ENABLE_OVERLAY_COLOR / build(true)）。
>    这些嵌套类型在 vanilla 里是 protected，所以加了 `bomber.accesswidener`
>    （`fabric.mod.json` 的 `accessWidener` 字段 + `build.gradle` 的 `loom { accessWidenerPath }`）。
>
> 已在游戏内确认修复正常（2026-12-16）。**手持也恢复为 3D**（同一套 mesh）：物品模型改回
> `builtin/entity` + `BombItemRenderer`（`BuiltinItemRendererRegistry.DynamicItemRenderer`），
> 各视角缩放/旋转在 `models/item/bomb.json` 的 `display` 里；renderer 先 `translate(+0.5)`
> 把居中 mesh 对回 vanilla 的 [0,1] 角点空间，再叠加 F8 面板的手持调节（详见「手持 3D 的坑」）。
>
> **2026-12-16 加了 F8 设置面板**（`BomberConfigScreen`）和 `config/bomber.properties`：
> 爆炸范围、延迟爆炸、手持大小/位置/角度、投掷后大小，见下方「设置面板（F8）」。
> 同日把大招炸弹的「威力」滑条改为「爆炸范围」（`explosion_range`，原版 TNT = 4.0，只管爆炸大小）：
> **伤害固定为原版 TNT 爆炸伤害的 1.5 倍**（爆心 57 × 1.5 = 85.5，随距离/遮挡按 TNT 曲线衰减），
> 用 `ExplosionMixin` 拦截 `Explosion.collectBlocksAndDamageEntities` 里唯一一次 `Entity.damage`
> 调用替换伤害值（方块破坏、击退、粒子、原版 TNT/苦力怕等其它爆炸完全不动）。
>
> **2026-12-16 新增跟踪炸弹**（`tracking_bomb` / `TrackingBombEntity`）：小一圈的炸弹，
> 扔出去自动追跟踪半径内最近的生物（优先敌对 `Monster`），碰到生物只对那一只造成爆炸伤害
> （不破坏方块、不伤周边生物），**伤害固定为原版 TNT 爆心伤害的一半 = 28.5**（F8 不再有威力滑条），
> 冷却 4 tick（大招炸弹的一半），大小/半径可在 F8 第二页调。
> 同日晚些：**撞到方块障碍物（墙面/天花板）立刻原地空爆**（不伤生物、不破方块），自由落体
> 触地不算撞击，仍有目标时贴地追、无目标时原地等待。
>
> **2026-12-16 改名与抛射**：普通炸弹整体改名 **「大招炸弹」**（物品/实体显示名、F8 第一页标签、
> 配置注释；注册 id 仍是 `bomber:bomb`，旧存档/配方不用动）。大招炸弹改为**偏向向上扔**：
> `ThrownBombEntity.throwAt` 的垂直初速从 `dy×0.95 + 0.16` 改成 `max(dy×0.95, 0) + 0.34`
> （`UPWARD_BIAS = 0.34`）。
>
> **2026-12-16 大小锁定**：按用户当时调好的大小把三个尺寸固定写死 —— 手持 1.00×
> （`BombItemRenderer.HOLD_SCALE`）、大招炸弹投掷后 2.00×（`ThrownBombRenderer.RENDER_SCALE`）、
> 跟踪炸弹 1.00×（`TrackingBombEntity.RENDER_SCALE`，手持 / 飞行 / 命中判定球共用）。
> F8 去掉「手持大小」「投掷后大小」「追踪炸弹大小」三个滑条（总项 12 → 8）；配置里的
> `hold_scale` / `thrown_scale` / `tracking_scale` 三个键废弃（读入时忽略、写盘时删除），
> 跟踪炸弹不再用 `DataTracker` / NBT 同步 scale。
>
> **2026-12-17 撞到任何方块立刻爆炸**：大招炸弹不再弹跳 / 躺平，`ThrownBombEntity.tick` 每次
> `move` 后 `horizontalCollision || verticalCollision || isOnGround()` 成立就立刻 `explode()`
> （引信只在一直没碰到方块时兜底）。跟踪炸弹的撞方块判定同样扩成**任何方块**（含地面），
> 立刻原地空爆（无伤害、不破方块；碰到生物仍是单体 28.5），不再落地等待。
> 两者 `throwAt` 出生点改为身前 `+dx×0.35`、高度 `min(eyeY-0.15, feetY+0.85)` 并向下找空位，
> 避免贴墙/低矮空间里出生在方块内、第一 tick 就误爆。
>
> **2026-12-17 两个炸弹各自加了冷却滑条**：F8 大招炸弹页「爆炸与冷却」组新增「冷却」，
> 跟踪炸弹页新增「冷却」；范围 0–40 tick 步长 1（默认 8 / 4 tick，0 = 无冷却），
> 配置键 `ultimate_cooldown_ticks` / `tracking_cooldown_ticks`，`BomberConfig.ultimateCooldownTicks`
> / `trackingCooldownTicks`，滑条实时生效（下一发起手读取）。原 `BombItem.COOLDOWN_TICKS` /
> `TrackingBombItem.COOLDOWN_TICKS` 常量已删除。顺手把物品提示里过时的「弹几下后爆炸」改成撞方块即爆。
>
> 之前已排除的：mesh 数据（无 NaN、索引正常、边长正常、alpha 全 255、绕序与法线一致）、
> 法线朝向、退化面、重合面。
>
> 代码、构建、部署全部可用，`build.bat` + `python deploy.py` 照旧。

把 `C:/Users/abc08/Desktop/Su/Bomb/Bomb.glb` 做成一颗可投掷的炸弹：右键扔出去，
撞到任何方块立刻爆炸（引信只在没撞到时兜底），炸出和 TNT 一样大的坑。

- 游戏版本：Fabric 1.20.1
- 依赖：fabric-loader 0.16.14、fabric-api（渲染器注册用）
- 玩法：创造模式物品栏「爆破师」页，或 4 火药 + 1 TNT 合成 2 个
- 跟踪炸弹：同页物品栏，或 ` 红石 / 火药-指南针-火药 / 红石` 合成 1 个（指南针居中）

## 行为

| 项目 | 值 | 位置 |
| --- | --- | --- |
| 引信 | 默认 55 tick（2.75 秒），F8 可调 10–200；从离手开始倒数，只在一直没碰到方块时兜底引爆（撞到任何方块立刻爆） | `BomberConfig.fuseTicks` / `FUSE_DEFAULT` |
| 冷却 | 默认 **8 tick**，F8 可调 0–40 tick（0 = 无冷却） | `BomberConfig.ultimateCooldownTicks` / `BombItem.use` |
| 爆炸范围 | 默认 4.0（= 原版 TNT），F8 可调 1.0–10.0；喂给 `createExplosion` 的 power，只管**爆炸大小**（方块破坏半径、击退/伤害波及半径、衰减半径） | `BomberConfig.explosionRange` / `RANGE_DEFAULT` |
| 爆炸伤害 | **固定为原版 TNT 爆炸伤害的 1.5 倍**，不随爆炸范围滑条变：爆心 57 × 1.5 = 85.5，按距爆心距离和遮挡衰减（范围越大衰减越缓但爆心仍是 85.5；默认范围 4.0 时每一点都正好是同位置 TNT 的 1.5 倍） | `ThrownBombEntity.blastDamage` + `ExplosionMixin` |
| 重力 | 0.038 格/tick² | `ThrownBombEntity.GRAVITY` |
| 撞方块 | 每次移动后 `horizontalCollision \|\| verticalCollision \|\| isOnGround()` 成立就**立刻爆炸**（地面、墙、天花板都算），不再有弹跳 / 躺平 | `ThrownBombEntity.tick` |
| 投掷初速 | 水平 0.95 格/tick（按朝向），垂直 **偏向向上**：`max(瞄准垂直分量, 0) + 0.34`（`UPWARD_BIAS`）。平视就抛出约 1.5 格高的弧线；抬头扔更高；低头只会把弧线压平，不会往脚下砸。跟踪炸弹仍用原来的瞄准直抛（+0.14） | `ThrownBombEntity.throwAt` / `UPWARD_BIAS` |
| 投掷后渲染大小 | **固定 2.00×**（写死，F8 不再可调；躺地高度 `restDrop` 跟着算） | `ThrownBombRenderer.RENDER_SCALE` |

玩家用左手/右手打它一下会立刻引爆（`ThrownBombEntity.damage`）。

引信和爆炸范围在实体**创建时快照**进字段和 NBT（`Fuse` / `Range`，旧存档的 `Power` 也能读入），
改配置只影响下一颗新扔的炸弹，不会改写已经在飞的。`ThrownBombEntity` 原来那个「躺平后压到 14 tick」的 `SETTLED_FUSE` 已删掉——
不然把引信滑到 100 tick 也没用，一落地就炸。

## 跟踪炸弹（tracking_bomb）

比大招炸弹小一圈（渲染大小固定 **1.00×**，`TrackingBombEntity.RENDER_SCALE`，手持和飞行共用；大招炸弹投掷后固定 2.00×，所以飞行时正好小一半），
扔出后先弹道飞 4 tick，然后每 tick 朝目标转向（转向率 0.30、巡航 0.85 格/tick、逼近时降速防绕圈），
身后拖火焰粒子；撞到任何方块立刻空爆；引信（`FUSE_TICKS = 120` tick）只在一直没碰到方块时烧完冒烟消失。

| 项目 | 值 | 位置 |
| --- | --- | --- |
| 目标优先级 | 半径内最近的 `Monster`（僵尸/骷髅/苦力怕/蜘蛛/史莱姆/末影人/女巫/凋灵/末影龙…），没有敌对才选最近的其它 `LivingEntity`（动物/村民/其他玩家） | `TrackingBombEntity.refreshTarget` |
| 排除对象 | 投掷者自己、旁观者、已死亡、盔甲架、创造模式玩家 | `isValidTarget` |
| 跟踪半径 | 默认 16 格，F8 可调 4–48；锁定后每 5 tick 重扫，目标出半径/死亡即换 | `BomberConfig.trackingRadius` |
| 命中伤害 | **固定为原版 TNT 爆心伤害的一半**：57 / 2 = 28.5，不吃任何滑条；伤害源 `getDamageSources().explosion(this, owner)`（`PLAYER_EXPLOSION`，死亡消息记投掷者） | `TrackingBombEntity.HIT_DAMAGE` |
| 击退 | 仅命中目标，固定强度 0.35，方向背离炸弹 | `TrackingBombEntity.KNOCKBACK` |
| 爆炸效果 | 只对碰到的**那一只**生物调用 `damage` + `takeKnockback`；**不调用 `createExplosion`**，不破坏方块、不伤周边生物；只有音效（`ENTITY_GENERIC_EXPLODE` 高音）+ `EXPLOSION`/`POOF` 粒子 | `detonate` / `fizzle` |
| 撞方块 | 每次移动后碰到**任何方块**（地面、墙、天花板：`horizontalCollision` / `verticalCollision` / `isOnGround`）立刻原地空爆：同款音效 + 粒子，**无伤害**（不伤生物不破方块）；先判生物接触，碰到生物仍是单体伤害 | `TrackingBombEntity.tick` / `hitBlock` |
| 冷却 | 默认 **4 tick**，F8 可调 0–40 tick（0 = 无冷却，与另个炸弹各自独立） | `BomberConfig.trackingCooldownTicks` / `TrackingBombItem.use` |
| 触地 | 触地即空爆，不再落地等待；引信只在一直没碰到方块时兜底冒烟消失 | `tick` |
| 实体尺寸 | 0.5 × 0.5；渲染/命中球半径固定 `0.3409 × 1.00 = 0.3409` 格 | `BomberMod.TRACKING_BOMB_ENTITY` / `SPHERE_RADIUS` |
| 配置/常量 | 只有 `radius` 建实体时快照并写 NBT；大小 1.00×、伤害 28.5 都是常量（不再走 DataTracker / NBT，旧存档的 `Scale` 标签读入时忽略） | `TrackingBombEntity` |

## 设置面板（F8）

按键 **F8** 打开 `BomberConfigScreen`（蛋仔模组占 F9、语音模组占 F10，所以炸弹用 F8）。
滑条实时写进 `BomberConfig` 的静态字段，关闭面板（`removed()`）时整份写回
`config/bomber.properties`；手改那个文件同样有效，重启游戏生效（面板启动时 `load()`）。

| 滑条 | 配置键 | 默认 | 范围 | 说明 |
| --- | --- | --- | --- | --- |
| 爆炸范围 | `explosion_range` | 4.0 | 1.0–10.0 步长 0.5 | `createExplosion` 的 power，只管爆炸大小；旧键 `explosion_power` 仍能读入并迁移 |
| 延迟爆炸 | `fuse_ticks` | 55（2.75 秒） | 10–200 tick 步长 1 | 引信，从离手开始倒数（服务端逻辑） |
| 大招炸弹冷却 | `ultimate_cooldown_ticks` | 8（0.40 秒） | 0–40 tick 步长 1 | 扔一颗大招炸弹后的物品冷却；0 = 无冷却 |
| 手持位置 X/Y/Z | `hold_offset_x/y/z` | 0 | -40..40 px 步长 1 | 1 px = 1/16 格，沿物品自身局部轴平移 |
| 手持角度 X/Y/Z | `hold_rot_x/y/z` | 0° | -180..180 步长 5° | 依次绕 X、Y、Z 转，再缩放 |
| 跟踪炸弹半径 | `tracking_radius` | 16 | 4–48 步长 1 | 只在以炸弹为球心、这个半径内找目标 |
| 跟踪炸弹冷却 | `tracking_cooldown_ticks` | 4（0.20 秒） | 0–40 tick 步长 1 | 扔一颗跟踪炸弹后的物品冷却；0 = 无冷却 |

面板顶部有两个标签按钮「大招炸弹 / 跟踪炸弹」（当前页前面有 `▶` 并显示黄色），两页共用同一
面板高度，切页不跳动；大招炸弹页 9 个滑条（爆炸与冷却组：爆炸范围 / 延迟爆炸 / 冷却；
手持组：位置 XYZ / 角度 XYZ），跟踪炸弹页 2 个滑条（跟踪半径 / 冷却）。炸弹大小（手持 1.00× / 投掷后 2.00× / 跟踪炸弹 1.00×）和
伤害（85.5 / 28.5）都是写死的常量，不在面板里。`tracking_radius` 在炸弹创建时快照；旧的
`tracking_power` 键以及三个废弃的大小键（`hold_scale` / `thrown_scale` / `tracking_scale`）
读入时忽略、写盘时删除。

- **单机直接生效**：集成服务端与客户端同一 JVM、同一类加载器，静态字段共享。专用服务器上
  面板只能改客户端的渲染项，爆炸范围 / 引信 / 冷却 / 跟踪半径以服务器自己的 `config/bomber.properties` 为准。
- 手持位置/角度只作用于第一/三人称的四个 hand 模式（左右手都算），且只调大招炸弹；物品栏、
  掉落物、展示框、头上戴的仍按 json 的 `display` 原样（跟踪炸弹不受这些滑条影响）。
- 面板在矮窗口（逻辑高 < 300，比如 1280×720 + GUI scale 3 只有 240 高）自动收窄行高，保证按钮不出屏。
- 面板底部有「恢复默认」（把 10 项都设回出厂值并刷新当前页滑条）和「完成」。

## 渲染

Minecraft 没有 glTF 加载器，把 736 个三角形转成立方体模型会糊掉，所以：

1. `tools/glb_to_mesh.py` 把 glb 烘焙成 `assets/bomber/models/bomb.mesh`
   （484 个顶点 × 8 float：xyz / uv / 法线，加 u32 索引，已经应用 glb 里的节点旋转、
   居中、缩放到 1 格高），同时把 diffuse 从 512px 缩成 **128px** 存到
   `textures/entity/bomb.png`
2. `tools/render_icon.py` 用同一个 mesh 软件光栅化出 64×64 物品图标和 256×256 模组图标
3. `BombMesh` 在运行时往**自建的 bilinear RenderLayer**（`bomber_bomb`，见顶部“去掉走样”说明）
   里提交三角形，`ThrownBombRenderer` 负责翻滚 / 躺倒 / 引信闪烁
4. **手持 / 物品栏 / 掉落物也是 3D**：`models/item/bomb.json` 用 `"parent": "builtin/entity"`
   + `"textures": {"particle": "bomber:item/bomb"}`（`textures/item/bomb.png` 只当粒子贴图用），
   `BomberClient` 把 `BomberMod.BOMB` 注册给 `BuiltinItemRendererRegistry`，由
   `BombItemRenderer` 调 `BombMesh.render(..., scale 1.0)`。各视角的缩放/旋转/位移都在
   json 的 `display` 块里（gui 0.7、ground 0.4、第一人称 0.45、第三人称 0.5、head 0.6）；
   F8 面板的手持调节在 renderer 里叠加，只影响四个 hand 模式。

### 手持 3D 的坑（注意别踩回去）

原版 `ItemRenderer.renderItem` 在调用 `BuiltinModelItemRenderer.render`（Fabric mixin 注入点）
之前已经做过

```java
model.getTransformation().getTransformation(mode).apply(leftHanded, matrices);
matrices.translate(-0.5F, -0.5F, -0.5F);
```

所以传进来的矩阵**已含 display 变换且原点已在模型中心**（vanilla 的模型在 [0,1]³ 角点空间，
-0.5 把它居中）。两条铁律：

1. **不能自己再 apply 一次 display 变换** —— 叠两次缩放/旋转，第一人称穿进摄像机，近裁剪面
   把网格切成「洞 + 拉伸三角面」（2026-12-12 踩过，当时回退成 2D 手持）。
2. **要 `translate(+0.5, +0.5, +0.5)` 一次** —— 我们的烘焙 mesh 自身已经是居中在 0 的
   [-0.5,0.5]³，不抵消 vanilla 的 -0.5 就会偏半格：物品栏格子出格、第一人称飞到一边。
   2026-12-16 上午恢复 3D 手持时少了这步，加面板时一并补上。
3. 叠完 `+0.5` 之后才是面板的手持变换：`translate(offset/16)` → 绕 X/Y/Z → `scale(holdScale)`，
   全部在 display 之后的模型局部空间里，原点=模型中心。

第一人称近距离看是 128px 贴图放大，略软但双线性下不会花；若以后想更清晰，可另开一个
256/512 贴图的 RenderLayer 只在手持渲染器里用，别动投掷用的 128px。

换模型的话，改 `glb_to_mesh.py` 顶部的 `GLB` 路径，重跑两个脚本再构建即可。

## 构建与部署

```bash
build.bat                          # = gradle build --offline，jar 在 build/libs/bomber-1.0.0.jar
python deploy.py                   # 复制到 1.20.1-Fabric2-2/mods
```

`gradle.properties` 里写死了 JDK 17（`C:/Users/abc08/.jdks/jdk-17.0.21.1+2`），
JDK 25 带不动 Gradle 8.12。没走 wrapper：本机 gradle dist 的 zip 已被清掉，
`gradlew` 会尝试重新下载，直接用 build.bat 指到本地 gradle 更稳。

改完 Java 代码要重启客户端才生效（这是服务端+客户端模组，实体和爆炸逻辑在服务端）。

## 已知限制

- 手持用 128px 贴图（与投掷共用），第一人称近看略软。
- 落水不会浮，直接沉底（跟踪炸弹同）。
- 站在瀑布/流动水里投掷，水推不动炸弹（物理里没有水流推力）。
- 跟踪炸弹只做单目标：碰到 A 就只炸 A，哪怕 B 贴在旁边；目标是挡路的动物/玩家时也会追（敌对只是优先，不是唯一）。
- 跟踪炸弹撞到任何方块（地面/墙/天花板）都会立刻空爆（无伤害），所以被墙挡住的目标够不到——这是刻意设计，不会穿墙也不会砸墙。
- 跟踪半径不区分敌我，创造模式玩家不会被锁定；碰撞半径固定 0.3409 格（`RENDER_SCALE = 1.00`），单机/专用服务器一致。
- 跟踪炸弹不破坏方块、不引燃周围，是刻意设计（单机/服主不能指望它当 TNT 用）。
- 大招炸弹伤害用 Mixin 改写（`ExplosionMixin` → `Entity.damage` 的 `@Redirect`，靠 `bomber-refmap.json`
  映射到 intermediary）；改爆炸相关玩法后记得确认 jar 里生成了 refmap，且只对 `ThrownBombEntity`
  引发的爆炸生效，别的模组/原版爆炸不受影响。
- 大招炸弹 85.5 的爆心伤害比原版 TNT 高一半，对无甲玩家是致命的（原版 TNT 57 已能秒杀无甲玩家）。
