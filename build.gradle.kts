plugins { java }
version = "0.1.5"
repositories { mavenCentral() }
dependencies { implementation("org.glavo:pack200:0.3.0") }
java { sourceCompatibility = JavaVersion.VERSION_25 }
tasks.jar {
    manifest.attributes("Main-Class" to "emberbridge.bootstrap.Bootstrap",
        "Launcher-Agent-Class" to "emberbridge.agent.EmberAgent",
        "Premain-Class" to "emberbridge.agent.EmberAgent")
    from(configurations.runtimeClasspath.get().map { zipTree(it) }) {
        exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/**/module-info.class")
    }
}
