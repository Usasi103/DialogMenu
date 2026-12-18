# DialogMenu 设计文档

## 1. 模块与包结构
公开版 DialogMenu 为单模块纯 Java Paper 插件（根包 `online.toraka.dialogmenu`），包含两个包：

| 包 | 核心类型 | 职责 |
| --- | --- | --- |
| `online.toraka.dialogmenu` | `DialogMenu`、`SupportedVersions`、`MenuRuntime`、`MenuRepository`、`SimpleMenuParser`、`SimpleMenuParserHelpers`、`MenuConfigParser`、`DialogCanvas`、`DialogCanvasMetrics`、`MenuDialog`、`TemplateDialog`、`AnimationDialog`、`DialogCamera`、`CameraScene`、`BundledResourcePack`、`ResourcePackPackets`、`StartupLanguages`、`StartupUpdates`、`ItemSources`、`MenuItemSources` | 插件生命周期、YAML 菜单/模板解析与热重载预检、9px 网格可滚动画布排版与原版 Tooltip/Footer 渲染、着色器动画、BetterHud 风格统一资源包导出与 26.3/26.4 覆盖层适配、零分配 Netty 资源包状态观察、多物品源适配与 Keystone `0.4.0` 集成 |
| `online.toraka.dialogmenu.fullscreen` | `FullscreenMenus`、`PacketScene`、`PointerChannel`、`CursorPack`、`DemoLayout`、`PointerState` | 显式声明的全屏菜单会话、统一资源包接入与 Paper 26.3 / 26.4 全屏协议适配 |

## 2. 关键流程
1. **启动预检与保护**：`StartupLanguages` 通过 Keystone `0.4.0` 的 `Lang.installValidated(...)` 装载已预检语言快照；`StartupUpdates` 通过 `UpdateChecker.start(plugin, repo, UpdateSettings)` 在备份失败降级路径直接启动内存默认更新检测，不再反射侵入 Keystone 内部字段。
2. **画布编译与渲染**：`SimpleMenuParser` 与 `MenuConfigParser` 将运营侧 YAML 编译为不可变 `MenuDefinition`；`MenuRenderer` 借助 `DialogCanvas` 与 `DialogCanvasMetrics` 的精确字宽/间距码点合成无阴影 Adventure 组件，并结合 `AnimationDialog`、`DialogCamera` 与 `ResourcePackPackets` 协同呈现。
3. **物品源与占位符隔离**：`ItemSources` / `MenuItemSources` 仅生成展示副本，不修改玩家背包；PlaceholderAPI 与 Ambience/ItemLoom 外部联动集中在适配类中受控调用。
