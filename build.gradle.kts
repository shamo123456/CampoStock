import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    jacoco
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.ktlint) apply false
}

val domainModule = project(":core:domain")
val authModule = project(":feature:auth")
val ordersModule = project(":feature:orders")
val coverageToolVersion = "0.8.13"

jacoco {
    toolVersion = coverageToolVersion
}

listOf(domainModule, authModule, ordersModule).forEach { module ->
    module.pluginManager.apply("jacoco")
    module.extensions.configure<JacocoPluginExtension> {
        toolVersion = coverageToolVersion
    }
}

fun registerCoverageReport(
    taskName: String,
    reportName: String,
    testTaskName: String,
    kotlinClassesPath: String,
    modules: Map<Project, List<String>>
) = tasks.register<JacocoReport>(taskName) {
    group = "verification"
    description = "Generates JaCoCo coverage for $reportName."
    dependsOn(modules.keys.map { "${it.path}:$testTaskName" })
    // Android Gradle Plugin can replace the default JaCoCo destination.
    executionData.from(
        modules.keys.map { module ->
            providers.provider {
                val testTask = module.tasks.named<Test>(testTaskName).get()
                val jacoco = testTask.extensions.getByType<JacocoTaskExtension>()
                requireNotNull(jacoco.destinationFile) {
                    "No JaCoCo destination file configured for ${testTask.path}."
                }
            }
        }
    )
    val classesByModule = modules.entries.associate { (module, patterns) ->
        module.path to module.layout.buildDirectory.dir(kotlinClassesPath).map { directory ->
            directory.asFileTree.matching { include(patterns) }
        }
    }
    classDirectories.from(classesByModule.values)
    sourceDirectories.from(
        modules.keys.flatMap { module ->
            listOf("src/main/java", "src/main/kotlin").map(module.layout.projectDirectory::dir)
        }.filter { it.asFile.isDirectory }
    )
    // Fail with a diagnosis when the default JaCoCo task would skip missing execution data.
    setOnlyIf { true }
    doFirst {
        val missingData = executionData.files.filterNot { it.isFile && it.length() > 0 }
        check(missingData.isEmpty()) {
            "Missing JaCoCo execution data: ${missingData.joinToString()}"
        }
        classesByModule.forEach { (modulePath, classes) ->
            check(!classes.get().isEmpty) { "No compiled coverage classes found in $modulePath." }
        }
    }

    val reportDirectory = layout.buildDirectory.dir("reports/jacoco/$reportName")
    reports {
        html.required.set(true)
        html.outputLocation.set(reportDirectory.map { it.dir("html") })
        xml.required.set(true)
        xml.outputLocation.set(reportDirectory.map { it.file("coverage.xml") })
    }
}

val domainCoverage = registerCoverageReport(
    taskName = "jacocoDomainReport",
    reportName = "domain",
    testTaskName = "test",
    kotlinClassesPath = "classes/kotlin/main",
    modules = mapOf(domainModule to listOf("**/*.class"))
)

val presentationCoverage = registerCoverageReport(
    taskName = "jacocoPresentationReport",
    reportName = "presentation",
    testTaskName = "testDebugUnitTest",
    kotlinClassesPath = "tmp/kotlin-classes/debug",
    // Include the ViewModels and their state without Compose-generated screen classes.
    modules = mapOf(
        authModule to listOf(
            "**/AuthViewModel.class",
            "**/AuthViewModel\$*.class",
            "**/AuthFormState.class"
        ),
        ordersModule to listOf("**/OrdersViewModel.class", "**/OrdersViewModel\$*.class")
    )
)

tasks.register("jacocoCoverageReport") {
    group = "verification"
    description = "Runs unit tests and generates domain and presentation coverage reports."
    dependsOn(domainCoverage, presentationCoverage)
}
