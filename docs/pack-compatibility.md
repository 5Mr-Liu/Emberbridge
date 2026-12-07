# 四个 Forge 1.12.2 整合包的兼容性实测

2026-12-06，Windows x64，OpenJDK 25.0.2。四个 HMCL 实例均使用各自启动器旁的 `emberbridge-0.2.jar`。实测构建 SHA-256 为 `8684636edc6eaf25f76e91f87957d866c788e5962b674a41d6fd8cd3d55d31a5`。

| 实例 | Forge 构建 | FML 加载数 | 最终构建验证的世界 | 观测到的服务端 / 客户端游戏刻 |
| --- | ---: | ---: | --- | ---: |
| Dregora30 | 2860 | 282 | 原有 DregoraRL 存档副本，在历史崩溃区域移动 | 713 / 673 |
| RLCraft 2.10 Public Alpha Test v2 | 2860 | 219 | 重新进入测试期间创建的生存存档 | 241 / 99 |
| DregoraP | 2860 | 274 | 原有 DregoraRL 存档副本 | 256 / 291 |
| RPG-V0.97 | 2864 | 274 | 重新进入测试期间创建的生存存档 | 240 / 206 |

测试使用本地身份，从命令行按各实例的 HMCL 类路径、JVM 内存参数、原有模组和配置启动游戏副本。探针记录主菜单、玩家加入和两端游戏刻推进。四个客户端均正常退出，退出码为 0，并确认该次运行写入了 `level.dat` 和区块区域文件。表中记录为短时单人集成服测试。

## 修复

- **OpenTerrainGenerator 雾效。** Dregora30 的历史崩溃发生在渲染线程读取集成服务端的区块表时。EmberBridge 将 OTG 客户端雾效采样改为读取当前客户端世界已加载位置的群系。Dregora30 使用最终构建在 Z = −3719.71、X = −3295.01 至 −3007.01 的四个点完成验证，探针记录到了实际的雾效采样。
- **FermiumASM 权限缓存。** 在 Dregora30 和 DregoraP 中，`NormalReflector` 访问 JDK 25 的 `SecureClassLoader.pdcache` 和 `Permission.name` 失败，导致缓存处理反复抛出异常。EmberBridge 让加载该反射工具的模块访问 `java.security`。最终运行中两包都完成了缓存处理。
- **HMCL 实例配置。** 将三个实例的旧版 Agent 引用替换为各自目录下的当前 JAR，并核对四个实例选用的 Java 路径和 JAR 摘要。

工作区内的完整控制台记录在 `run/pack-compat/baseline/{d30,d210,dp,rpg}/release.log`。每个目录的 `release-result` 记录退出码和存档校验结果。更新前的实例设置及被替换的旧 JAR 备份在 `run/pack-compat/preinstall/`。
