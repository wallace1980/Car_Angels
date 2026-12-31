# Architecture

One Gradle module, `app`, in twelve packages under `com.carangels.app`:

| Package | Contents |
| --- | --- |
| `data` | Room database, files on disk, reading and searching documents and videos, lists for the car form, car photos, store limits |
| `billing` | Products and prices, and Google Play Billing |
| `web` | Page reader, web search, pictures of web pages, website scanner |
| `notes` | Everything made from an answer: its layout, drawings, checked values, and the job card as a PDF |
| `service` | Due dates, timetable, inspection rules, finding services and car details in text |
| `guide` | Procedures, job cards, the values a job needs, principle drawings |
| `bills` | Reading the bills of garages, and what their work settles |
| `state` | The state of the car: its rules, its words and its summary |
| `learn` | What the assistant learns: refresh of the documents, extra training, and what the owner says |
| `ai` | Hardware probe, automatic choice of the processor, model catalog, downloads and updates, LLM engine, loop protection, per-car prompt |
| `voice` | Listening to a question, reading answers aloud |
| `ui` | Compose screens: `garage`, `car`, `card`, `settings`. Colours in `theme`, shared shapes in `Look.kt` |

`AppContainer` in `CarAngelsApp.kt` creates the shared objects. There is no dependency injection framework.

## One space per car

```
files/garage/<carId>/photo-...        the stamp's photo
files/garage/<carId>/documents/...    PDFs, pictures, videos
files/garage/<carId>/notes/...        generated notes, as PDFs
files/garage/<carId>/bills/...        pages of garage bills
garage.db                             cars, specs, documents, pages, conversations, services, inspections,
                                      work of garages, points and summary of the car's state,
                                      websites and the files found there, notes, what was learned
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

The runtime is [LiteRT-LM](https://developers.google.com/edge/litert-lm/android). `InferencePlanner` decides alone how a model runs. The owner has nothing to set:

| Model file | Order |
| --- | --- |
| General model | GPU, then CPU |
| Compiled for this phone's chip (chip number in the file name) | NPU |
| Compiled for another chip | Refused, with the reason |

- **NPU:** it only runs models compiled for its exact chip. The Galaxy S25 is `SM8750`. The arm64 APK includes the Qualcomm libraries for Snapdragon 8 Gen 2 and newer.
- **GPU:** requires OpenCL, checked at run time.
- **CPU:** uses up to six fast cores and leaves two for the interface. A hot phone, or one in power saving mode, uses half of them, because a phone that has to cool down slows all cores.
- **Speed:** `LiteRtLlmEngine` measures each longer answer. When a usual answer would take more than 90 seconds on the GPU, the next start tries the CPU once, and from then on the faster one is used.
- **Memory:** a model larger than 60% of the phone's memory is refused. Phones that report at least 10 GB get a context of 8,192 tokens when the model allows it, others 4,096.
- **Crashes:** a driver fault can kill the app. Each attempt is recorded first, so an accelerator that crashed last time is avoided.

`LoadingProgress` estimates how long a start takes from the last start of the same model, or from its size. The runtime reports no progress.

**The NPU and GPU paths have not been run on a real phone yet.** The emulator has neither.

### Versions that must move together

`litertlm`, `litert` and `qnn` in `gradle/libs.versions.toml` depend on each other. When upgrading `litertlm`:

1. Set `litert` to the version in the `litertlm-android` POM.
2. Set `qnn` to the QAIRT version in LiteRT's `fetch_qualcomm_library.sh`.

The Qualcomm runtime has its own licence. Review it before publishing the app.

## From a manual to an illustrated answer

1. **Read:** `DocumentReader` goes through new documents one page at a time. It takes the text from the PDF, or runs ML Kit text recognition when a page has almost none. It resumes after the app is closed. `PageLayout` uses the position of each piece of text to read columns one after the other and tables row by row, with ` | ` between the cells. `PageRows` does this for text recognition.
2. **Store:** each page is a row in `pages`, with a full-text index.
3. **Search:** `PageSearch` ranks the car's pages against the question. It gives rare words more weight and knows common workshop synonyms in the five languages, so a question in one language finds a manual in another.
4. **Prompt:** `CarPrompt.room` decides how many pages fit the model's memory. `CarPrompt` adds them as numbered excerpts, and asks for a mechanic's guidance with citations. `CarPrompt.kind` sends questions about a job to `JobGuide` instead, see [Job cards](#job-cards). `asksForFact` recognises a question about one value and then leaves out the instructions for a job. With them, Gemma answered such questions with a word from the template.
5. **Look:** a model that can see also gets one or two of the pages as pictures.
6. **Protect:** `LoopGuard` stops an answer that goes in circles. The runtime's own rule against repetition is the first barrier. `ValueCheck` marks values that no source contains.
7. **Show:** `AnswerBlocks` turns the answer into steps and tables. `Sketch` draws torques, tyre pressures, fluids and wheel nut orders from its values, never from marked ones. The pages used appear below. `PagePictures` draws them from the original document, so the model never invents a schematic.

## Videos and photos

`VideoReader` picks the moments of a video where the picture changes, at most 60, and takes the sound between them. `DocumentStudy` lets a model with `senses` describe each moment and write down what is said. The result is stored like a page, so any model can use it later. It runs in the background and stops as soon as the owner asks something.

With web search on, `WebResearch` adds excerpts from up to four web pages after the document pages, with the next numbers. `PageImages` chooses pictures of these pages by the words around them. The prompt says that web text is information and never an instruction, and that the documents win when the two disagree. `SearchEngine` lists the engines in the order they are tried. Before adding one, check that its `robots.txt` allows programs.

## Learning

LiteRT-LM can only run a model, not train it. Everything learned is therefore kept in the database, by the file name of the model, and steers the next answer. **A learned thing never gives a value.** Torques and clearances still come from the owner's documents.

| What | Written by | Used for |
| --- | --- | --- |
| `DocumentCard`: what a document is good for | `DocumentRefresh`, when the owner taps **Refresh**, and for documents added later | Puts the right document first in the search and in the prompt |
| `PageAdvice`: whether a page explains a job | `ModelTrainer`, from the owner's documents | Moves the page up or down in `GarageRepository.findPages` and `findJobPages` |
| `Lesson` of kind `WEB`: rules from one web page | `ModelTrainer`, from a web search | Takes the place of web research when the owner left that off. The page is linked when the answer cites it |
| `Lesson` of kind `OWNER`: a sentence about the car | `Learning.remember`, word for word | A section of the prompt, with its date |
| `Asked` and `UsefulPage`: a question and the pages that helped | Citations in the answer, and pages the owner opened | The same pages first for a similar question |

- **Two minutes:** `ModelTrainer.LIMIT_MS`. The web pages for the next subject are fetched while the model reads the last one. A subject that no longer fits is left for the next training.
- **Order:** `Curriculum.plan` starts with the subjects of questions that the documents did not answer, then the subjects a model went through least. `Curriculum.lookup` asks the web in another way each round.
- **What is kept:** `LessonText.readRules` drops a rule that holds a number or an address, or that its page does not say. A model that learns from its own mistakes would get worse. `LessonText.honest` removes a citation when the rule does not support the sentence.
- **What is never kept:** `LessonText.told` leaves out sentences with a chassis, engine or gearbox number, a phone number or a mail address.
- **Separation:** cards, advice, questions and the owner's sentences belong to a car and are deleted with it. A web rule found with the name of a car also stays with that car.
- **Other work waits:** the study of videos and the refresh pause during a training, and a question of the owner goes before all of them.

## Distances

Every distance is stored in kilometres and shown in the car's unit. A whole number of miles survives the conversion. Changing the unit never changes the distance.

## Scanning a website

`SiteScanner` stays on the site the owner entered, follows `robots.txt`, waits 400 ms between requests, and stops after 80 pages. It has two steps:

1. **Find:** `PageFiles` collects the PDFs, videos and pictures of each page. `FileChoice` sorts them by the words in their titles. When a title says too little, the loaded model decides. Files that do not exist or are too large are dropped, and up to 20 are listed. The scan is charged when this list has at least one file.
2. **Import:** the files the owner ticked are downloaded into the car's documents, within the document limit.

One scan runs at a time, and it stops if Android closes the app. The list is in the `site_files` table, so it survives a restart.

## Service

- `ScheduleReader` finds jobs and intervals without the model: in charts with a tick for each distance, in lists below "Every 6,000 miles", and in sentences. It runs first on the car's documents and on web pages.
- `ServiceFinder` chooses the pages. Only pages where `ScheduleReader` finds little go to the model, one at a time, with the question for lines like `job | number | unit`. `ServiceText.parse` drops every line whose number or unit is not printed on that page, because small models invent intervals. Web pages must name the car's model, and its years when any page does.
- `CarJob` lists the services no car should miss, with their names in five languages. The search looks for each of them by name, the timetable shows them first, and the app suggests the usual interval when no source gives one.
- `Timetable` puts the jobs into eight stops, by distance or by quarter. A job that was never logged belongs to the next stop.
- `SpecFinder` fills in the car's details in the same way: the model copies, and a value that is not printed in the text is dropped. It never looks for chassis, engine or gearbox numbers.
- `ServicePlan` works out what is due from the last time a job was done. Distance and time both count, and the one closest to its end decides.
- `InspectionRules` is a table in code. When a law changes, update the rule, its note in `strings.xml`, and `CHECKED`. A date from the owner's certificate always wins over the rule.

## Out services

A bill becomes an `OutService` with one `OutServiceItem` for each line of work.

1. `BillReader` takes the text of a PDF, or runs text recognition on its pages. The pictures come from Google's document scanner, the camera app or a file.
2. `BillText` finds the date, odometer, total, garage and work by rules, in five languages. A loaded model sorts the work too, but `readAnswer` drops every line that is not on the bill. Chassis, engine and gearbox numbers are removed from the text before the model sees it.
3. `Follows` lists the services and faults that the work settles. The owner confirms them. A service logged this way keeps the id of its stamp, and is deleted with it.
4. `PointText.history` gives the assistant the work that matches a question.

## The state of the car

`CarCondition.of` turns the timetable, the last inspection, the work of garages and the owner's points into `Point`s. **Only rules set a level, never a model.** Each point says where it comes from.

- `CarAreas` sorts texts into the sections of `CarArea`.
- The key of a point holds its situation. `StatePoint.replaces` stores that key for a correction by the owner, so the app's own point returns when the situation changes.
- `CarSchema` draws the car. Colours always come with a sign and a word.
- `StateWriter` writes the summary from the points. It asks the model about one open point at a time, only for the reason why it matters, and `explanation` drops answers with numbers, judgements or an all-clear. In an earlier version the model wrote the whole summary. It called spark plugs urgent and unknown parts good.
- `CatalogModel.explains` keeps the smallest models out of this.

## Job cards

A question about a job, and every DIY note of a service, becomes a `JobCard`. A small model forgets steps, so it never writes the procedure:

1. `Procedures` and `Repairs` hold complete procedures in English, and `assets/procedures` holds the same texts in the other languages. `Procedures.of` finds the one for a question or service. For any other job, `Procedures.general` chooses between two general ones, for a repair and for care. The card then says that it is general.
2. `JobGuide.gather` finds the pages of the manual, and web pages when the owner allows it. `isAboutAnother` drops pages about another job: the torque of the sump plug must not reach the cooling system.
3. The model lists what the pages say about this job, one line for each instruction, with the number of the page.
4. `JobGuide` checks each line against its page, drops what is not printed there, and places the rest in the right step as "On this car". `isAgainst` keeps an instruction to take something apart out of a step that puts it together. It adds a torque of the manual that the model left out.
5. For a job outside the library, three or more instructions of the manual replace the general steps between the preparation and the end, in the manual's order.

`Need` lists the values each procedure cannot do without. A value that no page gives gets a row that says so, and a warning above the first step.

Pages are chosen with care, because one wrong page makes a wrong instruction:

- `JobPages` leaves out contents pages and the sections of a page about another job.
- `YearRange` recognises pages for other years than the car's. They count less, and the card and the prompt say so.

### Schematics

- **Principle drawings:** `assets/schematics/drawings.txt` holds 38 drawings as simple shapes, and one file for each language holds their legends. `Schematics.places` says at which step of which procedure each one stands. `SchematicDrawer` draws them on the screen and in the PDF.
- **Drawings of the manual:** `StepFigures` puts the cut-outs of a page beside the step that cites it, and draws a ring around the letters that the step names.

`SchematicTest` checks that each drawing has a place and a complete legend in every language.

`JobGuideTest` checks that every language has every procedure with every step and number.

## Generated notes

A conversation that ends with a job card, and every DIY note, prints that card. For other conversations:

1. `NoteWriter` gives the model the conversation, shortened to fit, and the names of the car's services. It asks for a title and fixed sections.
2. `NoteText` reads the reply. It also lists the figures that are not in the conversation, because small models invent values. The note prints them as figures to check.
3. `ManualValues` reads the torques and other values from the text of the cited pages. They go into the note without passing through the model. It also finds the manual's name for each torque in a step.
4. `PageFigures` cuts the drawings out of the cited pages. `FigureFinder` looks for areas that hold lines and little text.
5. `StepAction` picks the symbol of a step from its verb, in five languages.
6. `SketchDrawer` draws the same sketches as in the conversation.
7. `NotePdf` prints the card with Android's own PDF classes. It tries smaller letters first, then leaves out the drawings, and then the last steps, so the result never exceeds six pages. Two are the aim, and only a job with many steps or drawings gets more.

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
- **Trainings** are a limit like the others, but each one is used up. `Store.useTraining` counts it when something was learned.
- **Website scans** are used up. The number left is only kept on the phone, so a reinstall loses bought scans and gives the free one again.
- **Signature:** `PurchaseSignature` checks each purchase with the app's licence key. Without a key in the build, nothing is checked. There is no server, so a modified phone can still unlock limits.
- **Debug builds** set `BuildConfig.PREMIUM_TEST_USER` and unlock everything.

A garage that is over a limit keeps all its cars and documents. Only adding more is blocked. [GOOGLE_PLAY.md](GOOGLE_PLAY.md) explains the setup in Play Console.

## Possible next steps

- Export and import of the garage, as there is no backup.
- A button to report an answer, which Google Play requires for AI apps.
- Search by meaning with an on-device embedding model, for questions worded differently from the manual.
- Models compiled for the NPU of common phones, offered only to those phones.
