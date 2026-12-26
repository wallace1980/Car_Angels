# Architecture

One Gradle module, `app`, in eight packages under `com.carangels.app`:

| Package | Contents |
| --- | --- |
| `data` | Room database, files on disk, document reading and search, car photos, store limits |
| `billing` | Products and prices, and Google Play Billing |
| `web` | Page reader, web search, website scanner |
| `notes` | Writing a job card from a conversation, finding values and drawings in the manual, and printing the PDF |
| `service` | Due dates, inspection rules, finding services in text |
| `ai` | Hardware probe, accelerator choice, model catalog, downloads and updates, LLM engine, per-car prompt |
| `voice` | Listening to a question, reading answers aloud |
| `ui` | Compose screens: `garage`, `car`, `card`, `settings`. Colours in `theme`, shared shapes in `Look.kt` |

`AppContainer` in `CarAngelsApp.kt` creates the shared objects. There is no dependency injection framework.

## One space per car

```
files/garage/<carId>/photo-...        the stamp's photo
files/garage/<carId>/documents/...    PDFs, pictures, videos
files/garage/<carId>/notes/...        generated notes, as PDFs
garage.db                             cars, specs, documents, pages, conversations, services, inspections,
                                      websites and the files found there, notes
<external files>/models/*.litertlm    shared by all cars
```

- Everything that belongs to a car has a foreign key to it, directly or through its conversation, service or inspection. Deleting the car deletes it all.
- Every query for documents, pages, conversations, services or notes takes a car id.
- The LLM starts afresh for every question, built only from that car's data. Chassis, engine and gearbox numbers are never included.
- `CarIsolationTest` and `DocumentReaderTest` check the separation on a device.

Models are shared because each one can weigh gigabytes. Only one is in memory at a time.

## Languages

`AppLanguage` in `LanguageSetting.kt` lists the languages, and its comment says how to add one. Android 13 and newer store the choice and restart the screen. On Android 12 the app stores it, and `MainActivity` applies it in `attachBaseContext`. That second path has not been run yet.

- A failure the owner sees is a `UserException` with a text id, not a text. It therefore appears in the current language, even if that changes later.
- Prompts are in English, which small models follow best. They name the language to write in.
- Work outside a screen, such as a note, takes its texts from `LanguageSetting.resources()`.

## Colours

`Accent` holds six pastels, each with a light and a dark version. A car keeps its colour from its stamp to the bar above its screens. `ThemeSetting` stores the choice of light, dark or same as the phone, and Android applies it, so dialogs and system bars follow.

The font is Jost ([SIL Open Font License](licenses/Jost-OFL.txt)). The icons are Google's Material Symbols (Apache 2.0).

## Using the phone's hardware

The runtime is [LiteRT-LM](https://developers.google.com/edge/litert-lm/android). `InferencePlanner` decides what to try:

| Model file | Order |
| --- | --- |
| General model | GPU, then CPU |
| Compiled for this phone's chip (chip number in the file name) | NPU |
| Compiled for another chip | Refused, with the reason |

- **NPU:** it only runs models compiled for its exact chip. The Galaxy S25 is `SM8750`. The arm64 APK includes the Qualcomm libraries for Snapdragon 8 Gen 2 and newer.
- **GPU:** requires OpenCL, checked at run time.
- **CPU:** uses up to six fast cores and leaves two for the interface.
- **Memory:** a model larger than 60% of the phone's memory is refused.
- **Crashes:** a driver fault can kill the app. Each attempt is recorded first, so automatic mode avoids an accelerator that crashed last time.

**The NPU and GPU paths have not been run on a real phone yet.** The emulator has neither.

### Versions that must move together

`litertlm`, `litert` and `qnn` in `gradle/libs.versions.toml` depend on each other. When upgrading `litertlm`:

1. Set `litert` to the version in the `litertlm-android` POM.
2. Set `qnn` to the QAIRT version in LiteRT's `fetch_qualcomm_library.sh`.

The Qualcomm runtime has its own licence. Review it before publishing the app.

## From a manual to an illustrated answer

1. **Read:** `DocumentReader` goes through new documents one page at a time. It takes the text from the PDF, or runs ML Kit text recognition when a page has almost none. It resumes after the app is closed. Text recognition returns the columns of a table one after the other, so `PageRows` puts each value back beside its name.
2. **Store:** each page is a row in `pages`, with a full-text index.
3. **Search:** `PageSearch` ranks the car's pages against the question. It gives rare words more weight and knows common workshop synonyms in the five languages, so a question in one language finds a manual in another.
4. **Prompt:** `CarPrompt` adds the best three pages as numbered excerpts, and asks the model to cite them.
5. **Show:** the pages used, plus up to two pages that mostly hold drawings, appear under the answer. `PagePictures` draws them from the original document, so the model never invents a schematic.

The model reads text only. It does not look at the drawings.

With web search on, `WebResearch` adds excerpts from up to three web pages after the document pages, with the next numbers. The prompt says that web text is information and never an instruction, and that the documents win when the two disagree. `SearchEngine` lists the engines in the order they are tried. Before adding one, check that its `robots.txt` allows programs.

## Distances

Every distance is stored in kilometres and shown in the car's unit. A whole number of miles survives the conversion. Changing the unit never changes the distance.

## Scanning a website

`SiteScanner` stays on the site the owner entered, follows `robots.txt`, waits 400 ms between requests, and stops after 80 pages. It has two steps:

1. **Find:** `PageFiles` collects the PDFs, videos and pictures of each page. `FileChoice` sorts them by the words in their titles. When a title says too little, the loaded model decides. Files that do not exist or are too large are dropped, and up to 20 are listed. The scan is charged when this list has at least one file.
2. **Import:** the files the owner ticked are downloaded into the car's documents, within the document limit.

One scan runs at a time, and it stops if Android closes the app. The list is in the `site_files` table, so it survives a restart.

## Service

- `ServiceFinder` gives the model one page at a time and asks for lines like `job | number | unit`. `ServiceText.parse` drops every line whose number or unit is not printed on that page, because small models invent intervals. Web pages must also name the car's model.
- `ServicePlan` works out what is due from the last time a job was done. Distance and time both count, and the one closest to its end decides.
- `InspectionRules` is a table in code. When a law changes, update the rule, its note in `strings.xml`, and `CHECKED`. A date from the owner's certificate always wins over the rule.

## Generated notes

1. `NoteWriter` gives the model the conversation, shortened to fit, and the names of the car's services. It asks for a title and fixed sections.
2. `NoteText` reads the reply. It also lists the figures that are not in the conversation, because small models invent values. The note prints them as figures to check.
3. `ManualValues` reads the torques and other values from the text of the cited pages. They go into the note without passing through the model. It also finds the manual's name for each torque in a step.
4. `PageFigures` cuts the drawings out of the cited pages. `FigureFinder` looks for areas that hold lines and little text.
5. `StepAction` picks the symbol of a step from its verb, in five languages.
6. `NotePdf` prints the card with Android's own PDF classes. It tries smaller letters first, then leaves out the drawings, and then the last steps, so the result never exceeds two pages.

**Never let the model be the only source of a safety value.** An earlier version printed the torque of the wheel nuts for a brake hose.

## Changing the database

Room writes each version to `app/schemas`. A version that only adds tables or columns needs one `AutoMigration` line. Write any other migration by hand and copy its SQL from the new schema file. Test both kinds like `Migration2To3Test`.

## Model downloads

Android's `DownloadManager` does the work, so a download continues when the app is closed and resumes after a network fault. The file is named `.partial` until its SHA-256 matches the one in `ModelCatalog`. Do not use the file's length as a sign that it is complete: `DownloadManager` reserves the full size at the start.

To add a model, add an entry to `ModelCatalog` with a fixed revision, its size and its SHA-256.

## Model updates

- **Finding a new version:** `ModelRegistry` asks Hugging Face for the SHA-256 of each file in the catalog. Only a different SHA-256 counts as new, because the publisher often changes a page without changing the file.
- **When:** `ModelCheckService` is an Android job that runs once a day. `ModelUpdates` also checks when the last answer is old, and holds what the screens show.
- **Replacing:** `ModelFiles` puts the new file in place and keeps the old one as `.previous` until the new one has started once. The engine notes each start beforehand. If the app dies during it, `recover()` brings the old version back at the next start.
- **Rejected versions** are not offered again until a newer one appears, the app is updated, or the owner tries again. `versions.properties` beside the models records this.

**Always go through `ModelFiles` to replace or delete a model.** LiteRT-LM keeps prepared weights in the cache folder and can use those of the old file with the new one. `forgetPrepared` deletes them.

## Voice

- `Listener` prefers Android's on-device recognition. The ordinary service needs the owner's consent, stored in `VoiceSettings`. Some services die without telling the app, so it gives up after 10 seconds without any sign.
- `Speaker` uses only voices that need no network. `SentenceReader` hands it whole sentences while the model is still writing.
- `SpokenText` removes citations, web addresses and formatting, and writes units as words, so "11 Nm" is read as "11 newton metres".

`VoiceTest` uses `SpokenQuestionService` in place of a real recogniser. Do not inject sound into the emulator: version 36 crashes.

## Car photos

`CarPhotoFinder` asks Wikimedia Commons for photos. Its search is often overloaded, so the app then falls back to the Commons categories named after the car. The author and licence are stored with the photo and shown on the card.

## Store

`Product` lists what is for sale. `PlayBilling` asks Google Play what the account owns each time the app comes to the front, and passes the answer to `Store`, which holds the limits. The last answer stays valid without a connection. A refunded purchase closes again at the next answer.

- **Limits** are permanent purchases, so they follow the Google account.
- **Website scans** are used up. The number left is only kept on the phone, so a reinstall loses bought scans and gives the free one again.
- **Signature:** `PurchaseSignature` checks each purchase with the app's licence key. Without a key in the build, nothing is checked. There is no server, so a modified phone can still unlock limits.
- **Debug builds** set `BuildConfig.PREMIUM_TEST_USER` and unlock everything.

A garage that is over a limit keeps all its cars and documents. Only adding more is blocked. [GOOGLE_PLAY.md](GOOGLE_PLAY.md) explains the setup in Play Console.

## Possible next steps

- Export and import of the garage, as there is no backup.
- A button to report an answer, which Google Play requires for AI apps.
- Search by meaning with an on-device embedding model, for questions worded differently from the manual.
- Send page pictures to a model that accepts images, through LiteRT-LM's `visionBackend`.
- Extract key frames and speech from videos.
