# OnTime

**Everything on time.** OnTime is an Android app for students and teachers that keeps the lesson schedule, assignments and lesson alarms in one place.

- **Students** check their timetable, keep track of homework deadlines and get a reminder before every class.
- **Teachers** manage their teaching schedule, plan assignments for their classes and follow the deadlines.

All data is stored on the device, so the app works without an internet connection. Only the holidays screen needs the internet.

## Team

| Member | Contribution |
|---|---|
| **Zarip Kanat** | Schedule screen, lesson details, add / edit lesson form, navigation, Room database for lessons, DataStore theme setting and Settings screen, schedule import / export (ML Kit scanner, PDF, JSON) |
| **Bekzat Nurtaiuly** | Tasks screens, Alarm screens, Room storage for assignments and alarms, public holidays from a REST API (Retrofit), lesson alarm notifications with WorkManager |

## Features

### Schedule
- Weekly timetable with day chips Mo–Su. Today is selected when the app opens, and lessons are sorted by time.
- Lesson details: type, day, time, room, group and note, plus the assignments of this lesson.
- One form to add and edit a lesson, with quick time slots and validation (name is required, time in HH:MM format, start before end).
- Deleting a lesson asks for confirmation and also deletes its assignments and alarm.

### Tasks (assignments)
- List of all assignments with a "done" checkbox and the filters All / Active / Done.
- Sorted by the nearest deadline. Overdue assignments are shown in red.
- Add and edit an assignment: title, description, related lesson and a deadline picked with a date picker.
- An assignment can be added straight from a lesson, with the lesson already selected.

### Alarms and notifications
- Every lesson has its own alarm, grouped by day, with the ring time and an on/off switch.
- A card at the top shows when the next alarm rings and how much time is left.
- The alarm settings screen sets how many minutes before the lesson the alarm rings.
- A real notification appears at the ring time, for example *"CSS 341 in 15 min – Room VR 22, starts at 15:30"*. Tapping it opens the app.
- Alarms work even when the app is closed. They are scheduled with **WorkManager**, repeat every week and are updated as soon as a lesson or an alarm changes.

### Public holidays (REST API)
- A calendar icon on the Schedule screen opens the public holidays of Kazakhstan for the current year.
- The data comes from the free [Nager.Date](https://nagerholidays.com) API.
- The screen shows a progress indicator while loading, the list on success, an error message with a **Retry** button when there is no internet, and a message when the list is empty.

### Schedule import and export (Settings → Import & export)
- **Scan a screenshot or a PDF** of a university timetable. ML Kit reads the text on the device, and the found lessons are shown in a preview before they are added.
- **Export / import** the whole schedule as a JSON file, for example to move it to another phone.
- **Delete all lessons** with one button (after a confirmation).

### Settings
- Theme: Same as system, Light or Dark. The choice is saved with DataStore and stays after the app is restarted.

## Screenshots

| Schedule | Lesson details | Tasks |
|---|---|---|
| <img src="docs/screenshots/schedule.png" alt="Schedule" width="220"> | <img src="docs/screenshots/lesson_details.png" alt="Lesson details" width="220"> | <img src="docs/screenshots/tasks.png" alt="Tasks" width="220"> |

| Alarms | Holidays | Import & export |
|---|---|---|
| <img src="docs/screenshots/alarms.png" alt="Alarms" width="220"> | <img src="docs/screenshots/holidays.png" alt="Holidays" width="220"> | <img src="docs/screenshots/import_export.png" alt="Import & export" width="220"> |

| Settings |
|---|
| <img src="docs/screenshots/settings.png" alt="Settings" width="220"> |

## Architecture

The app follows **MVVM**. The UI only shows state, ViewModels hold the UI logic, and repositories are the single place that talks to the database, the network, files and WorkManager.

```
Compose screen  ──events──▶  ViewModel  ──▶  Repository  ──▶  Room / Retrofit / DataStore / files
      ▲                          │
      └──── StateFlow (UI state) ┘
```

- **Model**: `data/model` (`Lesson`, `Assignment`, `LessonAlarm`, `ThemeMode`).
- **Data**: `data/local` (Room entities, DAOs, `AppDatabase`), `data/remote` (Retrofit API and DTO), `data/file` and `data/scan` (JSON files and ML Kit scanner), `data/repository` (repositories).
- **ViewModel**: one ViewModel per screen. It exposes a `StateFlow` that the screen collects, so the UI updates by itself when the data changes.
- **View**: Jetpack Compose screens in `ui/...` and reusable components in `ui/components` (`AppTopBar`, `LessonItem`, `AssignmentItem`, `AlarmItem`, `DaySelector`).
- **Background work**: `alarm/` (`AlarmScheduler`, `AlarmWorker`, `AlarmNotifications`).

### Navigation
Navigation Compose with a bottom bar (Schedule, Tasks, Alarm) and these routes:

| Route | Screen |
|---|---|
| `lesson/{lessonId}` | Lesson details |
| `lesson_edit?lessonId={lessonId}` | Add / edit lesson |
| `assignment_edit?assignmentId={id}&lessonId={id}` | Add / edit assignment |
| `alarm/{lessonId}` | Alarm settings of a lesson |
| `holidays`, `settings`, `schedule_import` | Holidays, Settings, Import & export |

Every inner screen has a back button in the top bar.

### Local storage
- **Room** database `ontime_database` with three tables: `lessons`, `assignments` and `alarms`. Each table has a DAO with create, read, update and delete queries. The repositories observe the tables as `Flow`, so every screen sees changes right away.
- **DataStore** keeps the theme preference.

## Technologies
- Kotlin, Coroutines, Flow / StateFlow
- Jetpack Compose, Material 3
- MVVM, ViewModel
- Navigation Compose
- Room (with KSP)
- DataStore Preferences
- Retrofit + Gson converter
- WorkManager, notifications
- ML Kit Text Recognition, `PdfRenderer`, Storage Access Framework, Gson
- JUnit unit tests

## How to run
1. Clone the repository: `git clone https://github.com/Zench1k-code/OnTime.git`
2. Open the project in Android Studio and let Gradle sync.
3. Run the `app` configuration on an emulator or a phone with Android 7.0 (API 24) or newer.
4. On Android 13+ allow notifications when the app asks, so lesson alarms can be shown.
