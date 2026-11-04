# Dialog 自动背景镜头

原生 Dialog 保留鼠标点击，背景镜头按环绕或路线自动移动。打开 `/dmenu open demo-camera`（环绕）或 `/dmenu open demo-camera-path`（路线）。演示在右侧放置控件，并留出透明背景；可使用现有皮肤修改布局，无需新客户端模组。

在 Version 3 目录格式的 `menus/<菜单ID>.yml` 根节点加入 `Camera`，与 `Pages` 同级。支持 settings、settings-demo、canvas 和 quest-demo；所有页面共享同一镜头。旧 simple / legacy、独立 templates 以及 fullscreen 不支持此字段。不写 Camera 或使用 `Camera: {Mode: none}` 时保持普通视角。

```yaml
Camera:
  Mode: orbit
  Relative: true
  Duration: 20
  Loop: true
  Center: [0, 0, 0]
  Radius: 6
  Height: 3
  StartAngle: 0
```

`Relative: true`（默认）以打开时玩家的眼睛位置为原点，X/Y/Z 使用世界坐标轴，不跟随玩家朝向；false 使用当前世界的绝对坐标。环绕始终看向 Center，Height 是高于中心的高度，Radius 是水平半径。StartAngle 的 0° 位于中心东侧，90° 位于南侧，沿角度递增移动。Duration 为一圈或整条路线的秒数（1–3600，默认20），受服务端 tick 速率影响。Loop 默认 true；false 播放一次后停在终点，菜单仍可点击。

```yaml
Camera:
  Mode: path
  Relative: true
  Duration: 20
  Loop: true
  Points:
    - [6, 3, 0, 90, 25]
    - [0, 4, 6, 180, 25]
    - [-6, 3, 0, 270, 25]
    - [0, 4, -6, 360, 25]
```

路点为 `[X, Y, Z, Yaw, Pitch]`，2–32 个，各段平均分配总时长。位置及俯仰角线性插值，Yaw 沿最短方向转动；循环包含末点返回首点的一段。Minecraft 的 Yaw 0° 朝南、90° 朝西，Pitch 正值向下。Yaw / StartAngle 为 -360–360，Pitch 为 -90–90。Radius 为0.5–48，Height 为-48–48；数值必须有限，布尔值使用 true / false，不接受未知或其他模式的字段。

同菜单的刷新、翻页和搜索保留镜头及进度。切换菜单、点击关闭、ESC、外部 Dialog / 关闭包 / 摄像机接管、移动、传送、受伤、死亡、切换游戏模式、打开物品栏、退出、成功重载或插件停用都会清理镜头；无效重载保留旧会话。外部摄像机接管时不会抢回视角。单次会话最多十分钟。

镜头只对查看者发送一个空 TextDisplay，不加入世界，不改变玩家位置、模式、背包或装备。玩家身体仍在原处，世界继续运行。路线必须在打开位置64格内，保持在当前世界已加载区块和建筑高度范围内；不会强制加载区块。玩家已有其他摄像机、死亡、睡眠或乘坐载具时拒绝打开；进入未加载区域时关闭并恢复视角。

画布尺寸、按钮与文字仍由原菜单配置控制。原版背景模糊由客户端设置决定；想看清移动场景可调低菜单背景模糊。镜头不会修改此客户端设置。已有安装可从同版本发布 JAR 的 `catalog/menus/` 提取两个演示文件到 `plugins/DialogMenu/menus/`，再执行 `/dmenu check`、`/dmenu reload`，不会自动覆盖现有菜单。
