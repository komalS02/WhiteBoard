# IFP Whiteboard

An offline whiteboard app for Android Interactive Flat Panels (65″–85″), written in Kotlin.
Strokes, shapes and text are saved locally as structured `.json` files.

- **No Jetpack (androidx) and no third-party libraries.** The app uses only the Android SDK and
  the Kotlin standard library. JSON is handled with Android's built-in `org.json`.
- **MVVM + Clean Architecture**, following SOLID principles.
- **UI is XML only**, plus one custom `View` that draws the board with `Canvas`, `Paint` and `Path`.
- **Works offline.** The app requests no permissions at all (not even internet).

---

## Features

| Area | What it does |
|---|---|
| ✏ Freehand drawing | Finger and stylus. Strokes are smoothed with quadratic curves (`Path.quadTo`), and historical touch points are used for fast stylus input. Each stroke stores its points, color and width. |
| 🧼 Eraser | A pixel eraser you drag across the board. A grey circle highlights the area being erased. It cuts into strokes, shapes **and text**. A stylus's eraser end erases automatically, whatever tool is selected. |
| 🗑 Full-selection removal | **Select** an item (text, shape or stroke) and tap **Delete**. For text, tap it with the **Text** tool and choose **Delete**, or clear all its text. |
| 🎨 Width & color | Thin / Medium / Thick buttons and a 6-color palette. With an item selected, tapping a color or width changes that item. |
| 🔺 Shapes | Rectangle, circle, line and polygon (4–8 sides; tap **Sides** to change). Drag to place and size a shape. Later, **Select** it to move it, or drag its blue corner handle to resize it. |
| 🔠 Text | Tap the **Text** icon to open the text dialog right away; the text is placed in the middle of the visible board (multi-line, Small / Medium / Large). With the Text tool active you can also tap empty space to place text there, or tap existing text to edit it. Use **Select** to move it, drag its blue corner handle to make the text bigger or smaller, and use the palette to recolor it. |
| 💾 Save & Open | **Save** writes `whiteboard_yyyyMMdd_HHmmss.json`. **Open** shows every saved board as a thumbnail; tap one to load it. |
| 🔁 Undo / Redo | Every change can be undone, including **Clear** and **Open**. The last 100 steps are kept. |
| 🖼 Export PNG | **Export PNG** saves the whole board (including anything panned off-screen) as `whiteboard_yyyyMMdd_HHmmss.png`. |
| 🔍 Zoom & Pan | Two fingers pinch-zoom (25%–500%) and pan. The top bar shows the current zoom (e.g. **135%**); the **Reset** button next to it goes back to 100%. |
| 👆 Long-press to select | Long-press any item while using Pen, a shape tool or Text: the app switches to **Select** with that item picked, and you can drag it straight away. |
| 🧾 Thumbnails | The Open dialog draws a preview of each saved board. |
| ↩ Safe exit | Pressing Back with unsaved changes asks before leaving. |
| 🔄 Configuration changes | The board, undo history and zoom survive resizes, multi-window and density changes. |

## Setup

### Requirements
- Android Studio (Narwhal or newer) with **JDK 17**.
- Android SDK Platform **36**.
- A device or panel running **Android 8.0 (API 26)** or newer.

### Build and run
```bash
./gradlew assembleDebug          # builds app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # installs it on the connected device
```
Or open the project folder in Android Studio and press **Run**.

### Deploying to an IFP
1. On the panel, turn on **Developer options → USB debugging**. Most IFPs expose this under
   *Settings → About → tap "Build number" 7 times*. Some vendors hide it behind a service menu.
2. Connect it by USB, or over the network with `adb connect <panel-ip>:5555`.
3. Install the app: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
4. Or copy the APK to a USB stick and open it with the panel's file manager. You may need to allow
   "Install unknown apps" for the file manager.

The app is landscape-only (`sensorLandscape`). The UI scales on three size levels:

| Resource folder | Target | Example |
|---|---|---|
| `values/` | phones | 44dp touch targets, 76dp tool rail |
| `values-sw600dp/` | tablets | 52dp touch targets, 96dp tool rail |
| `values-sw800dp/` | 65″–85″ panels | 64dp touch targets, 124dp tool rail, bigger text and icons |

Both toolbars scroll when there isn't room for every button, so nothing is cut off on small screens.

### Where files are stored
App-specific storage. No permission is needed, and files can be reached over USB or adb:

```
/sdcard/Android/data/com.ifp.whiteboard/files/whiteboards/   ← .json boards
/sdcard/Android/data/com.ifp.whiteboard/files/Pictures/      ← exported .png images
```
If external storage is unavailable, the app falls back to internal storage (`files/whiteboards`).

To copy boards between the panel and a computer:
```bash
adb pull /sdcard/Android/data/com.ifp.whiteboard/files/whiteboards/ .
adb push my_board.json /sdcard/Android/data/com.ifp.whiteboard/files/whiteboards/
```

### Sample files
Two sample boards are in [`app/src/main/assets/samples/`](app/src/main/assets/samples):

- `whiteboard_20250115_093000.json`: a title, rectangle, circle, line, freehand strokes and a pixel-erased stroke.
- `whiteboard_20250116_141500.json`: a hexagon and a 4-sided polygon, an arrow, and a multi-line text that has been partially erased.

On first launch they are copied into the save folder, so they show up in **Open** straight away.

---

## File format

A board is one JSON object with three arrays. The basic layout matches the assignment's example;
every extra field is optional when reading.

```json
{
  "version": 1,
  "strokes": [
    {
      "points": [[10, 10], [15, 20], [20, 30]],
      "color": "#FF0000",
      "width": 3,
      "z": 0
    }
  ],
  "shapes": [
    {
      "type": "rectangle",
      "topLeft": [50, 50],
      "bottomRight": [150, 100],
      "color": "#0000FF",
      "width": 6,
      "z": 1
    }
  ],
  "texts": [
    {
      "text": "Hello IFP!",
      "position": [300, 400],
      "color": "#000000",
      "size": 24,
      "z": 2,
      "erasers": [ { "points": [[310, 410], [360, 410]], "width": 30 } ]
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `version` | Format version, currently `1`. |
| `points`, `topLeft`, `bottomRight`, `position` | `[x, y]` in board pixels. `(0, 0)` is the top-left of the board at 100% zoom. Whole numbers are written as integers; others are rounded to one decimal place. |
| `color` | `#RRGGBB`, or `#AARRGGBB` when the color is translucent. |
| `width` | Line width in pixels (strokes and shapes). |
| `type` | `rectangle`, `circle`, `line` or `polygon`. |
| `topLeft` / `bottomRight` | The shape's bounding box. **For a `line` these are its start and end points**, so they can point in any direction. |
| `sides` | Polygon only: number of corners (4–12). It is a regular polygon fitted inside the box. |
| `text`, `size` | Text content (may contain `\n`) and font size in pixels. `position` is the top-left of the text box. |
| `z` | Drawing order across all three arrays: higher values are drawn on top. Entries without `z` go on top, in file order. |
| `erasers` | Pixel-eraser marks on this element: a path (`points`) and a brush `width`. Each mark clears only this element's pixels, and moves with the element. Omitted when empty. |

Reading is forgiving. An entry with a missing or invalid field (unknown shape type, empty points,
bad color, …) is skipped or given a default, and the rest of the file still loads. Files are
written to a temporary file first and then renamed, so a crash can't leave a half-written board.

### How pixel erasing is stored
Erasing does not delete data: each element keeps the eraser marks that touched it. When the board
is drawn, an element with marks is drawn into its own layer (`Canvas.saveLayer`), and the marks
are drawn with a `PorterDuff.Mode.CLEAR` paint. This gives true pixel-level erasing of strokes,
shapes and text. It stays fully vector-based, so it can be saved, undone, moved and zoomed without
losing quality.

---

## Architecture

Three layers. Dependencies point inwards only: **presentation → domain ← data**. The domain
layer is pure Kotlin with no Android imports.

```
com.ifp.whiteboard
├── WhiteboardApplication.kt        Creates the AppContainer
├── di/
│   └── AppContainer.kt             Manual dependency injection: the only place that picks implementations
│
├── domain/                         ── Pure Kotlin business rules (no Android imports)
│   ├── models/                     Point, BoardRect, BoardElement (Stroke/Shape/Text), EraseMark, Board…
│   ├── repository/                 WhiteboardRepository, ImageRepository (interfaces)
│   ├── usecases/                   SaveBoard, GetSavedBoards, ExportImage
│   └── editing/                    BoardEditor (pure editing functions), ShapeGeometry,
│                                   UndoRedoHistory, ElementMeasurer (interface)
│
├── data/                           ── How data is stored
│   ├── services/                   BoardJsonSerializer (org.json), ColorHex, FileStorage,
│   │                               TimestampFileNamer, SampleBoardInstaller
│   └── repository/                 FileWhiteboardRepository, FileImageRepository
│
└── presentation/                   ── What the user sees
    ├── common/                     ObservableValue (a LiveData stand-in), OneTimeEvent, TaskRunner
    ├── viewmodels/                 WhiteboardViewModel, WhiteboardUiState, Tool/Thickness/TextSize
    ├── views/                      WhiteboardView: the custom Canvas drawing view
    ├── rendering/                  BoardRenderer, BoardImageRenderer, PathFactory, PaintElementMeasurer
    └── ui/                         MainActivity, ToolbarController, TextInputDialog, SavedBoardsDialog
```

These folders map onto the structure suggested in the assignment:
`models` → `domain/models`, `services` → `data/services`, `views` → `presentation/views`,
`viewmodels` → `presentation/viewmodels`, `ui` → `presentation/ui`.

### Data flow (MVVM, one-way)

```
 touch ─► WhiteboardView ──Listener──► MainActivity ──► WhiteboardViewModel
                ▲                                             │ BoardEditor (domain) → new immutable list
                │                                             │ UndoRedoHistory.record(old)
                └──── render(state) ◄── ObservableValue<WhiteboardUiState>
```

- The **View** only turns touches into intent ("a stroke was drawn with these points"). It shows
  live previews but never changes the board itself.
- The **ViewModel** holds the single `WhiteboardUiState`. It applies domain rules and publishes a
  new immutable state.
- The **Activity** just wires the two together. It has no board logic.
- **Saving, loading and exporting** run on one background thread through `TaskRunner`, and the
  results come back on the main thread. Because elements are immutable, a background save can
  never see a half-changed board.

### Replacing Jetpack without libraries

| Jetpack piece | Replacement here |
|---|---|
| `ViewModel` | A plain class kept across configuration changes with `Activity.onRetainNonConfigurationInstance()`. |
| `LiveData` / `StateFlow` | `ObservableValue<T>`: a main-thread value holder with observe/dispose. |
| Coroutines | `TaskRunner`: a single-thread `Executor` plus a main-looper `Handler`. |
| Gson / kotlinx.serialization | `org.json`, which ships with Android. |
| AppCompat / Material | Platform `Activity`, `android:Theme.Material.Light`, XML shapes and vector drawables. |
| `OnBackPressedDispatcher` | `OnBackInvokedDispatcher` on Android 13+, `onBackPressed()` below that. |
| Hilt / Dagger | `AppContainer`: manual constructor injection. |

### SOLID in practice

- **S**ingle responsibility. `BoardJsonSerializer` only converts JSON, `FileStorage` only does file
  input/output, `BoardRenderer` only draws, `ToolbarController` only binds the buttons, and
  `MainActivity` only wires things together.
- **O**pen/closed. Adding an element type means adding a `BoardElement` subclass. Kotlin's
  exhaustive `when` then marks every place that must handle it.
- **L**iskov substitution. Every `BoardElement` supports the same operations (move, recolor,
  erase, re-id), so editing code treats them all the same way.
- **I**nterface segregation. The interfaces are small: `WhiteboardRepository`, `ImageRepository`
  and `ElementMeasurer`.
- **D**ependency inversion. Use cases and `BoardEditor` depend on interfaces. Only `AppContainer`
  knows the concrete file-based and `Paint`-based classes.
