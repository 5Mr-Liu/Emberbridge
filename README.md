# EmberBridge（薪桥）

**简体中文** · [English](README.en.md)

EmberBridge 让 Minecraft 1.12.2 的 Forge 客户端和专用服务端运行在 64 位 JDK 25 上。它在 Forge 加载模组前接入，适配 LaunchWrapper 的类加载、Forge 的 Pack200 补丁解包和旧版反射调用。游戏、Forge 和模组继续从实例自己的 JAR 加载。

## 用 HMCL 启动

1. 准备已安装 Forge 的 Minecraft 1.12.2 实例。下载 Release 附件 `emberbridge-1.0.jar`，放在 `mods` 目录以外的固定位置。
2. 在 **实例设置 → Java** 选择 64 位 JDK 25。在 **高级设置 → Java 虚拟机参数** 追加下面这一项，把路径替换为下载位置。路径有空格时保留整项外侧的引号。

   ```text
   "-javaagent:D:/Games/EmberBridge/emberbridge-1.0.jar"
   ```

3. 正常启动。日志出现 `[EmberBridge] client agent java=25` 即表示 Agent 已加载。如果 HMCL 提示 1.12.2 应使用 Java 8，请确认本实例选的是 JDK 25，再启用实例高级设置中的「不检查 Java 虚拟机与游戏的兼容性」。

## 命令行启动

内存优化默认启用。光照数组延迟分配、建表临时映射复用、方块状态共享索引和客户端资源分批处理分别支持 JVM 开关 `-Demberbridge.lazyLight=false`、`-Demberbridge.stateTableBuild=false`、`-Demberbridge.sharedStates=false`、`-Demberbridge.batchResources=false`。修改后重启实例。[内存实测与复现](docs/memory-results.md) · [光照实测](docs/light-memory.md)

Forge 在监听器注销后会刷新受影响的事件缓存，使资源重载前的处理器和配方能够回收。此修复默认开启，可用 `-Demberbridge.listenerCache=false` 关闭后重启实例。[RLCraft 重载实测](docs/rlcraft-heap-attribution.md)

**专用服务端**　把 `emberbridge-1.0.jar` 放到已安装的 Forge 服务端目录，与 Forge JAR 同级。在该目录用 JDK 25 运行一条命令：

```sh
java -jar emberbridge-1.0.jar server
```

**客户端**　已有 Forge 客户端启动命令时，把 Java 换成 JDK 25，在 `-cp` 前加上面 HMCL 示例中的 `-javaagent` 参数即可。[独立客户端与自定义依赖清单](docs/launch.md)
