package com.example.device

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ApkProjectExporter {

    fun sanitizePackageSegment(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .take(18)
        return when {
            cleaned.isBlank() -> "myapp"
            cleaned.first().isDigit() -> "app$cleaned"
            else -> cleaned
        }
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun buildProjectZipBytes(
        appTitle: String,
        packageId: String,
        htmlContent: String
    ): ByteArray {
        val safeTitle = appTitle.trim().ifBlank { "Brsti Generated App" }.take(30)
        val safePackage = packageId.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9.]"), "")
            .ifBlank { "com.brstiai.${sanitizePackageSegment(safeTitle)}" }
        val pkgPath = safePackage.replace('.', '/')

        val cleanHtml = if (htmlContent.contains("<html", ignoreCase = true)) {
            htmlContent
        } else {
            """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>${escapeXml(safeTitle)}</title>
              <style>
                body { margin: 0; font-family: sans-serif; background: #0B1220; color: #F8FAFC; }
              </style>
            </head>
            <body>
              $htmlContent
            </body>
            </html>
            """.trimIndent()
        }

        val settingsGradle = """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "$safeTitle"
            include(":app")
        """.trimIndent()

        val rootBuildGradle = """
            plugins {
                id("com.android.application") version "8.7.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
            }
        """.trimIndent()

        val gradleProps = """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            kotlin.code.style=official
        """.trimIndent()

        val appBuildGradle = """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }

            android {
                namespace = "$safePackage"
                compileSdk = 35

                defaultConfig {
                    applicationId = "$safePackage"
                    minSdk = 26
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0.0"
                }

                buildTypes {
                    release {
                        isMinifyEnabled = false
                    }
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions {
                    jvmTarget = "17"
                }
            }

            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.appcompat:appcompat:1.7.0")
            }
        """.trimIndent()

        val manifestXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <application
                    android:allowBackup="true"
                    android:label="@string/app_name"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.AppCompat.Light.NoActionBar">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent()

        val stringsXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">${escapeXml(safeTitle)}</string>
            </resources>
        """.trimIndent()

        val mainActivityKt = """
            package $safePackage

            import android.annotation.SuppressLint
            import android.os.Build
            import android.os.Bundle
            import android.view.View
            import android.view.ViewGroup
            import android.webkit.RenderProcessGoneDetail
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import androidx.appcompat.app.AppCompatActivity

            class MainActivity : AppCompatActivity() {
                private var webView: WebView? = null

                @SuppressLint("SetJavaScriptEnabled")
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    createAndAttachWebView(useSoftware = false)
                }

                @SuppressLint("SetJavaScriptEnabled")
                private fun createAndAttachWebView(useSoftware: Boolean) {
                    val instance = WebView(this).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        }
                        if (useSoftware) {
                            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                (view?.parent as? ViewGroup)?.removeView(view)
                                runCatching { view?.destroy() }
                                webView = null
                                createAndAttachWebView(useSoftware = true)
                                return true
                            }
                        }
                        loadUrl("file:///android_asset/index.html")
                    }
                    webView = instance
                    setContentView(instance)
                }

                override fun onDestroy() {
                    webView?.let { wv ->
                        wv.stopLoading()
                        (wv.parent as? ViewGroup)?.removeView(wv)
                        wv.destroy()
                    }
                    webView = null
                    super.onDestroy()
                }
            }
        """.trimIndent()

        val readmeText = """
            Brsti Ai - Android APK Project Export
            =====================================
            App Name: $safeTitle
            Package : $safePackage

            How to build a signed or debug APK:
            1. Unzip this folder and open it in Android Studio (or CI/GitHub Actions).
            2. Run: ./gradlew assembleDebug
            3. Output APK will be generated at: app/build/outputs/apk/debug/app-debug.apk
        """.trimIndent()

        val entries = mapOf(
            "settings.gradle.kts" to settingsGradle,
            "build.gradle.kts" to rootBuildGradle,
            "gradle.properties" to gradleProps,
            "app/build.gradle.kts" to appBuildGradle,
            "app/src/main/AndroidManifest.xml" to manifestXml,
            "app/src/main/res/values/strings.xml" to stringsXml,
            "app/src/main/assets/index.html" to cleanHtml,
            "app/src/main/java/$pkgPath/MainActivity.kt" to mainActivityKt,
            "README_BUILD_APK.txt" to readmeText
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (path, content) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    suspend fun exportAndShareProjectZip(
        context: Context,
        appTitle: String,
        htmlContent: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = appTitle.trim().ifBlank { "Brsti Generated App" }
            val seg = sanitizePackageSegment(cleanTitle)
            val pkg = "com.brstiai.$seg"
            val bytes = buildProjectZipBytes(cleanTitle, pkg, htmlContent)

            val outDir = File(context.cacheDir, "brsti_apk_projects").apply { mkdirs() }
            val fileName = "Brsti_APK_Project_${seg}_${System.currentTimeMillis()}.zip"
            val outFile = File(outDir, fileName)
            outFile.writeBytes(bytes)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "$cleanTitle - Android APK Project (.zip)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Export Android APK Project (.zip)").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            fileName
        }
    }

    suspend fun exportAndShareSingleFile(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String = "text/plain"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = fileName.trim()
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "exported_file.txt" }
            val outDir = File(context.cacheDir, "brsti_apk_projects").apply { mkdirs() }
            val outFile = File(outDir, safeName)
            outFile.writeText(content, Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Export $safeName").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            safeName
        }
    }
}
