plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }

val outDir = layout.buildDirectory.dir("selftest").get().asFile.path
val protocolTest = tasks.register<JavaExec>("protocolTest") { classpath = sourceSets["test"].runtimeClasspath; mainClass.set("com.usbprint.core.SelfTestKt"); args(outDir) }
val editingTest = tasks.register<JavaExec>("editingTest") { classpath = sourceSets["test"].runtimeClasspath; mainClass.set("com.usbprint.core.EditingTestKt"); args(outDir) }
val memoryTest = tasks.register<JavaExec>("memoryTest") { classpath = sourceSets["test"].runtimeClasspath; mainClass.set("com.usbprint.core.MemoryBudgetTestKt") }
tasks.register("selfTest") { dependsOn(protocolTest, editingTest, memoryTest) }
