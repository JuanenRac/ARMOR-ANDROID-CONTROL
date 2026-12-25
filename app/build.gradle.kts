// =============================================================================
// ARMOR-ANDROID-CONTROL - app/build.gradle.kts
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

// Push through Firebase is the installation's own: the build reads app/google-services.json (the file Firebase's console gives, which is NOT kept in the repository) and turns what the app needs into
// build constants; with no such file the constants are empty and the app has no push at all (it still watches the server itself). See docs/PUSH_NOTIFICATIONS.md.
val firebase: Map<String, String> = run {
    val file = file("google-services.json")
    if (!file.exists()) return@run emptyMap<String, String>()
    @Suppress("UNCHECKED_CAST")
    val root = groovy.json.JsonSlurper().parse(file) as Map<String, Any?>
    val info = root["project_info"] as Map<String, Any?>
    val clients = (root["client"] as List<Map<String, Any?>>).filter { (((it["client_info"] as Map<String, Any?>)["android_client_info"]) as Map<String, Any?>)["package_name"] == "es.electrohobby3d.armor" }
    check(clients.isNotEmpty()) { "app/google-services.json has no client for es.electrohobby3d.armor: register the Android app with exactly that package name in the Firebase console" }
    val client = clients.first()
    mapOf("project" to info["project_id"].toString(), "sender" to info["project_number"].toString(), "app" to ((client["client_info"] as Map<String, Any?>)["mobilesdk_app_id"]).toString(),
        "key" to (((client["api_key"] as List<Map<String, Any?>>).first())["current_key"]).toString())
}

android { namespace = "es.electrohobby3d.armor"; compileSdk = 37
    defaultConfig { applicationId = "es.electrohobby3d.armor"; minSdk = 26; targetSdk = 37; versionCode = 83; versionName = "0.8.2.1"
        // The instrumented tests run only in the emulator job of the workflow android-emulator.yml (never on a phone of the owner, never in the release).
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "FCM_PROJECT_ID", "\"${firebase["project"] ?: ""}\"")
        buildConfigField("String", "FCM_SENDER_ID", "\"${firebase["sender"] ?: ""}\"")
        buildConfigField("String", "FCM_APP_ID", "\"${firebase["app"] ?: ""}\"")
        buildConfigField("String", "FCM_API_KEY", "\"${firebase["key"] ?: ""}\"")
        // The switch of plain HTTP (-Parmor.cleartext=false): the default, which is what is published, allows it, because an installation on the home network serves http (the app itself only
        // lets it go to a private IPv4 address, see ServerEndpoint). "false" builds an app that only talks HTTPS (network_security_config_https_only.xml); see docs/BENCH_TESTS.md.
        val cleartext = (providers.gradleProperty("armor.cleartext").orNull ?: "true") != "false"
        manifestPlaceholders["networkSecurityConfig"] = if (cleartext) "@xml/network_security_config" else "@xml/network_security_config_https_only"
        manifestPlaceholders["usesCleartextTraffic"] = cleartext.toString()
    }
    buildFeatures { compose = true; buildConfig = true }
    // The release is shrunk and obfuscated (R8): smaller, and the code that is not used is gone. The rules are in proguard-rules.pro; Firebase and the coroutines bring their own.
    // Signing is not done here: the APK is signed afterwards with the maintainer's own key, kept outside the repository.
    // The unit tests of the debug build are measured for coverage (JaCoCo of the Android plugin); see the task at the end of this file.
    buildTypes { debug { enableUnitTestCoverage = true }
        release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
    // Lint is part of the check: a warning stops the build, so the list of them does not grow back. What is deliberate is written down in lint.xml with its reason.
    lint { warningsAsErrors = true; abortOnError = true; checkDependencies = false; lintConfig = file("lint.xml") }
}
// The version lives in two places the Android tools need (here, and the manifest every other tool reads); a build stops when they differ,
// so a release can never carry a number the project's own manifest does not say.
afterEvaluate {
    val manifestVersion = (groovy.json.JsonSlurper().parse(rootProject.file("armor.project.json")) as Map<*, *>)["version"]
    val appVersion = android.defaultConfig.versionName
    check(manifestVersion == appVersion) { "armor.project.json says $manifestVersion but versionName is $appVersion: change them together (tools/armor_project_tool.py bump)" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.glance:glance-appwidget:1.1.1")   // the widget of the home screen that shows whether the system is armed
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")   // the live channel (WebSocket) of the server
    // Push messages from the installation's own Firebase project (see PushService); the app starts Firebase itself from the build constants, so no Google Services plugin is needed.
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-messaging")
    // The pairing QR code of a node: drawn with zxing and read with the Google code scanner (it needs no camera permission of its own).
    implementation("com.google.zxing:core:3.5.4")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.android.gms:play-services-wearable:20.0.1")   // the alarms on a Wear OS watch (off by default): the Data Layer
    implementation("com.google.android.gms:play-services-location:21.4.0")   // the circle around home for the reminder on leaving (geofencing)
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    // The Android stubs of org.json do nothing in local tests; the real library lets the event parser be tested.
    testImplementation("org.json:json:20260814")
    // The state holders run their work on the main dispatcher, which a local test replaces with a test one.
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    // The instrumented tests (emulator, workflow android-emulator.yml): the runner and the JUnit 4 rules for Android.
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Coverage of the unit tests: measured after the debug tests and printed in the log of the build, with a report per file (app/build/reports/coverage/test/debug). There is no floor yet.
afterEvaluate {
    tasks.named("testDebugUnitTest") { finalizedBy("createDebugUnitTestCoverageReport") }
    tasks.named("createDebugUnitTestCoverageReport") {
        doLast {
            val report = fileTree(layout.buildDirectory.dir("reports/coverage")) { include("**/report.xml") }.files.firstOrNull()
                ?: throw GradleException("the coverage report (report.xml) was not written under app/build/reports/coverage")
            val xml = report.readText()
            val totals = listOf("LINE", "BRANCH", "METHOD").joinToString(" ") { type ->
                // the counters of the whole report are the last ones of the file, after those of every package
                val last = Regex("""<counter type="$type" missed="(\d+)" covered="(\d+)"/>""").findAll(xml).last()
                val (missed, covered) = last.destructured
                val all = missed.toInt() + covered.toInt()
                "${type.lowercase()}=" + (if (all == 0) "n/a" else "%.2f%%".format(100.0 * covered.toInt() / all))
            }
            println("COVERAGE $totals")
        }
    }
}
