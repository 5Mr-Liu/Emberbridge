# RLCraft 2.10 的 Java 堆归因

2026-12-06，Windows x64，RLCraft 2.10 Public Alpha Test v2，219 个模组，Minecraft 1.12.2，Forge 14.23.5.2860，JDK 25.0.3+9。G1，最大堆 7 GiB，开启紧凑对象头，使用 EmberBridge 默认内存优化。测试使用整合包实例和已有世界的副本。

## 三个时点

| Java 堆，单位 MiB | 首次主菜单 | 主菜单资源重载一次后 | 固定路线探索后 |
| --- | ---: | ---: | ---: |
| JVM 在 GC 后报告的已用堆 | 1,498.93 | 1,974.58 | 1,718.70 |
| Recurrent Complex 的 401 份结构 NBT | 154.38 | 154.38 | 154.39 |
| Forge 和原版模型注册表、烘焙及查询缓存 | 124.82 | 172.63 | 125.13 |
| Mixin 默认注入组 | 73.03 | 73.03 | 77.26 |
| JEI 搜索后缀树 | 22.33 | 44.66 | 35.55 |
| 原版结构模板实例 | 0.32 | 0.32 | 1.23 |
| Ruins 的结构模板实例 | 0 | 0 | 22.92 |

首次主菜单与探索数据来自同一次启动。加载完成后在主菜单等 5 秒，随后进入存档，以旁观模式在高度 150、Z = 9832 处，从 X = 1912 到 2424 每隔 64 格传送一次。每站等 9 秒并校验实际坐标，终点再等 12 秒。视距为 10 区块。重载数据来自独立启动，在主菜单主动重载资源并在渲染线程测量，与先前测得 1,977.15 MiB 的对照处于同一阶段。[上一轮测试](memory-results.md)

三份快照均使用 HotSpot 的 live heap dump。表内第一行取自 JVM。分类数字取自 Eclipse MAT 1.17 的对象图，按组移除所选对象，再计算从 GC Roots 失去可达性的对象大小。按 Java 强引用复算时，遍历排除了 `java.lang.ref.Reference.referent` 边，同一对对象间的其他强引用仍保留。表中各组两种算法的结果一致。MAT 根据 HPROF 估算对象大小，分类数字不能代替 JVM 对功能开关的 A/B 实测，各行也不能直接相加。[MAT 快照 API](https://help.eclipse.org/latest/topic/org.eclipse.mat.ui.help/doc/org/eclipse/mat/snapshot/ISnapshot.html)

## 重载后旧 JEI 配方的持有者

重载后有两代 `GuiEventHandler` 和 `RecipeRegistry`。JEI 的 `Internal.guiEventHandler` 已指向新处理器。旧处理器单独保留了 **448.85 MiB**，其中旧配方注册表占 448.85 MiB（四舍五入）。它保留的对象包括 563,882 个 `ItemStack`、1,333,124 个 `NBTTagCompound`，以及这些对象使用的映射和数组。同期两代 JEI 搜索后缀树共 44.66 MiB。

排除软、弱引用后，最短持有路径经过以下字段。

```text
GuiOpenEvent.LISTENER_LIST
  → ListenerListInst.listeners
  → IEventListener[] 中的 ASMEventHandler
  → 旧 GuiEventHandler.recipeRegistry
  → 旧 RecipeRegistry
```

本地 JEI 4.16.1.1012 在替换处理器时已经调用 `EVENT_BUS.unregister(old)`。Forge 从按优先级保存的列表里删除监听器，给合并数组打上待重建标记，下次查询这个事件时才替换数组。因此，即使注册关系已解除，上一次派发用过的数组仍可能持有旧实例。[Forge 1.12.x ListenerList](https://github.com/MinecraftForge/MinecraftForge/blob/1.12.x/src/main/java/net/minecraftforge/fml/common/eventhandler/ListenerList.java)

另外两次独立启动用弱引用跟踪每轮重载前的处理器和配方注册表。在只等待的运行中，首次主菜单为 1,497.42 MiB，一次重载 30 秒后为 1,982.33 MiB，二次重载 30 秒后为 2,443.22 MiB。每次采样前都请求 GC，两代旧配方注册表在最后一次采样仍然存活。第二代旧处理器已回收，因此第二轮增长的完整持有路径仍待单独归因。

在另一次启动中，先重载一次并等待 30 秒。随后在客户端线程对 Forge 主事件总线上已建过缓存、且已标记为需要重建的事件列表调用原有的 `getListeners(0)`。本次实际调用了 3 个列表。探针没有派发事件，也没有改动 JEI 注册表。

| 同一进程的采样点 | GC 后已用堆（MiB） | 旧处理器、旧配方注册表 |
| --- | ---: | --- |
| 重载后 30 秒，刷新前 | 1,984.84 | 均存活 |
| 刷新后 5 秒 | 1,545.31 | 均已回收 |
| 刷新后 30 秒 | 1,545.37 | 均已回收 |

这次诊断干预让主菜单存活堆下降 **439.47 MiB（22.14%）**。

## Forge 监听器缓存修复

EmberBridge 默认开启 `emberbridge.listenerCache`。Forge 成功移除监听器后，沿原有的子事件列表刷新已经建立的派发数组。新的派发按原优先级读取新数组，正在进行的派发继续用它已经取得的数组。尚未使用的子事件仍在首次派发时建表。该改动位于公共事件总线代码，客户端和专服均可使用。使用 `-Demberbridge.listenerCache=false` 并重启即可恢复 Forge 原有行为。

回归探针在 Forge 2860 和 2864 上分别验证了开关两种配置，覆盖父子事件继承、派发期间注销、重新注册、不同事件总线的隔离，以及从多个事件列表注销同一监听器的入口。[回归探针](../verification/ListenerCacheProbe.java)

使用同一个构建出的 JAR，以默认配置和 `-Demberbridge.listenerCache=false` 分别独立启动一次 RLCraft 2.10。两组都加载了 219 个模组，在主菜单连续重载两次。每轮重载结束后等待 30 秒，再请求 GC 并读取 JVM 已用堆。探针只以弱引用观测旧 JEI 处理器和配方注册表，刷新缓存完全由 Forge 的注销路径触发。

| JVM 存活堆（MiB） | 关闭 | 默认开启 | 减少量 |
| --- | ---: | ---: | ---: |
| 首次主菜单 | 1,494.76 | 1,495.05 | −0.29 |
| 第一次重载后 | 1,982.13 | 1,542.38 | 439.75（22.19%） |
| 第二次重载后 | 1,997.91 | 1,542.71 | 455.20（22.78%） |

关闭时，第二次重载后第一代旧处理器和配方注册表仍然存活，第二代已回收。开启时，每次重载后 5 秒的首次采样就观察到当轮旧对象已回收。上方诊断运行和本次关闭组在第二次重载后存活的代数不同，因此以同构建开关配对报告收益。另用该构建启动 Forge 2864 专服，成功加载原有存档的副本、保存并正常退出。

## 首次启动和普通游玩

**Mixin 注入记录。** FermiumBooter 1.4.1 携带的 Mixin 0.8.7 把没有声明注入组的成员加入静态 `InjectorGroupInfo.Map.NO_GROUP.members`。这条链在首次主菜单保留 73.03 MiB，探索后为 77.26 MiB。通用改动可以限定在这一个占位组的成员登记上。有名称的组仍需要按原语义统计和校验注入次数。该数值是本包中对象的保留量。[Mixin 0.8.7 实现](https://github.com/SpongePowered/Mixin/blob/0.8.7/src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectorGroupInfo.java)

**结构模板。** Recurrent Complex 注册表本身在首次主菜单保留 158.30 MiB，其中 401 个 `GenericStructure.worldDataCompound` 对象共同保留 154.38 MiB。探针按对象身份去重，通过游戏自带的压缩 NBT 写入器逐个序列化，共 **5,836,245 字节（5.57 MiB）**。401 份重新读入后逐一与原对象比较，全部相等。两种表示相差约 148.81 MiB，具体实现还需计入索引、正在使用的解码结果与解码成本。可复用的部分是冷模板 NBT 的存储，把接入点放在各模板持有者处。`size()` 应能直接读取尺寸。展开、编辑、复制和保存要保留可写 NBT 的语义。原版模板在本路线只占 1.23 MiB，Ruins 的 776 份模板另占 22.92 MiB。[Recurrent Complex 的尺寸、构造和复制路径](https://github.com/Ivorforce/RecurrentComplex/blob/master/src/main/java/ivorius/reccomplex/world/gen/feature/structure/generic/GenericStructure.java)

**模型。** 统计包含 `ModelManager` 的烘焙注册表、`BlockModelShapes` 的状态映射、Forge 物品模型映射、`ModelLoaderRegistry` 和 `ModelLoader` 的模型及资源索引。首次主菜单和探索快照各有 23 个不同的缓存根，重载快照有 34 个。按根集合计算保留量处理了缓存间共享的模型。该口径覆盖上述注册表，不包含所有模组的专用实体渲染器和显存。

在重载后的独立客户端，注册表有 40,224 个条目、22,511 个不同的模型实例。从进入存档前到上述路线结束，在 `ModelManager.func_174953_a`、`BlockModelShapes.func_178125_b` 和 `ItemModelMesher.func_178089_a` 三处返回值中见到 453 个注册模型实例，占 2.01%。这次短程旁观没有浏览 JEI，也没有统计模组直接读取模型的路径。模型大小和共享几何不同，命中比例不能直接换算成字节。动态烘焙仍值得在以客户端模型为主的整合包中单独验证。[VintageFix 的动态模型实现说明](https://github.com/embeddedt/VintageFix/wiki/Config-options)

## 原始记录

本次本地记录位于 `run/heap-attribution/`。三个时点的对象分组与字节数分别见 `menu-groups.tsv`、`hot/reload-groups.tsv` 和 `explored-groups.tsv`。组的字段选择见 `groups.tsv`，旧、新 JEI 实例及 GC 根路径见 `hot/jei-paths.txt`。固定路线、模板往返校验和模型计数在 `game/test.log` 及 `hot/game/test.log` 的 `PROFILE` 行中。

连续重载的弱引用观测见 `jei/game/test.log`，手动刷新前后的诊断测量见 `refresh/game/test.log`。本报告记录 Java 堆。进程工作集、显存和帧时间需要另外测量。

构建产物对照的完整日志位于 `listener-build/default/game/test.log` 和 `listener-build/off/game/test.log`，各采样点标记为 `PROFILE JEI`。
