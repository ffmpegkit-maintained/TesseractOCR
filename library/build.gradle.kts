plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.vanniktech.publish)
}

android {
    namespace = "dev.ffmpegkit.tesseract"
    compileSdk = 35
    ndkVersion = "27.2.12479018" // NDK r27c

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("proguard-rules.pro")

        ndk { abiFilters += "arm64-v8a" }   // Free = arm64-v8a only

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DOPENMP_BUILD=OFF",   // Free = single-thread (Pro enables OpenMP)
                )
                cppFlags += "-O3"
                // Build only our JNI lib (+ its deps libtesseract/leptonica). Skips
                // Tesseract's CLI executable, which we don't ship.
                targets += "tesseract_jni"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/jni/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    // Keep .so 16 KB page aligned (Android 15 ready).
    packaging { jniLibs { useLegacyPackaging = false } }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
}

mavenPublishing {
    coordinates("dev.ffmpegkit-maintained", "tesseract-android", providers.gradleProperty("VERSION").get())

    // Sign only when a GPG key is configured (Maven Central); JitPack/local skip it.
    if (providers.gradleProperty("signingInMemoryKey").isPresent) {
        signAllPublications()
    }
    publishToMavenCentral(automaticRelease = true)

    pom {
        name = "tesseract-android"
        description = "Tesseract OCR for Android — prebuilt AAR, on-device text recognition and OCR, no NDK required, no cloud. English bundled, 100+ languages available. arm64-v8a, API 24+. jokobee.com"
        inceptionYear = "2026"
        url = "https://github.com/ffmpegkit-maintained/TesseractOCR"
        licenses {
            license {
                name = "Apache License 2.0"
                url = "https://github.com/ffmpegkit-maintained/TesseractOCR/blob/main/LICENSE"
                distribution = "repo"
            }
        }
        developers {
            developer {
                id = "jokobee"; name = "Jokobee"; url = "https://www.jokobee.com"
                email = "contact@jokobee.com"; organization = "Jokobee"; organizationUrl = "https://www.jokobee.com"
            }
        }
        scm {
            url = "https://github.com/ffmpegkit-maintained/TesseractOCR"
            connection = "scm:git:git://github.com/ffmpegkit-maintained/TesseractOCR.git"
            developerConnection = "scm:git:ssh://git@github.com/ffmpegkit-maintained/TesseractOCR.git"
            // ⚠️ The tag is not derived from the version: this repository's tag
            // conventions have changed, and a wrong tag looks like an answer. Pass it
            // explicitly when publishing: -Ppublish.tag=<tag>
            project.findProperty("publish.tag")?.let { tag = it.toString() }
        }
    }
}

// --- THIRD-PARTY-NOTICES: bundled automatically into the AAR's assets ---
tasks.register<Copy>("copyThirdPartyNotices") {
    from(rootProject.file("THIRD-PARTY-NOTICES.txt"))
    into(layout.projectDirectory.dir("src/main/assets"))
}
tasks.named("preBuild") { dependsOn("copyThirdPartyNotices") }

// ⚠️ The check CANNOT live inside copyThirdPartyNotices.
//
// Measured 2026-12-01: a doFirst placed in there never runs when the file is missing
// -- a Copy with no source is skipped by Gradle (NO-SOURCE), so the guard stayed green
// in precisely the case it was meant to refuse. That is the defect it was aimed at,
// reproduced inside the guard itself.
//
// A separate task, which the copy depends on: a dependency always runs.
val verifyThirdPartyNotices by tasks.registering {
    description = "Refuses an AAR that has no third-party notices"
    val notices = rootProject.file("THIRD-PARTY-NOTICES.txt")
    outputs.upToDateWhen { false }
    doLast {
        if (!notices.exists() || notices.length() < 200) {
            throw GradleException(
                "THIRD-PARTY-NOTICES.txt missing or too short (" +
                    (if (notices.exists()) notices.length().toString() + " bytes" else "missing") +
                    "): an AAR must not ship without its third-party notices"
            )
        }
    }
}

tasks.named("copyThirdPartyNotices") { dependsOn(verifyThirdPartyNotices) }
