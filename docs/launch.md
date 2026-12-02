# 命令行启动 · Command-line launch

## 标准 Forge 专服 · Standard Forge server

把 EmberBridge JAR 放到已安装的 Forge 专服目录，与 Forge JAR 同级，使用 JDK 25 在此目录执行：

Place the EmberBridge JAR next to the installed Forge server JAR. From that directory, run the following with JDK 25.

```sh
java -jar emberbridge-0.1.5.jar server
```

入口默认使用 `nogui`。如果当前目录已有 `classpath.txt`，会采用其中的顺序。否则会读取 Forge JAR 清单里的依赖和 Minecraft 服务端 JAR 路径。首次启动按 Minecraft 提示处理 EULA，控制台出现 `Done` 后可连接，输入 `stop` 保存并关闭。

The shortcut starts the server with `nogui`. It uses an existing `classpath.txt` in the working directory when present. Otherwise it reads the library and Minecraft server JAR paths from Forge's manifest. Follow Minecraft's EULA prompt on first launch. Connect after `Done` appears and enter `stop` to save and shut down.

## 自定义安装 · Custom installations

对于独立客户端或依赖放在其他位置的专服，安装 Python 3.9 或更新版本，将 `JAVA_HOME` 指向 JDK 25。从仓库根目录执行对应端的准备命令，把下列路径改为实际位置。脚本生成每行一个 JAR 的 UTF-8 清单，并为客户端提取 natives。整合包如有自定义依赖顺序，可以沿用其启动器的有序 classpath。

For standalone clients or servers with an external library directory, use Python 3.9 or newer and set `JAVA_HOME` to JDK 25. Run the preparation command for your side from the repository root, substituting your own paths. The script writes a UTF-8 list with one JAR per line and extracts the client natives. For packs with a custom dependency order, supply the ordered classpath from the pack's launcher.

```powershell
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
$bridge = 'D:/Games/EmberBridge/emberbridge-0.1.5.jar'
$libs = 'D:/Games/Minecraft/libraries'
$forge = Join-Path $libs 'net/minecraftforge/forge/1.12.2-14.23.5.2864/forge-1.12.2-14.23.5.2864.jar'
$assets = 'D:/Games/Minecraft/assets'

python verification/prepare.py server --forge $forge --libraries $libs --game D:/Games/Minecraft/server/minecraft_server.1.12.2.jar --out run/server
python verification/prepare.py client --forge $forge --libraries $libs --game D:/Games/Minecraft/versions/1.12.2/1.12.2.jar --vanilla-json D:/Games/Minecraft/versions/1.12.2/1.12.2.json --out run/client
```

### 使用自定义清单的专服 · Server with a custom classpath

在同一 PowerShell 会话中执行。首次启动按 Minecraft 提示处理 EULA。控制台出现 `Done` 后即可连接，输入 `stop` 保存并关闭。

In the same PowerShell session, run the server. Follow Minecraft's EULA prompt on first launch. Connect after the console prints `Done`. Enter `stop` to save and shut down.

```powershell
Push-Location run/server
& $java -Xmx2G -jar $bridge server classpath.txt nogui
Pop-Location
```

### 独立客户端 · Standalone client

以下命令使用本地测试身份进入主菜单。日常使用 HMCL 时，启动器会提供已登录账户的会话参数。

This example opens the main menu with a local test identity. For normal HMCL use, the launcher provides the signed-in account's session arguments.

```powershell
Push-Location run/client
& $java -Xmx2G '-Djava.library.path=natives' -jar $bridge client classpath.txt --gameDir . --assetsDir $assets --assetIndex 1.12 --version 1.12.2 --username LocalPlayer --uuid 00000000000030008000000000000001 --accessToken 0 --userType legacy
Pop-Location
```
