plugins { java }
version = "1.0"
repositories { mavenCentral() }
dependencies {
    implementation("org.glavo:pack200:0.3.0")
    compileOnly("com.google.guava:guava:21.0") { isTransitive = false }
}
java { sourceCompatibility = JavaVersion.VERSION_25 }
tasks.jar {
    eachFile {
        if (path == "com/google/common/collect/EmberStateTable.class") path = "emberbridge/templates/state-table.bin"
    }
    manifest.attributes("Main-Class" to "emberbridge.bootstrap.Bootstrap",
        "Launcher-Agent-Class" to "emberbridge.agent.EmberAgent",
        "Premain-Class" to "emberbridge.agent.EmberAgent")
    from(configurations.runtimeClasspath.get().map { zipTree(it) }) {
        exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/**/module-info.class")
    }
}
