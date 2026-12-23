# 爆破师苏语音 · Forge 1.20.1 版

跳跃、滚动、受伤、撞击四种时机各喊一句苏的语音。和 Fabric 版功能完全一致，只是换成了 Forge 的
入口、按键与配置面板。

- **目标**：Minecraft 1.20.1 + Forge 47.x（本机实测环境 47.4.29）
- **纯客户端**：只装在客户端。`mods.toml` 里写了 `displayTest = "IGNORE_ALL_VERSION"`，服务端装不装
  都不影响联机校验
- **不依赖 Forge 版的 MmdSkin**：语音走 JDK 的 Java Sound，不注册 SoundEvent、不碰 SoundCategory，
  所以和蛋仔模组、和 MmdSkin 都不抢音量、也不互相重叠

## 安装

1. 把 `dist/suvoice-forge-1.0.0.jar` 丢进 `versions/1.20.1-Forge2-2/mods/`
2. 启动客户端。日志里应出现
   `[SuVoice] ready: ... key=F10 (keybind)`
3. 进游戏按 **F10**（或 选项 → 控制 → 按键绑定 里改）打开面板

配置文件：`config/suvoice.properties`，`cfg_rev=5`，和 Fabric 版是同一套键名，可以直接把旧的
`suvoice.properties` 拷过来。

## 面板

四页标签：**跳跃 / 滚动 / 受伤 / 撞击**。每页都有自己的开关、音量（0%~200%）、概率和最小间隔，
拖动即时生效，关面板时写盘。音量超过 100% 是软件放大（加载时多渲染一条 2 倍 `Clip`），
不是把滑条上限改成 2 —— `Clip.MASTER_GAIN` 最大只有 0 dB。

| 项 | 跳跃 | 滚动 | 受伤 | 撞击 |
| --- | --- | --- | --- | --- |
| 普通组概率 | 35% | 30% | — | — |
| 稀有组概率 | 8% | 6% | — | — |
| 单一概率 | — | — | 50% | 60% |
| 音量（最高 200%） | 90% | 80% | 85% | 70% |
| 最小间隔 | 120 ms | 400 ms | 300 ms | 600 ms |
| 样本 | 3 + 2 句 | 2 + 1 句 | 3 句 | 3 句 |

四组共用一个「同时只响一句」的守卫：正在喊跳跃时挨打不会打断它，反之亦然。

## 与 Fabric 版的关系

代码是同一个实现（`Config` / `Sounds` 逐行相同），差别只在三类胶水：

| | Fabric 版 | Forge 版 |
| --- | --- | --- |
| 入口 | `ClientModInitializer` | `@Mod("suvoice")` + `MinecraftForge.EVENT_BUS` |
| tick | `ClientTickEvents.END_CLIENT_TICK`（反射拿事件） | `TickEvent.ClientTickEvent`（END 阶段） |
| 按键 | `KeyMapping` + `KeyBindingHelper` | `KeyMapping` + `RegisterKeyMappingsEvent` |
| 配置按钮 | ModMenu 集成 | `ConfigScreenHandler.ConfigScreenFactory` |
| 映射名 | intermediary（`method_6032`） | SRG（`m_21223_`） |
| 编译 | `stub/` 桩类 + 手工 javac | 直接对 `client-1.20.1-*-srg.jar` + Forge jar 编译 |

补齐的还有一处顺序调整：游戏类只在**第一个客户端 tick** 才被加载（`SuVoice.init()`），
mod 构造阶段只读配置文件。否则还没等 Forge 建好注册表，`Class.forName("net.minecraft…")`
就会把那些类提前初始化掉。

## 构建 / 自检

```bash
python build.py            # dist/suvoice-forge-1.0.0.jar
python build.py --deploy   # 复制到 1.20.1-Forge2-2/mods
python tools/test_logic.py # 概率分布、配置往返、越界钳制、限幅曲线
python tools/test_audio.py # 14 个 wav 真解码 + 200% 放大 + 四组互斥
```

编译不需要 Gradle/ForgeGradle：直接用实例里现成的 SRG jar 与 Forge jar。`build.py` 从
`1.20.1-Forge2-2.json` 读依赖列表拼 classpath，第一次启动过 Forge 实例就已经全部就位。

## 已知限制

- 只听本地玩家：别人跳/滚/受伤/撞人不会响（客户端模组拿不到别人的状态）
- 撞击判定写死蛋仔模组弹反的盒子（±0.72 / 上 1.35）；蛋仔模组改了 `hit_radius` 不会同步
- 滚动只看冲刺状态，不判断模型当前播的是翻滚还是跑步
- 受伤只看血量下降，区分不了伤害来源；护盾全吸收的伤害不响
- 骑马/坐船时不判撞击（坐骑自己在盒子里）
- 面板标签是写死的中文，没走语言文件（与 Fabric 版一致）
- 自定义音频丢进 `config/suvoice/` 时只支持 8/16 bit PCM，其它格式那句最高 100%
