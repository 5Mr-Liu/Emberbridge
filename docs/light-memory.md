# 光照数组延迟分配

客户端和专服默认启用光照数组延迟分配。使用 JVM 参数 `-Demberbridge.lazyLight=false` 可以单独关闭。日志出现 `[EmberBridge] lazy light arrays enabled` 表示已对游戏类应用改写。

Forge 2864 的默认 NibbleArray 构造器为 4,096 个四位值分配 2,048 字节。启用实验后，新建实例读零和写零都可以延后这次数组分配。首次写入非零值或请求可写的底层数组时才分配，随后调用都取得同一数组。使用已有 byte[] 构造的实例保留传入数组，因此从旧存档读取的这部分数据仍占原来的空间。

## 配对结果

Windows x64、JDK 25.0.3+9、紧凑对象头开启。两组使用同一份 EmberBridge 构建。

| 测量 | 关闭 | 开启 |
| --- | ---: | ---: |
| 固定负载，8,192 个光照对象，其中四分之一写入非零值。仅统计底层数组的有效载荷 | 16 MiB | 4 MiB |
| Forge 2864 专服，加载同一旧存档副本到 Done 后的 GC 存活堆，三次运行 | 119.71 / 119.40 / 119.26 MiB | 120.14 / 119.78 / 119.62 MiB |

专服三组配对都测得开启后略高，存活堆中位数高 0.38 MiB。收窄构造器的改写范围后，最终构建追加一组复测，关闭和开启分别为 119.96 和 119.73 MiB。旧存档待机时没有出现稳定的存活堆收益。固定负载另外验证了所有 4,096 个索引、越界异常、外部数组修改和并发首次请求底层数组。专服另在两种配置下分别放置萤石、保存、退出，再重开存档并校验该位置的方块。大型整合包客户端的帧时间和模组改写过的光照路径尚待实测。

## 复现

在项目根目录用 JDK 25 构建。专服基准需要已停止、已能通过 EmberBridge 启动、带 `classpath.txt` 的测试实例。脚本为每次启动制作独立副本，交错切换开关，保存每次的日志和类直方图。输出目录选在实例目录外。路径参数依次是 JDK、分发 JAR、实例和输出目录。

```powershell
.\gradlew.bat build
python verification/compare_light.py "$env:JAVA_HOME" build/libs/emberbridge-0.2.jar run/server run/light-verification
```

固定负载探针使用 ForgeGradle 的 Minecraft 1.12.2 SRG 命名游戏 JAR。将 `$srgJar` 指向 MCP joined/rename 生成的 output.jar 后运行。

```powershell
foreach ($toggle in 'false','true') {
    & "$env:JAVA_HOME/bin/java" '-XX:+UseCompactObjectHeaders' "-Demberbridge.lazyLight=$toggle" '-javaagent:build/libs/emberbridge-0.2.jar' -cp $srgJar verification/LightProbe.java
}
```
