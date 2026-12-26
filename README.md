# Car Angels

An Android app for owners of rare and collector cars who maintain and repair them themselves. Each car has its own stamp, its own reference documents and its own maintenance assistant. The assistant is an LLM that runs on the phone.

- **Install it:** `deliverables/CarAngels-0.6.0-arm64.apk`, for phones with Android 12 or newer
- **Tests, competitors and prices:** [ANALYSIS_REPORT.md](ANALYSIS_REPORT.md)
- **Sell it on Google Play:** [docs/GOOGLE_PLAY.md](docs/GOOGLE_PLAY.md)
- **How the code works:** [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## What works today

- **Garage dashboard:** one stamp per car, with a real photo of the model or the owner's own picture, and the flag of the car's home country.
- **Light or dark:** pastel colours in both. Switch with the sun or moon button in the garage, or let the app follow the phone.
- **Five languages:** English, French, Spanish, Italian and German, for the menus, the assistant's answers and the notes.
- **Separate space per car:** documents, conversations, notes and service history belong to one car and are deleted with it.
- **Documents:** import PDFs, pictures and videos. The app reads PDF text, and uses text recognition on scanned pages and pictures.
- **Assistant:** answers from the pages of the car's own documents, cites them, and shows the pages with their drawings under the answer. Tap a page to zoom.
- **Voice:** ask a question with the microphone, and let the phone read the answers aloud.
- **Conversations:** each question can start a new conversation or continue a stored one.
- **Web search:** a switch in each conversation lets the assistant read a few web pages too. The answer links to them, and the car's own documents take priority. Buttons repeat the search on Qwant or Google in the browser.
- **Websites:** add the address of a site with manuals. The app lists up to 20 PDFs, videos and pictures it found there, and the owner imports all of them or a selection.
- **Generated notes:** turns a conversation into a job card of one or two pages, with steps to tick off, tables, torques and drawings from the car's manuals.
- **Service:** the services the car needs, found by the assistant in the documents or on the web and checked by the owner. It shows what is due, the distance driven, and the history.
- **Official inspection:** the rule in the car's home country, the next date, and the faults found at each inspection.
- **Kilometres or miles:** set by the car's home country, and can be changed.
- **ID card:** a trading card with the car's specifications for ordering parts, shared as a picture and text. Chassis, engine and gearbox numbers are hidden unless the owner shows them.
- **Models:** a list of free models for phones, with their size. Download, load, import or delete them in **Settings > Models**.
- **Model updates:** one button updates all models. A reminder appears when the model in use has a newer version.
- **Store:** larger limits, paid once through Google Play. Limits count all cars together. Scans are used up, and "+" adds to those left.

| | Free | Option 1 | Option 2 |
| --- | --- | --- | --- |
| Cars in the garage | 2 | 10 for €9.99 | Unlimited for €19.99 |
| Reference documents | 50 | 100 for €4.99 | 200 for €8.99 |
| Stored conversations | 5 | 10 for €1.99 | 20 for €3.49 |
| Website scans | 1 | +1 for €0.99 | +5 for €3.99 |

Owners who already have option 1 pay only the difference for option 2. The [report](ANALYSIS_REPORT.md#prices) explains the prices.

## How the main features work

### Language

The app asks for the language at the first start. Change it later in **Settings > Language**. On Android 13 and newer it is also in the phone's own settings for the app.

The owner's documents are not translated. The assistant reads them as they are and answers in the chosen language, so a French owner can use an English workshop manual.

To add a language, for example Dutch:

```text
LanguageSetting.kt               # 1. Add DUTCH("nl", "Nederlands", "Dutch") to AppLanguage
res/values-nl/strings.xml        # 2. Copy res/values/strings.xml here and translate it.
                                 #    Keep %1$s and %d: the app puts names and numbers there
app/build.gradle.kts             # 3. Add "nl" to localeFilters, or the build leaves the texts out
PageSearch.kt                    # 4. Add the workshop words, so a Dutch question finds an English page
```

### Voice

In a car's **Assistant** tab:

```text
Microphone, in the question field   # Speak. The words appear as you talk, and the question is sent when you stop
Speaker, above the conversation     # On: every new answer is read aloud while it is being written
Speaker, under an answer            # Reads that answer only
Stop reading                        # Appears while the phone reads
```

The app uses the voices and the speech recognition of the phone, in the language of the app. It reads only with voices that work offline. If the phone has none for that language, the app says so and offers a button to the phone's voice settings.

When the phone cannot recognise speech by itself, the app asks before it uses the phone's ordinary speech service, which may send the recording to its provider, such as Google.

### Model updates

Once a day, the app asks Hugging Face for the newest version of each model. When the model in use has a newer one, a card appears in the garage and in the assistant. A phone notification appears too, if the owner allows it. **Settings > Models > Remind me of new versions** turns the reminder and the daily check off.

**Update all models** first shows how much it will download. Then:

```text
1. Download                      # The old version keeps working in the meantime
2. Check                         # The SHA-256 must match the one Hugging Face publishes
3. Replace                       # The old file is kept until the new version has started once
4. Start                         # If the new version fails, the app goes back to the old one and says so
```

During an update, the phone needs free space for the old and the new file together.

### Web search

The app uses only search engines that are free, need no account and allow programs:

```text
DuckDuckGo                       # Asked first
DuckDuckGo Lite                  # Asked when the first one is busy or finds nothing
Qwant and Google                 # Only open in the browser, when the owner taps their button
```

Google cannot be read by the app itself. Its [search service for programs](https://developers.google.com/custom-search/v1/overview?hl=en) is closed to new customers and ends on 1 January 2027, and the [robots.txt of google.com](https://www.google.com/robots.txt) does not allow programs on its result pages. Qwant is free for people, but its [robots.txt](https://www.qwant.com/robots.txt) does not allow programs to search either. The assistant therefore does not see what these two find.

### Website scan

1. In **Documents**, tap **Add website** and enter its address.
2. Tap the scan button. The app reads up to 80 pages of that site.
3. Tick files in the list, or import all of them. Imported files count towards the document limit.

```text
Up to 20 files                   # The most technical first, and those that name this car
At least 5 places for media      # When the site has enough videos and pictures, PDFs do not fill the list
200 MB per file                  # Larger files are not listed
YouTube and Vimeo                # Cannot be imported. The app says that the site has such videos
```

The list is kept with the website, so more files can be imported later. Scanning again uses another scan.

### Generated notes

In a conversation with at least one answer, tap **Make a PDF note**. The assistant writes the note, and the app puts it in the car's **Generated notes** tab, where it can be opened, shared, renamed or deleted.

```text
Goal                             # One sentence
Parts, tools                     # A table, and a list to tick off
Torques and settings             # Copied from the cited pages without the AI, in the manual's own words
Safety                           # Printed before the steps
Steps                            # One action each, with a symbol and a box to tick
Drawings                         # Cut out of the cited pages and placed beside the steps
Figures to check                 # Values that the conversation does not contain
Sources                          # The pages and websites used
```

A torque in a step is followed by the name the manual gives it. When the two do not match, the assistant mixed up two bolts, and the manual is right.

A note never has more than two pages. If it is too long, the letters get smaller first, then the drawings go, and then the last steps. The note says so when something was left out.

## Limits to know about

- **Purchases are not tested yet.** The code is complete, but the products must first exist in the developer's Play Console account. Until then, the buy buttons say that Google Play cannot sell. Debug builds unlock everything.
- **Bought website scans stay on the phone.** They are lost when the app is removed. The other options come back with **Restore my purchases**.
- **There is no backup.** When the phone is lost, so is the garage.
- **Videos are found by title only.** The assistant does not watch them.
- **Search matches words**, with common workshop synonyms in the five languages. A question worded very differently from the manual can miss the right page.
- **Found services need checking.** The app only accepts an interval that is printed on the page, but a web page can be about another version of the car. Web results are therefore not ticked in advance.
- **Inspection rules cover 12 countries** and were noted in December 2026. Some rest on secondary sources, and the screen links to each one. For other countries, and for US states, the owner enters the date on the certificate.
- **A website scan needs the app to stay open.** It reads up to 80 pages of the site and follows its `robots.txt`. A scan that finds nothing is not counted.
- **Answers and notes can be wrong.** Always check torque values and safety steps on the page shown.
- **Scans added before version 0.5.0 keep their old text.** Add them again, so that torque tables are read row by row.
- **A note can mix languages** when the app's language was changed after the conversation. Small models leave some words untranslated.
- **New model versions are not tested by us.** The app checks that the file is genuine and that it starts, not that its answers are as good.
- **The microphone has only been tested with a simulated voice**, not with a person speaking or in a noisy garage. Reading aloud was tested on the virtual phone.
- **The translations have not been reviewed by native speakers.**
- **Android 12 is not tested.** It uses separate code for the language choice, because Android only handles this itself from version 13.

## What leaves the phone

Documents, photos, conversations and notes stay on the phone. The app goes online for these things only:

- Finding car photos on Wikimedia Commons, which receives the make, model and year.
- Downloading models from Hugging Face, and asking it once a day for new versions. It receives the names of the models in the app's list, and nothing about the cars.
- Speaking a question, only on phones that cannot recognise speech by themselves, and only after the owner agrees. The phone's speech service may then send the recording to its provider.
- Web search, when the owner turns it on in a conversation. DuckDuckGo receives the make, model, year and the question. The app then opens the pages found.
- Opening the same search on Qwant or Google, when the owner taps the button. The browser then sends it.
- Prices and purchases, which the Google Play app on the phone handles.
- Looking for services on the web, when the owner asks. The search contains the make, model and year.
- Scanning a website the owner added and importing the chosen files, when they ask.

Old car sites often have no https, so the app may read public pages without it. Hugging Face, Wikimedia and DuckDuckGo always use https.

Google's text recognition library, ML Kit, can also send usage statistics to Google. It processes the pictures on the phone.

## Run it on Windows

You need Android Studio (for its SDK and JDK) and the API 36 "Google Play Intel x86_64" system image.

In Antigravity or VS Code, open this folder and press **Ctrl+Shift+B**, then choose the virtual phone or the USB phone. Other actions are under **Terminal > Run Task**.

The same from a terminal:

```powershell
# Build the app, start the virtual phone if needed, install and open it
powershell -ExecutionPolicy Bypass -File scripts\run.ps1 -Target Virtual

# The same on a phone connected by USB
powershell -ExecutionPolicy Bypass -File scripts\run.ps1 -Target Usb

# Show the app in French without changing the phone's language (Android 13 and newer)
adb shell cmd locale set-app-locales com.carangels.app --locales fr
```

| Script | Purpose |
| --- | --- |
| `run.ps1 -Target Virtual` or `Usb` | Build, install and open the app on the chosen phone |
| `check-phone.ps1` | Check that a USB phone is connected and ready |
| `gradle.ps1 :app:testDebugUnitTest` | Unit tests |
| `release.ps1` | Build the signed APK and AAB into `deliverables`. Needs the [upload key](docs/GOOGLE_PLAY.md#the-upload-key) |
| `device-tests.ps1` | Tests on the virtual phone. **Removes the app and its data from it** |
| `push-model.ps1 <file> -Target Virtual` or `Usb` | Copy a model file from the PC into the app |
| `logs.ps1 -Target Virtual` or `Usb` | Live app log |

### Files to deliver

```text
deliverables/CarAngels-0.6.0-arm64.apk   # Install directly on a phone. Everyone starts with the free limits
deliverables/CarAngels-0.6.0.aab         # Upload to Google Play. It cannot be installed directly
deliverables/SHA256SUMS.txt              # Checksums of both
```

Android refuses to install the APK over a version from Android Studio or from Google Play, because these are signed with other keys. Removing that version first also deletes its garage.

### Virtual phone

It matches the Galaxy S25's screen (1080 x 2340, 480 dpi) and Android 16. It is not One UI, and it has no Snapdragon GPU or NPU, so models run on its CPU. Speed can only be judged on a real phone.

### Samsung phone on USB

Written for a Galaxy Z Fold 3, and usable with any recent Android phone.

1. Install the [Samsung USB driver](https://developer.samsung.com/android-usb-driver) on the PC.
2. On the phone, open **Settings > About phone > Software information** and tap **Build number** seven times.
3. In **Settings > Developer options**, turn on **USB debugging**.
4. Plug the phone in, unlock it and accept **Allow USB debugging**.
5. Run `check-phone.ps1`, or the task **Check the USB phone**.

If Samsung's **Auto Blocker** is on, it blocks USB debugging. It is under **Settings > Security and privacy**.

The Fold 3 has a Snapdragon 888. The NPU libraries in the app need Snapdragon 8 Gen 2 or newer, so this phone uses its GPU, or its CPU if the GPU does not work.

## Models

All come from the [LiteRT Community](https://huggingface.co/litert-community), use the Apache 2.0 licence and need no account. Each download is checked against its SHA-256.

| Model | Storage | Memory, up to about |
| --- | --- | --- |
| Gemma 4 E4B | 3.5 GB | 3.3 GB |
| **Gemma 4 E2B** (recommended) | 2.5 GB | 1.7 GB |
| Qwen 3.5 2B | 2.1 GB | 4.2 GB |
| Qwen 2.5 1.5B | 1.6 GB | 2.2 GB |
| Qwen 3 1.7B | 1.0 GB | 2.5 GB |
| Qwen 3 0.6B | 0.6 GB | 2.9 GB |

Gemma 4 E2B and Qwen 3 0.6B have been run in this app, on the virtual phone. The others have not. The memory figures are the publisher's.

You can also import another `.litertlm` file, such as one compiled for the Galaxy S25's NPU.
