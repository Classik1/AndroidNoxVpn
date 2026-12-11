import java.security.MessageDigest

plugins { alias(libs.plugins.android.library) }
android {
    namespace = "app.nox.vpn.engine"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging.jniLibs.keepDebugSymbols += setOf("**/libxray.so", "**/libtun2socks.so")
}
val verifyVpnNative by tasks.registering {
    val expected = mapOf(
        "arm64-v8a/libxray.so" to "dbfe83c136ebb58635f5ad4e21d1df077473aa6fc4bfa1b7ee193516d0af8255",
        "arm64-v8a/libtun2socks.so" to "0a4f55221fce660527afbcc07ff93a34f4df61b903967595a92a48ada13e21a4",
        "x86_64/libxray.so" to "63ba44d391e1bfd4061fad9584ed171671b5928b91128001bf4921e8cb9b46aa",
        "x86_64/libtun2socks.so" to "2a11c3e5599a4c84ede48adf483ae0aa6219448f893e5198de39c9460d0177f2",
    )
    inputs.files(expected.keys.map { file("src/main/jniLibs/$it") })
    doLast {
        expected.forEach { (name, hash) ->
            val binary = file("src/main/jniLibs/$name")
            check(binary.isFile) { "Missing $name. Run tools/prepare-vpn-native.ps1" }
            val actual = MessageDigest.getInstance("SHA-256").digest(binary.readBytes())
                .joinToString("") { "%02x".format(it) }
            check(actual == hash) { "Native binary hash mismatch: $name" }
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyVpnNative) }
dependencies {
    implementation(project(":domain"))
    api(project(":native:hiddify"))
    implementation(libs.coroutines.android)
    implementation(libs.core)
    implementation(libs.timber)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
