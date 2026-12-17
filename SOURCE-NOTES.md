# IPTV Player Pro — source pulled from Google AI Studio

Source: Google AI Studio → Build → "Build an Android app" (Kotlin + Jetpack Compose + Media3 ExoPlayer).
App page: https://aistudio.google.com/u/1/apps/9bcc90d6-da98-4058-9422-1275aa75016c
Build: Gemini 4 Neon, ran 22m24s, 6/6 steps done. Account: professorakhmedov844@gmail.com.
Prompt used: the user's own IPTV Player Pro specification (Arabic), unmodified. No subscription credentials were used anywhere.

## How this copy was obtained
AI Studio's "Export → Download as .zip file" did not deliver a file (three attempts; no network request fired, and the page console showed "Error while streaming response: An internal error has occurred" / "RpcError: Network error"). Instead every text file was read out of the Code tab's editor and written back with its original project path. So: 53 text files, 423 KB, paths intact.

## What is NOT in this copy (binary assets, they cannot be read from the editor)
- gradle/wrapper/gradle-wrapper.jar (regenerate with `gradle wrapper`)
- app/src/main/res/font/cairo.ttf, plus_jakarta_sans.ttf
- app/src/main/res/drawable/ic_iptv_logo_1797474521260.jpg, img_hero_broadcast_1797474517539.jpg (referenced by code and by AndroidManifest banner)
- app/src/main/res/mipmap-*/ic_launcher*.png
- my-upload-key.jks (the release keystore AI Studio generates; referenced by app/build.gradle.kts signingConfigs)

## Needs before a local release build
- JDK 17, Android SDK platform 36 + build-tools, Gradle (wrapper jar above)
- A keystore, or set KEYSTORE_PATH / switch to a debug build
- app/build.gradle.kts uses the `secrets` plugin and `.env.example`; GEMINI_API_KEY is optional and commented out — the IPTV features do not need it.
