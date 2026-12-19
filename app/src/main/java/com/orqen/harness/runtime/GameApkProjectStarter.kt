package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW

/** One editable web game and one offline Android target. There is no duplicate web source. */
internal object GameApkProjectStarter {
    private val packagePattern = Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")

    @Synchronized
    fun create(root: File, name: String, applicationId: String) {
        require(applicationId.length <= 150 && packagePattern.matches(applicationId)) { "Invalid Android application ID" }
        require(name.isNotBlank() && name.length <= 100 && name.none(Char::isISOControl)) { "Invalid game name" }
        val target = root.toPath()
        if (!Files.exists(target, NOFOLLOW_LINKS)) {
            Files.createDirectories(target.toAbsolutePath().parent)
            Files.createDirectory(target)
        }
        require(Files.isDirectory(target, NOFOLLOW_LINKS)) { "The game workspace must be a regular directory" }
        Files.newDirectoryStream(target).use {
            require(!it.iterator().hasNext()) { "The game workspace is not empty" }
        }

        val staged = Files.createTempDirectory(target, ".orqen-game-apk-")
        val published = mutableListOf<java.nio.file.Path>()
        fun write(path: String, value: String) {
            val file = staged.resolve(path)
            Files.createDirectories(file.parent)
            Files.write(file, (value.trimIndent() + "\n").toByteArray(Charsets.UTF_8), CREATE_NEW)
        }
        try {
            GameProjectStarter.create(staged.resolve("game").toFile(), name, godot = false)
            write(".gitignore", """
                .gradle/
                .idea/
                **/build/
                local.properties
                *.jks
                *.keystore
            """)
            write("settings.gradle.kts", """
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
                rootProject.name = "Game"
                include(":app")
            """)
            write("app/build.gradle.kts", """
                plugins { id("com.android.application") version "8.13.2" }
                android {
                    namespace = "com.orqen.gamecontainer"
                    compileSdk = 36
                    defaultConfig {
                        applicationId = "$applicationId"
                        minSdk = 24
                        targetSdk = 36
                        versionCode = 1
                        versionName = "1.0"
                    }
                    sourceSets.getByName("main").assets.setSrcDirs(listOf(rootProject.file("game")))
                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_17
                        targetCompatibility = JavaVersion.VERSION_17
                    }
                }
            """)
            val escapedName = name.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            write("app/src/main/res/values/strings.xml", """
                <resources>
                    <string name="app_name" formatted="false">"$escapedName"</string>
                </resources>
            """)
            write("app/src/main/AndroidManifest.xml", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application android:label="@string/app_name" android:allowBackup="false"
                        android:usesCleartextTraffic="false" android:theme="@android:style/Theme.Material.NoActionBar">
                        <activity android:name="com.orqen.gamecontainer.GameActivity" android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
            """)
            write("app/src/main/java/com/orqen/gamecontainer/GameActivity.java", activity)
            // Publish the Gradle entry point last, and never replace any pre-existing file.
            for (entry in listOf(".gitignore", "game", "app", "settings.gradle.kts")) {
                published.add(Files.move(staged.resolve(entry), target.resolve(entry)))
            }
        } catch (e: Exception) {
            // Only clean files this invocation successfully published.
            published.asReversed().forEach { it.toFile().deleteRecursively() }
            throw e
        } finally {
            staged.toFile().deleteRecursively()
        }
    }

    private val activity = """
        package com.orqen.gamecontainer;

        import android.app.Activity;
        import android.net.Uri;
        import android.os.Build;
        import android.os.Bundle;
        import android.webkit.WebResourceRequest;
        import android.webkit.WebResourceResponse;
        import android.webkit.WebSettings;
        import android.webkit.WebView;
        import android.webkit.WebViewClient;
        import android.widget.FrameLayout;
        import android.view.WindowInsets;
        import java.io.ByteArrayInputStream;
        import java.io.IOException;
        import java.util.Locale;
        import java.util.Map;
        import java.util.HashMap;

        public final class GameActivity extends Activity {
            private static final String HOST = "game.orqen.invalid";
            private static final String ENTRY = "https://" + HOST + "/index.html";
            private WebView game;

            @Override public void onCreate(Bundle state) {
                super.onCreate(state);
                game = new WebView(this);
                WebSettings settings = game.getSettings();
                settings.setJavaScriptEnabled(true);
                settings.setDomStorageEnabled(true);
                settings.setAllowFileAccess(false);
                settings.setAllowContentAccess(false);
                settings.setBlockNetworkLoads(true);
                settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                settings.setJavaScriptCanOpenWindowsAutomatically(false);
                settings.setSupportMultipleWindows(false);
                game.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
                        return true;
                    }

                    @Override public WebResourceResponse shouldInterceptRequest(WebView web, WebResourceRequest request) {
                        return getEmbeddedAsset(request);
                    }
                });
                FrameLayout layout = new FrameLayout(this);
                if (Build.VERSION.SDK_INT >= 30) {
                    layout.setOnApplyWindowInsetsListener((view, insets) -> {
                        android.graphics.Insets safe = insets.getInsets(
                                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                        view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                        return insets;
                    });
                } else {
                    layout.setFitsSystemWindows(true);
                }
                layout.addView(game, new FrameLayout.LayoutParams(-1, -1));
                setContentView(layout);
                game.loadUrl(ENTRY);
            }

            private WebResourceResponse getEmbeddedAsset(WebResourceRequest request) {
                Uri uri = request.getUrl();
                String path = uri.getPath();
                if (!"GET".equals(request.getMethod()) || !"https".equals(uri.getScheme())
                        || !HOST.equals(uri.getEncodedAuthority()) || path == null || !path.startsWith("/")
                        || (request.isForMainFrame() && !ENTRY.equals(uri.toString()))) {
                    return blocked(403, "Forbidden");
                }
                String relative = path.substring(1);
                for (String part : relative.split("/", -1)) {
                    if (part.isEmpty() || part.startsWith(".") || part.indexOf('\\') >= 0
                            || part.codePoints().anyMatch(Character::isISOControl)) {
                        return blocked(403, "Forbidden");
                    }
                }
                if (relative.startsWith("webkit/") || relative.startsWith("android/")) {
                    return blocked(403, "Forbidden");
                }
                String mime = mimeType(relative);
                Map<String, String> headers = new HashMap<>();
                headers.put("X-Content-Type-Options", "nosniff");
                headers.put("Content-Security-Policy", "default-src 'none'; script-src 'self'; "
                        + "style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
                        + "media-src 'self'; font-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'none'");
                try {
                    return new WebResourceResponse(mime,
                            mime.startsWith("text/") || mime.endsWith("/json") ? "UTF-8" : null,
                            200, "OK", headers, getAssets().open(relative));
                } catch (IOException unavailable) {
                    return blocked(404, "Not Found");
                }
            }

            private static String mimeType(String path) {
                String lower = path.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".html")) return "text/html";
                if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "text/javascript";
                if (lower.endsWith(".css")) return "text/css";
                if (lower.endsWith(".json")) return "application/json";
                if (lower.endsWith(".svg")) return "image/svg+xml";
                if (lower.endsWith(".wasm")) return "application/wasm";
                String mime = android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(lower.substring(lower.lastIndexOf('.') + 1));
                return mime == null ? "application/octet-stream" : mime;
            }

            private static WebResourceResponse blocked(int status, String reason) {
                return new WebResourceResponse("text/plain", "UTF-8", status, reason, java.util.Collections.emptyMap(),
                        new ByteArrayInputStream(new byte[0]));
            }

            @Override protected void onPause() {
                if (game != null) game.onPause();
                super.onPause();
            }

            @Override protected void onResume() {
                super.onResume();
                if (game != null) game.onResume();
            }

            @Override protected void onDestroy() {
                if (game != null) {
                    ((FrameLayout) game.getParent()).removeView(game);
                    game.destroy();
                    game = null;
                }
                super.onDestroy();
            }
        }
    """
}
