# 构建 DialogMenu（公开版）

## 构建环境
- JDK 25 工具链，输出 Java 21 字节码；通过 `paperweight-userdev` 绑定 Paper `26.3.build.142-beta`（`dev-bundle`）作为编译与 NMS 边界。
- 共享底座 Keystone `0.4.0` 从 `libs/keystone-0.4.0.jar` 经 `keystoneRuntime`（剔除根 `LICENSE`）打包并重定位至 `online.toraka.dialogmenu.libs.keystone`，经 Shadow `minimize` 裁剪未达类。
- `cn.gtemc:itembridge:1.0.32` 打包并重定位至 `online.toraka.dialogmenu.library.itembridge`；PlaceholderAPI 与 Netty 均为 `compileOnly`。

## 常用命令
- `./gradlew --no-daemon formatSources`：应用固定版 google-java-format（AOSP）源码格式。
- `./gradlew --no-daemon build`：执行格式检查、编译、全部 JUnit 5 单元测试及 Shadow 打包，生成 `dist/DialogMenu-<version>.jar`。
- 临时构建缓存输出到 `~/.gradle-builds/DialogMenu`，避免 OneDrive 文件锁冲突。

## 发布与边界
- 本仓库为公开版 DialogMenu，与私有版 `plugins-private/DialogMenu` 严格分离；发布产物与 `dist/SHA256SUMS.txt` 须对应同一构建提交与标签。
- `probe`、`animationProbe`、`cameraProbe` 仅用于隔离协议探针，不打包进生产 JAR。
