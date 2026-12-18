# DialogMenu 待办

当前公开版（`0.2.14`）已完成 Paper 26.3 + 26.4 兼容（含 `overlay_26_4` 着色器层）、可上下滚动任务树示例 `demo-quest-tree`（含新绘 27×27 圆框/9×9 连线/16×16 问号像素图、YAML `Tooltip` 与底部原生 `Footer`）、BetterHud 风格统一资源包托管（全屏免独立 HTTP、支持显式 `ItemsAdder`/`Nexo`/`Oraxen` 与 `OutputPath`/`OutputType`）及 6 项热路径与内存性能优化。

## 后续规划
- [ ] 待 Paper 26.4 正式版发布后，将 dev-bundle 从 `26.4.build.71-alpha` 切至对应 stable 构建并复核。
- [ ] 补充 26.4 真实原版客户端截图验证（任务树滚轮滑动、全屏与转场）。
- [ ] `DialogCanvas`（~870 行）与 `MenuDialog`（~820 行）列入后续模块化拆分候选。
