/*
 * Copyright 2026 Chet Mancini
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    `java-library`
    application
    `maven-publish`
    signing
    alias(libs.plugins.shadow)
}

group = "io.github.chetmancini"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
    withSourcesJar()
    withJavadocJar()
}

repositories {
    mavenCentral()
}

// JDBC drivers are optional: the library compiles against them but does not put them in its POM, so
// applications add only the driver(s) they use. Each engine has its own configuration so the CLI
// fat jar can bundle any subset (-Pengines=postgres,mysql); `allDrivers` is the full set for tests.
val driverEngines: Map<String, Provider<MinimalExternalModuleDependency>> = linkedMapOf(
    "postgres" to libs.postgresql,
    "mysql" to libs.mysql.connector,
    "sqlserver" to libs.mssql.jdbc,
    "snowflake" to libs.snowflake.jdbc,
    "redshift" to libs.redshift.jdbc,
    "informix" to libs.informix.jdbc,
)
val engineDrivers: Map<String, Configuration> = driverEngines.mapValues { (engine, driver) ->
    configurations.create("driver-$engine") {
        isCanBeConsumed = false
        dependencies.add(project.dependencies.create(driver.get()))
    }
}
val allDrivers: Configuration = configurations.create("allDrivers") {
    isCanBeConsumed = false
    extendsFrom(*engineDrivers.values.toTypedArray())
}

// slf4j-simple and picocli serve the CLI only; they must never reach the library POM.
val cli: Configuration = configurations.create("cli") {
    isCanBeConsumed = false
}

dependencies {
    cli(libs.slf4j.simple)
    cli(libs.picocli)
    api(libs.slf4j.api)
    implementation(libs.gson)
    compileOnly(libs.picocli)
    compileOnly(libs.informix.jdbc)
    compileOnly(libs.mssql.jdbc)
    compileOnly(libs.mysql.connector)
    compileOnly(libs.postgresql)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.h2)
    testImplementation(libs.picocli)
}

configurations.testImplementation { extendsFrom(allDrivers) }

// End-to-end tests against real databases in Testcontainers. Needs Docker, so it is a separate
// source set and task that `test`, `check` and `build` do not depend on: run `./gradlew e2eTest`.
val e2eTest: SourceSet = sourceSets.create("e2eTest").apply {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

configurations[e2eTest.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[e2eTest.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())
configurations[e2eTest.runtimeOnlyConfigurationName].extendsFrom(allDrivers)

dependencies {
    "e2eTestImplementation"(platform(libs.junit.bom))
    "e2eTestImplementation"(platform(libs.testcontainers.bom))
    "e2eTestImplementation"(libs.junit.jupiter)
    "e2eTestImplementation"(libs.assertj.core)
    "e2eTestImplementation"(libs.testcontainers.junit.jupiter)
    "e2eTestImplementation"(libs.testcontainers.postgresql)
    "e2eTestImplementation"(libs.testcontainers.mysql)
    "e2eTestRuntimeOnly"(libs.junit.platform.launcher)
}

application {
    mainClass = "io.github.chetmancini.pouroversql.cli.PouroverCommand"
}

tasks.jar {
    manifest {
        attributes(
            "Automatic-Module-Name" to "io.github.chetmancini.pouroversql",
            "Implementation-Title" to "pourover-sql",
            "Implementation-Version" to project.version,
        )
    }
}

// `shadowJar` bundles every driver (the -all jar). `-Pengines=postgres,mysql` narrows it to those
// drivers and names the jar after them, for example pourover-sql-<version>-postgres-mysql.jar.
val selectedEngines: List<String> = providers.gradleProperty("engines").orNull
    ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
    ?.also { requested ->
        val unknown = requested - engineDrivers.keys
        require(unknown.isEmpty()) { "Unknown engines $unknown; choose from ${engineDrivers.keys}" }
    }
    ?: emptyList()

tasks.shadowJar {
    configurations = listOf(project.configurations.runtimeClasspath.get(), cli) +
        (if (selectedEngines.isEmpty()) listOf(allDrivers) else selectedEngines.map { engineDrivers.getValue(it) })
    if (selectedEngines.isNotEmpty()) {
        archiveClassifier = selectedEngines.joinToString("-")
    }
}

tasks.run.configure {
    classpath += cli + allDrivers
}

tasks.startScripts {
    classpath = files(tasks.jar, configurations.runtimeClasspath, cli, allDrivers)
}

distributions {
    main {
        contents {
            into("lib") {
                from(cli)
                from(allDrivers)
                duplicatesStrategy = DuplicatesStrategy.EXCLUDE
            }
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<Test>("e2eTest") {
    group = "verification"
    description = "Runs Postgres and MySQL end-to-end tests in Testcontainers (requires Docker; skipped without it)."
    testClassesDirs = e2eTest.output.classesDirs
    classpath = e2eTest.runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter(tasks.test)
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}

tasks.register("fatJar") {
    group = "build"
    description = "Assembles a runnable fat jar containing all runtime dependencies."
    dependsOn(tasks.shadowJar)
}

publishing {
    repositories {
        // Local dry-run target used by the release workflow; nothing is published remotely.
        maven {
            name = "staging"
            url = uri(layout.buildDirectory.dir("staging-repo"))
        }
    }
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = "pourover-sql"
            from(components["java"])
            pom {
                name = "Pour Over SQL"
                description = "Run SQL against JDBC databases and return rows as lists, streams, or JSONL/CSV files"
                url = "https://github.com/chetmancini/pourover-sql"
                licenses {
                    license {
                        name = "The Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                    }
                }
                developers {
                    developer {
                        id = "chetmancini"
                        name = "Chet Mancini"
                        email = "chetmancini@gmail.com"
                    }
                }
                scm {
                    connection = "scm:git:https://github.com/chetmancini/pourover-sql.git"
                    developerConnection = "scm:git:ssh://git@github.com/chetmancini/pourover-sql.git"
                    url = "https://github.com/chetmancini/pourover-sql"
                }
            }
        }
    }
}

// The shadow fat jar stays a plain build artifact (fatJar/shadowJar); it is not published.
(components["java"] as AdhocComponentWithVariants).withVariantsFromConfiguration(
    configurations["shadowRuntimeElements"]
) {
    skip()
}

signing {
    // Only sign when a key is supplied; no remote publishing target is configured.
    val signingKey = providers.gradleProperty("signingKey")
    isRequired = false
    if (signingKey.isPresent) {
        useInMemoryPgpKeys(signingKey.get(), providers.gradleProperty("signingPassword").orNull)
        sign(publishing.publications["mavenJava"])
    }
}

// Compile everything with all lint checks and fail on any warning. Doclint checks the API docs
// (also for :demo and :examples); missing comments are allowed, malformed ones are not. Archives
// are reproducible so rebuilds of the same commit produce identical jars and zips.
allprojects {
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }
    tasks.withType<Javadoc>().configureEach {
        (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:all,-missing", "-quiet")
    }
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}
