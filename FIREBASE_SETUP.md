# Zenith Alarms - Firebase Deployment & Setup Guide

This guide details the procedures, folder structures, and Firestore configurations required to run and deploy the **Zenith Alarms** modern Android application in a production environment.

---

## 1. Directory & Folder Structure

The application is structured following modern **Feature-based Clean Architecture** and MVVM design patterns:

```
app/src/main/java/com/example/
│
├── MainActivity.kt                      # Main App entry point, requests permissions, and maps NavHost routing
│
├── data/
│   ├── model/
│   │   └── Alarm.kt                     # Core Alarm and History domain data models
│   └── database/
│       └── AlarmDatabaseComponents.kt   # Room Database, SQLite Schemas, and DAO definitions (Local Source of Truth)
│   └── repository/
│       └── AlarmRepository.kt           # Repository pattern abstracting Room cache and triggering Firestore Sync
│
├── receiver/
│   ├── AlarmScheduler.kt                # Interfaces with Android AlarmManager, handles scheduling and countdowns
│   ├── AlarmReceiver.kt                 # Handles raw alarms trigger, ringing notification channels, and snoozes/dismisses
│   └── BootReceiver.kt                  # Reschedules all active alarms upon device reboot (BOOT_COMPLETED)
│
├── service/
│   └── AlarmPlayer.kt                   # Controls ringtone players (RingtoneManager) and vibrators
│
└── ui/
    ├── screens/
    │   ├── LoginScreen.kt               # Animated Mock Google Sign-In with SharedPreferences persistence
    │   ├── DashboardScreen.kt           # Central hub showing live clocks, counts banners, and custom schedules
    │   ├── EditAlarmScreen.kt           # Custom dialog editing snooze options, labels, weekdays, and sounds
    │   ├── SettingsScreen.kt            # Changes themes, clears histories, and displays Firestore guidelines
    │   └── AlarmTriggerActivity.kt      # Wake-Lock full screen Activity displaying ringing overlays on lockscreens
    └── theme/
        ├── Color.kt                     # Segmented custom palettes for selected themes
        ├── Theme.kt                     # Selectable theme manager mapping current settings colors
        └── Type.kt                      # Standard Material Design 3 Typography
```

---

## 2. Firestore Database Schemas

The application aligns with the requested Firestore structure layout. All operations on local database cache automatically log syncing pipelines with this collections schema:

```
users (Collection)
  └─ {userId} (Document)
       ├─ email: string
       ├─ displayName: string
       └─ alarms (Subcollection)
            └─ {alarmId} (Document)
                 ├─ hour: number
                 ├─ minute: number
                 ├─ label: string
                 ├─ enabled: boolean
                 ├─ repeatDays: array [ "Mon", "Wed", "Fri" ]
                 ├─ ringtone: string
                 ├─ snoozeMinutes: number
                 └─ createdAt: timestamp
```

---

## 3. Firestore Security Rules

To secure user alarm sets, configure your Cloud Firestore Security Rules in the Firebase Console as follows:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    
    // Secure user metadata and alarm schedules
    match /users/{userId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
      
      match /alarms/{alarmId} {
        allow read, write: if request.auth != null && request.auth.uid == userId;
      }
    }
    
    // Secure history trigger logs per authentic account
    match /history/{logId} {
      allow create, read: if request.auth != null;
    }
  }
}
```

---

## 4. Production Installation Instructions

### Prerequisites
- Android Studio Ladybug (or higher)
- Android SDK 24+ (target SDK 36, Kotlin 2.2.10)
- A Firebase developer project console

### Execution Steps
1. **Clone & Open:** Open the cloned repository inside Android Studio.
2. **Add Credentials:**
   - Go to [Firebase Console](https://console.firebase.google.com).
   - Create a project and register your app ID `com.aistudio.alarmclock.shfqt`.
   - Download the generated `google-services.json` file and move it into the `app/` folder.
   - Enable **Firestore** and **Google Authentication** inside Firebase sign-in providers.
3. **Build:** Gradle will automatically resolve the required Jetpack Compose, Material 3, and Room SQLite libraries automatically on compile.
4. **Deploy:** Press `Run` to launch the application on a target physical device or emulator. Enjoy your pristine alarm clock!
