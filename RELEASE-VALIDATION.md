# DialogMenu 公开版验证记录

## 0.2.13 · 2026-12-12

- 构建命令：`.\gradlew.bat formatSources build --no-daemon`（JDK 25，目标字节码 Java 21，编译边界 Paper `26.3.build.142-beta`）。
- 测试结果：38 个测试套件、232/232 项 JUnit 测试全部通过（0 失败、0 错误、0 跳过；`MenuPreflightTest` 同步放行 `Lang.installValidated` 真实调用以校验不触盘安装快照）。
- 产物：`dist/DialogMenu-0.2.13.jar`（1,375,442 B，较 0.2.12 缩小 31.0%；SHA-256 `0657088d931826eba47f823b35bae1a1cf9486ead33e8c40d36a54bbfb7a6a20`）。
- 共享库：Keystone `0.4.0`（重定位至 `online.toraka.dialogmenu.libs.keystone`，已最小化打包并剔除根 `LICENSE`），已清除 `StartupLanguages` 与 `StartupUpdates` 两处 Keystone 内部反射及 `TODO(keystone)`。
- 合规审查：主源码全部 ≤ 800 行，0 处 `catch (Throwable)`，0 处 `TODO`/`FIXME`，0 处缺失顶层 Javadoc，7 项标准文档齐全；公开版严守与私有版及 `test_server` 上 `DialogMenu-0.2.37.jar` 的隔离边界（仅发布至 GitHub，不部署至私有测试服）。
- 验证边界：本次为纯离线格式/编译/单测、内置全屏/菜单资源包打包与 JAR 静态校验，未重跑 Paper 26.3 协议探针与真实客户端 GPU 验收（着色器、坐标带与菜单协议逻辑未改动）。

## 0.2.12 · 2026-11-05

- 原因：同步私有版时，对 TorakaHud 合成后的 `text.vsh` 运行 `AnimationShaderProbe` 失败（未带标记的坐标带 193 顶点被改动）。TorakaHud `CanvasPack` 的 ActionBar 节点使用坐标带 64–255（`FIRST_BAND = 64`、`MAX_NODES = 192`），与 0.2.11 的坐标带 193 重叠。转场改用坐标带 300；只读核对公开版、私有版、TorakaHud、Quest 源码及 test_server 已部署资源包，256–409 范围内没有其他使用者。
- 先 `formatSources` 再完整 `build`：232 项 JUnit 通过（0 跳过、0 失败）；同源码完整／瘦身 JAR 对照为 0 problem(s)。目标 Paper 26.3 build142，主源码 Java21 字节码。
- `AnimationShaderProbe` 对 0.2.12 JAR 内置资源包运行通过：14336 个预设/相位/顶点顺序用例、512 个混合采样、13520 个坐标带 300 位移用例、768 个混合采样，普通 GUI 文字和未带标记的坐标带 300 顶点保持原样。JAR 内 `plugin.yml` 为 0.2.12，`text.vsh` 含坐标带 300 分支、已无 193 分支，`transition` 字体位移 ±4915200。
- 未验证：与 0.2.11 相同，尚未在原版客户端上实测点击、悬停、边界字形和 ESC；私有版部署后复核。
- 0.2.11 的标签、Release 与附件保留不动，下方 0.2.11 记录按当时内容保留。

## 0.2.11 · 2026-11-05

- 先 `formatSources` 再完整 `build`：232 项 JUnit 通过（0 跳过、0 失败），新增 `CanvasTransitionTest` 9 项，覆盖分组时序、颜色编码、到位帧与静态画布逐字节相同、首帧保留点击区、只绘制到位文字、根部/子页继承、解析与 `animations.yml` 取值校验。同源码完整／瘦身 JAR 对照为 0 problem(s)。目标 Paper 26.3 build142，主源码 Java21 字节码。
- `AnimationShaderProbe` 对最终 JAR 内置资源包运行：原有 14336 个预设/相位/顶点顺序用例和 512 个混合采样不变；新增坐标带 193 的 13520 个位移用例和 768 个混合采样，普通 GUI 文字及未带标记的坐标带 193 顶点保持原样。
- 已核对 JAR：`plugin.yml` 版本 0.2.11，含 `demo-transition`、`animations.yml` 的 `transition` 段、`CanvasTransition`，内置资源包的 `text.vsh` 含坐标带 193 分支、`dialogmenu_settings:transition` 字体位移 ±3162112；不含私有 HUD、衣帽间或专用素材标记。
- 未验证：本版没有在原版客户端上实测。每 tick 重发 Dialog 时的点击与悬停表现、平移图形在客户端 CPU 裁切下的边界字形效果、ESC 退出按钮，需要在私有版部署后用真实客户端复核。
- 清理／保留：转场只扩展现有 `dm_animation_vertex()`，不新增着色器入口；复用 `native_bounds` 字形，无新增图片。修正 `animations.yml` 根节点错误提示的乱码；wiki “核对依据”改为当前 Java 文件。保留 `TemplateDialog` 原有令牌与十分钟过期规则；原有未跟踪 Keystone0.3.4 JAR 保留、不提交。

## 0.2.10 · 2026-11-04

- 完整格式／构建、223 项 JUnit、同源码完整／瘦身 JAR 对照与部署调用方 API 检查通过，后两项为 0 problem(s)。目标保持 Paper 26.3 build142，主源码 Java21 字节码。
- 44 项目标 Paper 协议断言通过，包含客户端展示模式、ESC／停用恢复、外部接管、真实模式／位置／背包保留。预期坏配置重载错误按原字节保留并取消重载。
- Blockbench 5.2.2 正式绘制／导出并重新打开核验，按确认稿提供 384×576 GUI，以 192×288 逻辑尺寸显示。关闭按钮按用户追加要求使用原视频深灰立体边与细白 X；115 份字体切片均不超过 256×256，独立 GUI 字体只用于菜单。
- 匹配原版客户端、1440×900、GUI2 实际加载最终资源；单测覆盖12种材质；实机验证橡木／白桦／随机材质切换、应用／放弃／重置、部件／范围、标签翻页、镜头会话连续及 X／ESC 恢复。使用外部辅助程序调用原生 Screen API 并读 GPU 帧缓冲；不冒充人工输入。README 的两份 GIF 来自对应版本帧缓冲，没有叠加 GUI。
- 本机 Oracle25.0.4.1 与 Temurin25.0.5 默认 JIT 发生客户端进程 0xc0000005；隔离客户端使用 Temurin25.0.5 `-Xint` 完成，生产构建／服务端仍用现有 JDK。取帧改为直接 GPU buffer readback，避免 Minecraft 截图逐像素路径的额外开销。离线验证的认证401／Realms／联网失败另行记录。第三方光影、多人压力和其他客户端版本未覆盖。
- PASS: original Minecraft 26.3 codec decoded 714 providers in 43 fonts; references resolve; two client Unihex providers; no CJK atlas/archive.
- 清理／保留：替换原有两份简易镜头演示，删除生成器废弃分支；保留原皮肤与已有字体，以及两版各自的解析／HUD／衣帽间边界。新增 sprite 动作与高画布有实际菜单调用；生成器只读取 Blockbench 导出图，不重绘正式美术。原有未跟踪 Keystone0.3.4 JAR 保留、不提交。
- 最终 JAR、统一资源包、镜头菜单 ZIP 与 SHA256SUMS.txt 同份核验；远端和安装记录位于服务器外 release-v0.2.10。目标 test_server 原先停止，安装后保持停止；未宣称目标服已加载。

## 0.2.9 · 2026-11-04

- Paper 26.3 build 142 beta、Java 25、Java 21 字节码；完整构建、220 项 JUnit、瘦身检查和部署调用方 API 检查通过，后两项均为 0 problem(s)。
- 独立 CameraProbe 在目标 Paper 上通过 40 项断言：真实 NMS 生成/移动/删除包，原生 Dialog 编解码，刷新/翻页保留镜头，ESC/旧令牌/外部 Dialog/关闭/摄像机接管、设置搜索、移动、无效和成功重载、停用清理。世界没有添加摄像机实体；玩家位置、模式、背包和服务器摄像机均保留。
- 匹配的原版客户端在 1440×900、GUI 2 加载正式同份资源，核对环绕、路线、页面点击与 ESC 恢复。通过外部辅助 agent 调用客户端原生 Screen mouseClicked / keyPressed 并读取帧缓冲及实际实体坐标；这些调用不是人工鼠标操作。第三方光影、多人压力、私有商店交易和衣帽间完整联动未在本轮客户端复测。
- 坏配置重载场景的错误日志符合预期；离线隔离服的 Mojang / Paper 联网失败不属于插件异常。协议和画面证据位于服务器外 `~/.gradle-builds/DialogMenu/release-v0.2.9` 与工作区 `previews/dialog-camera/public`。
- 清理：复用现有出站包观察器，保留一个会话调度器和单个空显示实体，删除重复退出清理；保留 CatalogMenu 的原四/五参数构造器供已有调用方使用。无新增共享库依赖或美术素材；公开包核实不含私有 HUD、衣帽间和专用素材。
- 交付含正式 JAR、同份统一资源 ZIP、两套演示配置 ZIP 和 SHA256SUMS.txt；远端发布与目标服务器安装状态以最终交付报告及服务器外核验 JSON 为准。

## 0.2.8 历史验证

- 变更：掉落设置优先读取 ItemLoom 的 LootBeam 模块，保留独立 LootBeam 与旧 Ambience 回退；PickupNotifier 行为不变。
- 已添加 9 项提供方优先级、类加载可见性和回退单测；`tools/build_selfdev.py --projects DialogMenu` 构建通过。
- 产物：`dist/DialogMenu-0.2.8.jar`，SHA-256 `9dc50960e6a8f22a18e5f87b7f6c2070ac89c820e3dcf8ca3e20e6e6a99fc923`。
- 公开 JAR 未包含私有 HUD、衣帽间或验证探针；此处为该版本的历史构建记录；发布状态见对应 GitHub Release。

## 0.2.7 历史验证

本页记录 2026-10-14 的 ItemLoom 提供方接入。历史动画、字体、全屏和客户端验证见 [CHANGELOG.md](CHANGELOG.md)；发布状态以最终交付报告为准。公开工程和产物遵守私人素材隔离边界。

### 产物

- JAR：`dist/DialogMenu-0.2.7.jar`
- SHA-256：`fefddbd39d6814b09931f856136902bb80f396f21b970b596c47ea0ee6c3e093`
- 内置统一资源 ZIP SHA-256：`29e0830c404182fbe6adc6b9fd8db4dcf50ff213ea3ee5f4a3e197eb1fc188e8`
- 构建报告：工作区 `tools/reports/gear-completion-20261014/emd-final.json`。205 项测试全部通过，无失败、错误或跳过。
- 精确构建和运行目标：Paper 26.3 build 142 beta、JDK 25，主源码 Java 21 字节码。

### 提供方契约实际验证

工作区 `tools/reports/gear-completion-20261014/public-source-contract-runtime.log` 记录两轮 SourceProbe，各 10 项断言通过，累计计数为 10 和 20，中间执行 `/dmenu check` 和 `/dmenu reload`；无 ERROR 或失败，正常停服。

提供方是外部 `ItemLoom-PublicApiContractFixture.jar`：原样复制七个 ItemLoom 2.8.0 公开 API 源码，注册实际接口服务，生成独立 DIAMOND_SWORD 并派发实际 ItemGenerateEvent；不包含真实 ItemLoom 业务或 NMS 实现。验证只读 ID 目录不生成、按查看者构建独立副本、每次构建一个事件及旧 NI 来源别名。契约及运行证据见外部 `E:/Cache/Temp/gear-itemloom-20261014/public-contract-fixture/artifact-audit.json`。

运行 DialogMenu JAR 的 SHA-256 为 `42721bed0bdb6a2e97de5f37c13c0fdfaaa87c42f0686764feab6c3721f681f4`；最终 JAR 仅更新内置 `配置说明.md`，全部 class 和统一资源 ZIP 字节一致。比较记录在外部 `E:/Cache/Temp/gear-itemloom-20261014/documentation-inputs.json`。

最终 JAR 有且仅有一份统一资源 ZIP；公开 494 项资源不含私人命名空间，未打包衣帽间、TorakaHud、验证探针、原始 Keystone、Kotlin/TabooLib 或 ItemLoom API。

### 验证边界

该结果仅覆盖公开版可选提供方契约。真实 ItemLoom 2.8.0 的 Paper 26.3 生成兼容性未成立，不能以 fixture 通过替代真实实现验证。本轮没有新增真人画面/点击、GPU、第三方 HUD 合包或多人压力验收；其历史证据按对应版本保留。
