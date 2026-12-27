# 第三方组件与许可证声明 / Third-Party Notices

本仓库（蛋仔模组 EggyMod，Fabric 版 `eggymod/` 与 Forge 版 `eggymod-forge/`）在构建时把以下第三方开源组件打包进成品 jar。所有原始依赖 jar 保留在各版的 `third_party/` 目录中，用于构建与留档。

| 组件 | 版本 | 许可证 | 上游仓库 | 集成方式 |
| --- | --- | --- | --- | --- |
| MMD Skin (MmdSkin) | 1.0.5（Minecraft 1.20.1） | MIT | https://github.com/shiroha-233/MC-MMD-rust （tag `v1.0.5-1.20.1`，commit `f390cf16216ace395d73a651e0f47cb671f36c4b`） | 类/资源/mixin/全平台原生引擎合并进单 jar |
| Cloth Config API | Fabric `11.1.136` / Forge `11.1.165` | LGPL-3.0 | https://github.com/shedaniel/ClothConfig （`v11` 分支） | Fabric：原样 jar-in-jar 嵌套；Forge：类/资源/LICENSE 合并进单 jar |

## 模型资源说明

`mgd` / `su00` / `su01` / `su02` 四个模型（`.pmx`、`.vmd` 与贴图）**不随本仓库公开**：`eggymod/bundled_models/` 与 `eggymod/3d-skin/` 已列入 `.gitignore`，仓库只保留构建脚本；成品 jar 中内置的模型同样不属于上述第三方开源组件，也不在 MMD Skin（MIT）或 Cloth Config（LGPL-3.0）的许可范围内。

## MMD Skin 1.0.5（MIT）

- 版权：`Copyright (c) 2026 shiroha`；模组元数据署名 shiroha233、kjkjkAIStudio、asuka-mio、Gengorou-C。
- 许可：MIT，允许复制、修改、合并、分发、再许可和销售；要求保留版权声明与许可文本。
- 本项目的修改：
  - **Fabric 版**：把上游 jar 的 `com/shiroha/**` 类、`assets/mmdskin/**`、mixin 配置/refmap、`natives/**` 全平台原生引擎（Android arm64/amd64、Windows、Linux、macOS）合并进 `eggymod` 单 jar；eggymod 入口（`EggyModMain` / `EggyMod`）启动内置 `MmdSkinFabric` / `MmdSkinFabricClient`。代码、资源、原生引擎内容未改。
  - **Forge 版**：合并同样的类/资源/mixin/refmap/全平台原生引擎；省略两个 Forge `@Mod` 入口类（`com/shiroha/mmdskin/forge/MmdSkinForge`、`MmdSkinForgeClient`），由 eggymod 的 `BundledMmdSkin` 在 eggymod 生命周期事件中反射调用同样的注册钩子；其余内容未改。
  - 两版都打包上游提供的全部平台原生引擎（Windows / Linux / macOS / Android，Android 含 `libc++_shared.so`）。
- 上游原生引擎/Java 类使用的开源库（Rapier3D、glam、mmd-rs、jni、image、rayon 等）以上游 `THIRD_PARTY_LICENSES.md` 为准，原文已复制到 jar 内 `META-INF/THIRD_PARTY_LICENSES-mmdskin.txt`：
  https://github.com/shiroha-233/MC-MMD-rust/blob/v1.0.5-1.20.1/THIRD_PARTY_LICENSES.md

## Cloth Config API（LGPL-3.0）

- 版权：shedaniel 与 Cloth Config 贡献者。完整许可证文本为 LGPL-3.0（上游 jar 内的 `LICENSE.md`）。
- **Fabric 11.1.136**：未修改的上游 jar 原样嵌套在成品 jar 的 `META-INF/jars/cloth-config-11.1.136-fabric.jar`（Fabric 标准 jar-in-jar，`fabric.mod.json` 的 `jars` / `depends` 声明），以独立模组 `cloth-config` 加载；其 `LICENSE.md` 位于嵌套 jar 内。**未修改**。
- **Forge 11.1.165**：把上游 jar 的 `me/**`、`architectury_inject_*/**` 类、`assets/cloth-config2/**`、`META-INF/accesstransformer.cfg` 与 `LICENSE.md`（放在成品 jar 根目录）合并进 `eggymod-forge` 单 jar，不打包其 `mods.toml`。类文件与资源内容未修改，仅打包方式由独立模组变为合并进单 jar。
- **对应源码与替换方式**：
  - 上游源码：https://github.com/shedaniel/ClothConfig/tree/v11 （11.1.136 / 11.1.165 对应 v11 分支发布，也可从项目 Maven / Modrinth / CurseForge 页面获取发行源码）。
  - 如需本构建对应的精确源码或替换内置库：Fabric 版可直接替换 jar 内 `META-INF/jars/cloth-config-11.1.136-fabric.jar`（或去掉后安装独立 Cloth Config）；Forge 版可替换 `eggymod-forge/third_party/cloth-config-11.1.165-forge.jar` 后重新运行 `build.py`。也可联系本仓库维护者索取。

## 成品 jar 内的声明文件位置

| 文件 | Fabric jar | Forge jar |
| --- | --- | --- |
| MMD Skin MIT 许可 + 修改说明 | `META-INF/LICENSE-mmdskin.txt` | `META-INF/LICENSE-mmdskin.txt` |
| MMD Skin 第三方依赖声明（上游原文） | `META-INF/THIRD_PARTY_LICENSES-mmdskin.txt` | `META-INF/THIRD_PARTY_LICENSES-mmdskin.txt` |
| Cloth Config LGPL 声明 + 源码/替换说明 | `META-INF/LICENSE-clothconfig.txt` | `META-INF/LICENSE-clothconfig.txt` |
| Cloth Config LGPL-3.0 全文 | 嵌套 jar 内的 `LICENSE.md` | jar 根目录 `LICENSE.md` |

上述声明文件也位于源码仓库：`eggymod/res/META-INF/` 与 `eggymod-forge/res/META-INF/`。
