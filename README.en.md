# EmberBridge

[简体中文](README.md) · **English**

EmberBridge runs Minecraft 1.12.2 Forge clients and dedicated servers on a 64-bit JDK 25. It starts before Forge loads mods and adapts LaunchWrapper class loading, Forge's Pack200 patch decoder, and calls to legacy reflection APIs. The game, Forge, and mods load from the JARs supplied by your instance.

## Launch with HMCL

1. Start with a Minecraft 1.12.2 instance that has Forge installed. Download the `emberbridge-1.0.jar` release asset and store it in a permanent location outside the instance's `mods` directory.
2. In the instance settings, select a **64-bit JDK 25**. Under **Advanced settings → JVM arguments**, append the following argument. Replace the example path with your own and keep the quotes if it contains spaces.

   ```text
   "-javaagent:D:/Games/EmberBridge/emberbridge-1.0.jar"
   ```

3. Launch the instance. The line `[EmberBridge] client agent java=25` in the log confirms that the agent loaded. If HMCL prompts for Java 8, verify the selected Java version and enable the instance's advanced option to skip the Java/game compatibility check.

## Command-line launch

Lazy chunk lighting arrays, reusable state construction maps, shared block state indices and client resource batching are enabled by default. Each can be disabled with its JVM property set to `false`: `emberbridge.lazyLight`, `emberbridge.stateTableBuild`, `emberbridge.sharedStates` or `emberbridge.batchResources`. Restart the instance to apply the setting. [Memory measurements](docs/memory-results.md)

Forge refreshes affected event caches when a listener is unregistered so handlers and recipes from a previous resource load can be collected. This fix is enabled by default. Set `-Demberbridge.listenerCache=false` and restart to disable it. [RLCraft reload measurements](docs/rlcraft-heap-attribution.md)

**Dedicated server.** Place `emberbridge-1.0.jar` next to the Forge JAR in your installed server directory. From that directory, run this command with JDK 25.

```sh
java -jar emberbridge-1.0.jar server
```

**Client.** If you already have a Forge client launch command, use JDK 25 and insert the `-javaagent` argument from the HMCL example before `-cp`. [Standalone clients and custom classpaths](docs/launch.md)
