# Architecture

One Gradle module, `app`, in three packages under `com.carangels.app`:

| Package | Contents |
| --- | --- |
| `data` | Room database, files on disk, `GarageRepository` |
| `ai` | Hardware probe, accelerator choice, model files, LLM engine, per-car prompt |
| `ui` | Compose screens: `garage`, `car`, `engine` |

`AppContainer` in `CarAngelsApp.kt` creates the shared objects. There is no dependency injection framework.

## One space per car

```
files/garage/<carId>/photo-...        the stamp's photo
files/garage/<carId>/documents/...    PDFs, pictures, videos
files/models/*.litertlm               shared by all cars
garage.db                             cars, documents, messages
```

- Documents and messages have a foreign key to their car, and deleting a car deletes them.
- Every query for documents or messages takes a car id.
- The LLM gets a new conversation whenever the car changes, built only from that car's data. The chassis number is never included.
- `CarIsolationTest` checks the separation on a device.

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

## Next: reading the documents

1. Extract text from each PDF, with OCR for scanned manuals, and store it by car and page.
2. Build a search index per car using an on-device embedding model.
3. Give the assistant the best-matching passages with each question, and show the page they came from.
4. Send pictures to a model that accepts images, through LiteRT-LM's `visionBackend`.
