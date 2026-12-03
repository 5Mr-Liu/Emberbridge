# EmberBridge 架构

单个 Gradle Java 工程，项目 ID 为 `emberbridge`。Minecraft 1.12.2 客户端与专服共用一个分发 JAR 和同一份 Forge 2864 补丁代码。实例提供游戏参数、资源和工作目录。依赖顺序来自显式清单或专服 Forge JAR 的清单。[启动方法](../README.md)

## 启动顺序

1. `java -jar` 先调用 `EmberAgent.agentmain` 保存 Instrumentation，再进入 `Bootstrap.main`。
2. Bootstrap 根据有序依赖建立命名为 `emberbridge-launch` 的 URLClassLoader，注册目标类转换器。使用 `server` 快捷入口时，先使用当前目录的 `classpath.txt`，缺省时从同目录 Forge 服务端 JAR 的 `Class-Path` 读取依赖。客户端调用 Launch.main 并传入 FMLTweaker，专服交给 ServerLaunchWrapper 添加 FMLServerTweaker。
3. Launch 创建原版 LaunchClassLoader，设置线程上下文加载器并执行原 Tweaker 链。Launch、ITweaker、LaunchClassLoader 本身及 Forge 启动 Tweaker 由同一个外层加载器定义。Forge 类仍从官方 JAR 加载。
4. LaunchClassLoader 构造时把 `emberbridge.bridge.` 加入自身类加载排除列表。桥接方法与其依赖由应用加载器定义。Forge 的旧 ASM 扫描有序游戏 URL。解码器只随 EmberBridge 分发。

## 定向改写

`ForgePatches` 根据目标类名与加载器选择补丁，以 JDK 25 Class-File API 改写内存字节码。普通游戏方法继续由 JVM 执行。

| 目标 | 实现 |
| --- | --- |
| CoreModManager.handleCascadingTweak | 将 Tweaker 的 JAR 追加到定义 LaunchClassLoader 的加载器。随后 Forge 继续向游戏加载器追加 URL、入队 Tweaker 并记录排序值。Windows 原生 Instrumentation 接口拒绝有效路径时，Agent 通过应用加载器的 `appendToClassPathForInstrumentation(String)` 传递原路径 |
| FMLTweaker 构造器 | 处理 FMLSecurityManager 的构造与安装，保留构造器的其他初始化。Forge 自身的退出调用链继续工作 |
| ClassPatchManager.setup | 将 Pack200 解包改接 Pack200Bridge。Forge 负责 LZMA、分端选择、补丁校验和应用 |
| ObjectHolderRef | 将旧式字段访问器调用改接 HolderFields。保留 Forge 扫描时所需的 static final 修饰符；在 JDK 25 上用 Unsafe 写入注册表对象引用 |
| EnumHelper | 用 MethodHandles 查找和调用真实枚举构造器。Forge 定位和扩展 values 数组，桥接实现更新引用并清理 JDK 25 的枚举缓存。能力注入通过同一字段写入路径工作 |
| 专服退出 | 初始化失败和崩溃路径调用 finalTick 时记录失败状态，在 DedicatedServer 原有退出位置传递退出码，让保存流程先执行 |

## MixinBooter 11.18

MixinBooter 将 Mixin 服务、ASM 工具类和加载跟踪器委托给定义 Launch 的加载器。它的早期安装方法在 Java 8 中通过系统 URLClassLoader 追加自身 JAR。在 JDK 25 中，EmberBridge 从实际加载的插件取得 JAR URL。独立入口将其追加到 LaunchPathLoader，HMCL 的 Java Agent 入口通过 Instrumentation 将其追加到应用加载器。游戏和其他模组仍经过原有的 LaunchClassLoader 转换链。

`InitPhaseTrigger` 在 Forge 校验 Minecraft 时通过 FMLLog 的代理触发 INIT。适配代码复用 HolderFields 写入和恢复原日志字段，保留 MixinBooter 的触发条件、写后检查及阶段切换。

## RPG-V0.97 的运行时适配

Forge 注册表的静态终值引用在写入前先初始化其声明类，避免随后执行的静态初始化覆盖已注入的对象。`ASMEventHandler` 生成订阅器包装类时保留接口方法的调用类型，以支持 Wizardry 在接口上声明的事件处理器。

第三方适配也在类定义时执行。`ForgePatches` 指定类名和方法，`LegacyMods` 提供这些调用点共用的改写。ConfigAnytime 使用目标类的 MethodHandles 查找权限，LibrarianLib 按随包实际加载的 Gson 版本解析类型助手，Future MC 用 StackWalker 取代已移除的调用者查询。对 FoamFix，将 NIO 缓冲区排除出模型字段递归去重。已有字段注入和客户端渲染钩子按各自调用点适配。

## 文件职责

- `src/main/java/emberbridge/bootstrap/` 与 `agent/` 提供启动入口和 Agent 注册。
- `src/main/java/emberbridge/patch/forge2864/` 保存版本相关改写，`bridge/` 保存其可调用的实现。
- `src/main/resources/META-INF/licenses/` 包含 Pack200 许可文本与对应源码。
- `verification/prepare.py` 从现有游戏安装生成分端 classpath 清单，提取客户端 natives。
- `verification/compare_pack.py`、`Unpack.java` 和 `ForgeProbe.java` 分别用于 Java 8 解包对照及实际游戏类加载器、枚举扩展验证。验收工具独立于分发 JAR。
- 0.1.5 的整合包适配见[发行说明](releases/v0.1.5.md)。
- 0.2 的 UUID 常量适配范围和实测结果见[发行说明](releases/v0.2.md)。
