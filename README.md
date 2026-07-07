# ACC Care Assessment

ACC Care Assessment is an Android app for mental health self-assessment and support. It provides PHQ-9 and GAD-7 screening flows, assessment history, guidance-office contact information, user authentication, feedback, and an AI chatbot experience.

The app is intended for educational and self-awareness use. It is not a diagnostic tool and does not replace professional medical advice, diagnosis, or treatment.

## Features

- User authentication, account recovery, and OTP verification
- PHQ-9 and GAD-7 assessment flow
- Assessment result and history screens
- AI chatbot with regular and floating chat-head interfaces
- Guidance office contact and support information
- Feedback submission
- Privacy, consent, disclaimer, and account settings screens
- Remote app update prompt support

## Tech Stack

- Kotlin
- Android Gradle Plugin 8.13.2
- Gradle Wrapper
- AndroidX AppCompat, ConstraintLayout, RecyclerView, DrawerLayout, CardView
- Material Components
- Retrofit, OkHttp, Gson
- Kotlin Coroutines
- Glide
- View Binding

## Requirements

- Android Studio
- JDK 17
- Android SDK 35
- Minimum supported Android version: API 24

## Getting Started

1. Clone or open this project in Android Studio.
2. Let Android Studio sync the Gradle project.
3. Confirm that `local.properties` points to your Android SDK location.
4. Build and run the `app` module on an emulator or Android device.

You can also build from the command line:

```powershell
.\gradlew.bat assembleDebug
```

For release builds:

```powershell
.\gradlew.bat assembleRelease
```

## Backend Configuration

The app currently references these remote services in code:

- Main API: `https://mhloucare.site/`
- Chatbot API fallback: `https://rasaprochatbot-production.up.railway.app/`
- Chatbot webhook/config usage in chat screens
- Update metadata JSON hosted through GitHub raw content

If you deploy your own backend or chatbot service, update the Retrofit base URLs and chatbot endpoints in the relevant networking and UI classes under `app/src/main/java/com/example/healthassessment`.

## Project Structure

```text
.
+-- app/
|   +-- build.gradle
|   +-- src/main/
|       +-- AndroidManifest.xml
|       +-- java/com/example/healthassessment/
|       |   +-- data/
|       |   +-- network/
|       |   +-- ui/
|       +-- res/
|           +-- drawable/
|           +-- layout/
|           +-- menu/
|           +-- mipmap-*/
|           +-- values/
+-- build.gradle
+-- gradle.properties
+-- gradlew
+-- gradlew.bat
+-- settings.gradle
```

## Useful Commands

```powershell
.\gradlew.bat clean
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

## Notes

- The app requests internet/network access for API and chatbot communication.
- The floating chat-head service uses the Android overlay permission.
- A generated heap dump file, `java_pid6016.hprof`, is present in the project root and may be removed from version control if it is not intentionally needed.
