# Car Angels

An Android app for owners of rare and collector cars who maintain and repair them themselves. Each car has its own stamp, its own reference documents and its own maintenance assistant. The assistant is an LLM that runs entirely on the phone.

## What works today

- **Garage dashboard:** one stamp per car, with photo, name, make, model, year and description.
- **Separate space per car:** documents, files and conversation belong to one car and are deleted with it.
- **Documents:** import PDFs, pictures and videos. They are copied to the phone and open in the phone's own viewer.
- **AI engine:** import a `.litertlm` model and run it on the NPU, GPU or CPU.
- **Assistant:** knows the car's details and its document titles.
- **Private:** the app has no internet permission and is excluded from cloud backup.

Not built yet: the assistant cannot read inside PDFs, pictures or videos. That is the next step, described in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Run it on Windows

You need Android Studio (for its SDK and JDK) and the API 36 "Google Play Intel x86_64" system image.

In Antigravity or VS Code, open this folder and press **Ctrl+Shift+B**. This creates and starts a Galaxy S25 emulator, builds the app, installs it and opens it. Other actions are under **Terminal > Run Task**.

The same from a terminal:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\run.ps1
```

| Script | Purpose |
| --- | --- |
| `run.ps1` | Start the emulator, build, install and open the app |
| `gradle.ps1 :app:testDebugUnitTest` | Unit tests |
| `device-tests.ps1` | Tests on the emulator. **Removes the app and its data from the emulator** |
| `push-model.ps1 <file>` | Copy a model into the app on the emulator |
| `logs.ps1` | Live app log |

The emulator matches the S25's screen (1080 x 2340, 480 dpi) and Android 16. It is not One UI, and it has no Snapdragon GPU or NPU, so models run on its CPU. Speed can only be judged on a real phone.

## Choosing a model

Download a model from the [LiteRT Community](https://huggingface.co/litert-community), copy it to the phone, then use **AI engine > Import a model**.

| Model | Runs on | Notes |
| --- | --- | --- |
| [Qwen3-0.6B](https://huggingface.co/litert-community/Qwen3-0.6B) | GPU, CPU | 0.6 GB. Good for testing the app. Its repair advice is not reliable |
| [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) | GPU, CPU | Larger and more capable. Not tested in this app yet |
| [Gemma3-1B for SM8750](https://huggingface.co/litert-community/Gemma3-1B-IT) | NPU of the S25 | Pick the `sm8750` file. Requires accepting Google's licence. Not tested in this app yet |
