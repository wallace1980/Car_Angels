# Architecture

One Gradle module, `app`, in three packages under `com.carangels.app`:

| Package | Contents |
| --- | --- |
| `data` | Room database, files on disk, document reading and search, car photos, store plan |
| `ai` | Hardware probe, accelerator choice, model catalog and downloads, LLM engine, per-car prompt |
| `ui` | Compose screens: `garage`, `car`, `card`, `settings` |

`AppContainer` in `CarAngelsApp.kt` creates the shared objects. There is no dependency injection framework.

## One space per car

```
files/garage/<carId>/photo-...        the stamp's photo
files/garage/<carId>/documents/...    PDFs, pictures, videos
garage.db                             cars, specs, documents, pages, messages
<external files>/models/*.litertlm    shared by all cars
```

- Specs, documents, pages and messages have a foreign key to their car, and deleting a car deletes them.
- Every query for documents, pages or messages takes a car id.
- The LLM gets a new conversation for every question, built only from that car's data. Chassis, engine and gearbox numbers are never included.
- `CarIsolationTest` and `DocumentReaderTest` check the separation on a device.

Models are shared because each one can weigh gigabytes. Only one is in memory at a time.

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

1. **Read:** `DocumentReader` goes through new documents one page at a time. It takes the text from the PDF, or runs ML Kit text recognition when a page has almost none. It resumes after the app is closed.
2. **Store:** each page is a row in `pages`, with a full-text index.
3. **Search:** `PageSearch` ranks the car's pages against the question. It gives rare words more weight and knows common English and French workshop synonyms.
4. **Prompt:** `CarPrompt` adds the best three pages as numbered excerpts, and asks the model to cite them.
5. **Show:** the pages used, plus up to two pages that mostly hold drawings, appear under the answer. `PagePictures` draws them from the original document, so the model never invents a schematic.

The model reads text only. It does not look at the drawings.

## Model downloads

Android's `DownloadManager` does the work, so a download continues when the app is closed and resumes after a network fault. The file is named `.partial` until its SHA-256 matches the one in `ModelCatalog`. Do not use the file's length as a sign that it is complete: `DownloadManager` reserves the full size at the start.

To add a model, add an entry to `ModelCatalog` with a fixed revision, its size and its SHA-256.

## Car photos

`CarPhotoFinder` asks Wikimedia Commons for photos. Its search is often overloaded, so the app then falls back to the Commons categories named after the car. The author and licence are stored with the photo and shown on the card.

## Store

`Store` holds the document plans. `BuildConfig.PREMIUM_TEST_USER` unlocks everything in debug builds. To sell the plans, create the products in Google Play Console, add the Play Billing library, and set the plan from the purchases Google Play returns.

## Possible next steps

- Search by meaning with an on-device embedding model, for questions worded differently from the manual.
- Send page pictures to a model that accepts images, through LiteRT-LM's `visionBackend`.
- Extract key frames and speech from videos.
