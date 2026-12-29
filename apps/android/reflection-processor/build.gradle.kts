plugins {
    id("java-library")
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    annotationProcessor("com.google.auto.service:auto-service:1.1.1")
    compileOnly("com.google.auto.service:auto-service:1.1.1")
    implementation("com.squareup:javapoet:1.13.0")
}

val generatedAnnotations = layout.buildDirectory.dir(
    "generated/sources/pcpAnnotations/java/main"
)

val syncSandboxAnnotations by tasks.registering(Sync::class) {
    from(rootProject.file("app/src/main/java")) {
        include(
            "com/pcptoolkit/sandbox/reflection/annotation/**/*.java"
        )
    }
    into(generatedAnnotations)
}

sourceSets.named("main") {
    java.srcDir(generatedAnnotations)
}

tasks.named("compileJava") {
    dependsOn(syncSandboxAnnotations)
}
