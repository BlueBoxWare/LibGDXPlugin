import org.gradle.kotlin.dsl.support.uppercaseFirstChar
import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.GenerateLexerTask
import org.jetbrains.intellij.platform.gradle.tasks.GenerateParserTask
import org.jetbrains.intellij.platform.gradle.tasks.PatchPluginXmlTask
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("java")
    id("maven-publish")
    id("org.jetbrains.kotlin.jvm") version "2.4.0"
    id("com.github.blueboxware.tocme") version "1.8"
    id("org.jetbrains.intellij.platform") version "2.19.0"
    id("org.jetbrains.intellij.platform.grammarkit") version "2.20.0"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
        jetbrainsRuntime()
    }
}

dependencies {
    intellijPlatform {
        intellijIdea(providers.gradleProperty("platformVersion")) {
            useInstaller = true
        }
        bundledPlugins(providers.gradleProperty("platformBundledPlugins").map { it.split(',') })
        bundledModules(providers.gradleProperty("platformBundledModules").map { it.split(',') })
        jetbrainsRuntime()
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.Plugin.Java)
    }
    testImplementation("org.opentest4j:opentest4j:1.3.0")
    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        ideaVersion {
            sinceBuild = providers.gradleProperty("platformVersion")
            untilBuild = provider { null }
        }
    }
    pluginVerification {
        ides {
            create(IntelliJPlatformType.IntellijIdea, providers.gradleProperty("platformVersion").get())
//            create(IntelliJPlatformType.IntellijIdea, "LATEST-EAP-SNAPSHOT")
//            recommended()
        }
    }
}

sourceSets {
    main {
        java.srcDirs("gen")
        java.srcDirs("src/main/kotlin")
        java.exclude("com/gmail/blueboxware/libgdxplugin/annotations/**")
        resources.srcDirs("resources")
    }

    create("annotations") {
        java {
            srcDir("src/main/java")
        }
    }

}

interface FileSystem {
    @get:Inject
    val fs: FileSystemOperations
}

tasks {
    withType<JavaCompile> {
        sourceCompatibility = "25"
        targetCompatibility = "25"
    }

    named<JavaCompile>("compileAnnotationsJava") {
        sourceCompatibility = "11"
        targetCompatibility = "11"
    }

    named<KotlinCompile>("compileTestKotlin") {
        compilerOptions {
            optIn.set(listOf("org.jetbrains.kotlin.analysis.api.permissions.KaAllowProhibitedAnalyzeFromWriteAction"))
        }
    }

    runIde {
        maxHeapSize = "8g"
        systemProperties = mapOf(
            "idea.ProcessCanceledException" to "disabled",
            "idea.is.internal" to "true",
            "idea.kotlin.plugin.use.k1" to "false"
        )

    }

    tocme {
        doc("README.md")
    }

    buildSearchableOptions {
        enabled = true
    }

    test {
        environment("NO_FS_ROOTS_ACCESS_CHECK", "1")
        jvmArgumentProviders += CommandLineArgumentProvider {
            listOf("-Didea.kotlin.plugin.use.k1=false")
        }
    }

    register<Jar>("annotationsJar") {
        archiveBaseName.set("libgdxpluginannotations")
        from(sourceSets.getByName("annotations").output)
        include("com/gmail/blueboxware/libgdxplugin/annotations/**")
        archiveVersion.set(providers.gradleProperty("pluginVersion"))
    }

    register<Jar>("annotationsSourcesJar") {
        archiveClassifier.set("sources")
        from(sourceSets.getByName("annotations").allSource)
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        include(project.tasks.getByName<Jar>("annotationsJar").includes)
        archiveBaseName.set(project.tasks.getByName<Jar>("annotationsJar").archiveBaseName)
        archiveVersion.set(providers.gradleProperty("pluginVersion"))
    }


    named<PatchPluginXmlTask>("patchPluginXml") {
        dependsOn("unfuck")
    }

    register<DefaultTask>("unfuck") {

        val pluginXmlName = "src/main/resources/META-INF/plugin.xml"

        inputs.file("modules")
        inputs.file(pluginXmlName)
        outputs.file(pluginXmlName)

        val modules =
            file("modules").readLines().filter { it != "" && !it.startsWith("#") }
        val plugin = file(pluginXmlName)

        doLast {
            val result = mutableListOf<String>()
            var include = true
            plugin.readLines().forEach { line ->
                if (include && line.trimStart().startsWith("<module name=")) {
                    include = false
                    for (module in modules) {
                        result.add("        <module name=\"$module\"/>")
                    }
                } else if (line.trim() == "</dependencies>") {
                    include = true
                }
                if (include) {
                    result.add(line)
                }
            }
            plugin.writeText(result.joinToString("\n"))
        }
    }

    fun generateParserTask(path: String, lexer: String, parser: String) {

        val name = path.uppercaseFirstChar()
        val bnfTask = register<GenerateParserTask>("generate${name}Parser") {
            val fs = project.objects.newInstance<FileSystem>()
            doFirst {
                fs.fs.delete { delete("gen/com/gmail/blueboxware/libgdxplugin/filetypes/$path") }
            }
            sourceFile = file("src/main/kotlin/com/gmail/blueboxware/libgdxplugin/filetypes/$path/$parser.bnf")
            targetRootOutputDir = file("gen")
            purgeOldFiles = false
        }
        val lexerTask = register<GenerateLexerTask>("generate${name}Lexer") {
            sourceFile = file("src/main/kotlin/com/gmail/blueboxware/libgdxplugin/filetypes/$path/$lexer.flex")
            targetRootOutputDir = file("gen")
            dependsOn(bnfTask)
            purgeOldFiles = false
        }
        withType<KotlinCompile> {
            dependsOn(lexerTask)
        }
    }

    generateParserTask("tree", "Tree", "Tree")
    generateParserTask("atlas2", "Atlas2Lexer", "LibGDXAtlas2")
    generateParserTask("bitmapFont", "_BitmapFontLexer", "BitmapFont")
    generateParserTask("json", "_GdxJsonLexer", "GdxJson")
    generateParserTask("skin", "_SkinLexer", "LibGDXSkin")

}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = "libgdxplugin"
            artifact(tasks.getByName("annotationsJar"))
            artifact(tasks.getByName("annotationsSourcesJar"))
            versionMapping {
                usage("java-api") {
                    fromResolutionOf("runtimeClasspath")
                }
                usage("java-runtime") {
                    fromResolutionResult()
                }
            }
            pom {
                name.set("libgdxpluginannotations")
                description.set("Annotations for use with LibGDXPlugin for IntelliJ")
                url.set("https://github.com/BlueBoxWare/LibGDXPlugin")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    }
                }
                developers {
                    developer {
                        id.set("BlueBoxWare")
                    }
                }
            }
        }
    }

}
