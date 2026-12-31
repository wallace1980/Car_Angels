# Car Angels

An Android app for owners of rare and collector cars who maintain and repair them themselves. Each car has its own stamp, its own reference documents and its own maintenance assistant. The assistant is an LLM that runs on the phone.

- **Install it:** `deliverables/CarAngels-1.0.0-arm64.apk`, for phones with Android 12 or newer
- **Tests, competitors and prices:** [ANALYSIS_REPORT.md](ANALYSIS_REPORT.md)
- **Sell it on Google Play:** [docs/GOOGLE_PLAY.md](docs/GOOGLE_PLAY.md)
- **How the code works:** [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## What works today

- **Garage dashboard:** one stamp per car, with a real photo of the model or the owner's own picture, and the flag of the car's home country.
- **Light or dark:** pastel colours in both. Switch with the sun or moon button in the garage, or let the app follow the phone.
- **Five languages:** English, French, Spanish, Italian and German, for the menus, the assistant's answers and the notes.
- **Separate space per car:** documents, conversations, notes and service history belong to one car and are deleted with it.
- **Documents:** import PDFs, pictures and videos. The app reads pages with several columns and tables, and uses text recognition on scanned pages and pictures. A bar at the top shows how many documents are read and ready for the assistant.
- **Refresh for a new model:** one button lets the model in use go through every document of a car and note what each one is good for.
- **Extra training:** a model goes through mechanics subjects for two minutes, with your documents and repair pages on the web. Each training adds to the last.
- **It learns from you:** the assistant remembers what you say about your car, what you ask, and which pages helped. You can read and delete all of it.
- **Videos and photos:** a model that can see and hear, such as Gemma 4, watches the videos and writes down what each moment shows and what is said. The assistant then uses them like pages of a manual.
- **Assistant:** a question about a job gets a job card in the detail of a garage: safety, tools, parts, values, every step and the final checks. The steps come with the app, and the assistant adds what the car's own manual says, with the page. The card also names each value the job needs that no source gives, and what garages have already done there. Ask about "step 5" to have it explained in single movements. A question about one value gets a short answer.
- **Schematics:** 38 drawings of how parts work, such as a disc brake cut open, stand at the step they belong to, with a numbered legend. Drawings of the car's own manual appear at the step that cites their page, with a ring around the letters the step names.
- **Drawings of values:** the app draws torques, tyre pressures, fluids and the order of the wheel nuts from the values in an answer. Web answers can show diagrams from the pages found.
- **Protection:** values that are in no source get the mark ⚠, and an answer that goes in circles is stopped.
- **Voice:** ask a question with the microphone. A loudspeaker under each answer reads it aloud, or let the phone read every answer.
- **Conversations:** each question can start a new conversation or continue a stored one.
- **Web search:** a switch in each conversation lets the assistant read a few web pages too. The answer links to them, and the car's own documents take priority. Buttons repeat the search on Qwant or Google in the browser.
- **Websites:** add the address of a site with manuals. The app lists up to 20 PDFs, videos and pictures it found there, and the owner imports all of them or a selection.
- **Generated notes:** the second page of the **Documents** tab. It turns a conversation into a printable job card, with steps to tick off, tables, torques and drawings from the car's manuals.
- **Service:** the services the car needs, found in the documents and completed from the web, then checked by the owner. Oil, filters, spark plugs, fluids and belts always come first. When no document names them, the app suggests the usual interval. It shows what is due, the distance driven, and the history.
- **Out services:** work done by a garage. Scan the bill or describe the work, and the app makes a stamp with the date, the odometer, the garage and each thing that was replaced, repaired, serviced, checked or advised.
- **Car state:** a drawing of the car with ten sections, from the engine to the interior, each with its state and the reasons for it. The owner can add, change and remove points.
- **DIY notes:** tap a service to open its job card, or to have it written. One button writes all missing ones.
- **Service timetable:** one row for each job and one column for each stop, by distance or by date.
- **Car details:** lists to choose from, with 77 makes and about 500 collector models, and suggestions for most other fields. The app can also look up the technical details in the documents and on the web, and the owner ticks what is right.
- **Official inspection:** the rule in the car's home country, the next date, and the faults found at each inspection.
- **Kilometres or miles:** set by the car's home country, and can be changed.
- **ID card:** a trading card with the car's specifications for ordering parts, shared as a picture and text. Chassis, engine and gearbox numbers are hidden unless the owner shows them.
- **Models:** ten free models for phones, including Ministral from Mistral AI. **Settings > Models** suggests the best one for your phone, and **More models and options** shows the others.
- **Automatic power:** the app chooses the NPU, the graphics chip or the processor by itself. There is nothing to set.
- **Model updates:** one button updates all models. A reminder appears when the model in use has a newer version.
- **Store:** larger limits, paid once through Google Play. The document limit is for each car. Conversations and trainings count for all cars and models together. Scans are used up, and "+" adds to those left.

| | Free | Option 1 | Option 2 |
| --- | --- | --- | --- |
| Cars in the garage | 2 | 10 for €9.99 | Unlimited for €19.99 |
| Reference documents for each car | 70 | 150 for €4.99 | 500 for €8.99 |
| Stored conversations | 5 | 10 for €1.99 | 20 for €3.49 |
| Trainings of a model | 2 | 5 for €2.99 | Unlimited for €5.99 |
| Website scans | 1 | +1 for €0.99 | +5 for €3.99 |

Owners who already have option 1 pay only the difference for option 2. The [report](ANALYSIS_REPORT.md#prices) explains the prices.

## How the main features work

### Language

The app asks for the language at the first start. Change it later in **Settings > App**. On Android 13 and newer it is also in the phone's own settings for the app.

The owner's documents are not translated. The assistant reads them as they are and answers in the chosen language, so a French owner can use an English workshop manual.

To add a language, for example Dutch:

```text
LanguageSetting.kt               # 1. Add DUTCH("nl", "Nederlands", "Dutch") to AppLanguage
res/values-nl/strings.xml        # 2. Copy res/values/strings.xml here and translate it.
                                 #    Keep %1$s and %d: the app puts names and numbers there
app/build.gradle.kts             # 3. Add "nl" to localeFilters, or the build leaves the texts out
PageSearch.kt, CarJob.kt         # 4. Add the workshop words, so a Dutch question finds an English page
Procedures.kt, Repairs.kt        #    and the right job card
assets/procedures/nl.txt         # 5. Copy one of the files here and translate it. It holds the steps of all job cards
```

### Assistant

```text
A job                            # A job card: safety, tools, parts, values, steps and checks
A step of that card              # The same step again, in single movements
A fault                          # A table of causes with a test for each, then the first test
A value                          # One to three sentences
```

The app has complete procedures for 33 jobs, from the oil change to the head gasket, in all five languages. The assistant looks for the same job in the car's documents and adds their instructions to the right step as "On this car", with the page. So a small model cannot leave out a step.

For any other job, the steps of the car's manual appear in their own order, between "make it safe" and the last check. When no manual describes the job, the card shows how a garage works on any part, and says that it does.

Before the first step, a card tells the owner what matters for this car:

```text
Missing values                   # Such as "Caliper bolts: torque". Look them up before you start
Another version                  # The page found is for other years than this car
Done before                      # What a garage did there, with the date and the odometer
```

Principle drawings show how a part works in general and are not to scale. The part of the car can look different, and the card says so.

Three things protect the owner from the mistakes of small models:

- **Values:** the app compares each torque, clearance, pressure and other value with the documents, the car's details and the web pages used. One that is in none of them gets the mark ⚠ and never appears in a drawing or a note.
- **Circles:** some models repeat themselves without end. The app stops them, keeps the useful part and limits the length.
- **Empty answers:** when a model stops after a word, the app asks it once more.

### Refresh and extra training

A phone cannot change the file of a model: the software for running models on Android has no training. So the app keeps what a model learns beside it and uses that in its answers. Nothing of it reaches another car.

```text
Refresh                          # Documents tab. The model notes in one sentence what each document is good for
                                 # A model that can see also looks at the photos and videos again
Extra training                   # Settings > Models. Two minutes at most, with a bar and a stop button
  1. Your documents              # Which pages really explain this job? They come first in later answers
  2. The web                     # Advice from a repair page, with its address. Never a torque or another value
Your conversations               # What you say about the car, word for word, and the pages that helped you
```

A training goes through 59 subjects, such as brakes, gearbox, traction and electrical faults. It starts with those you asked about and your documents did not explain. The next training goes on where the last one stopped. One that learned nothing does not count towards your trainings.

**Settings > Models > See what it has learned** lists everything, with the web page it comes from. Delete a line, or forget everything. Each model has its own trainings and notes on documents. What you say yourself counts for all models.

### Power

When a model starts, the app looks at the model file, the chip, the memory and the temperature:

```text
NPU                              # Only for models compiled for this exact chip. Uses the least energy
Graphics chip                    # First choice for all other models, because it reads manual pages fastest
Processor                        # When there is no usable graphics chip, or when it proved faster here
```

The app measures every longer answer and starts the model on the faster part next time. A hot phone, or one in power saving mode, uses half the processor cores. Phones with 12 GB of memory get longer excerpts from the documents. **Settings > App > Details of this phone** shows what was chosen and why.

### Out services

In **Out services**, tap **Add work by a garage**:

```text
1. Scan, Photo or File           # The pages of the bill. Or only describe the work in your own words
2. Read and analyse              # The app reads the date, odometer, garage, total and each line of work
3. Check                         # Compare each line with the bill. Tap one to correct it
4. This also settles             # Services of the timetable and open faults that this work has done. Untick what is wrong
5. Make the stamp                # Now it counts for the timetable, the state of the car and the assistant
```

The date, the odometer and the total are only taken as printed, never from the model. Without a model, the app reads the bill with its own rules. What the garage only advised stays open until the owner marks it as done.

### Car state

Fixed rules decide about every colour, never the model:

```text
Urgent                           # Dangerous faults of the inspection, an overdue timing belt
To do                            # Overdue services, major faults, advice about brakes, steering, suspension or tyres
Watch                            # Services due soon, minor faults, other advice
In order                         # Services on time. Work of a garage in the last 4 years, checks in the last 2
Not known                        # Nobody has noted anything, or a service was never logged
```

A section is as good as its worst point. Tap a point to change or remove it, or add what you see yourself. A correction ends when the situation behind it changes, for example with the next inspection.

**Write the summary** puts all points into one text. The app writes the state, the order and the reasons. The model only explains why each of the first five points matters, one at a time. The smallest models are not asked, because their explanations were often wrong.

### Service timetable

In **Service > Services**, tap **Find the services**. The app first reads the service charts and lists in the car's documents. With **Complete with the web** on, it also looks for services on web pages about this car. It then shows what it found, with the source of each interval:

```text
From your documents              # Ticked in advance. Check them against the page
From the web                     # Not ticked in advance. The page can be about another version of the car
Usual practice                   # Essential services that no source names, with the interval workshops use for cars of this age
```

The timetable shows the services the owner added. Red means overdue. An empty frame means that the job was never logged, so check it at the next stop. Tap a job to open its DIY note. The cards below the timetable log a job, and the menu of a card changes its interval.

### Voice

In a car's **Assistant** tab:

```text
Microphone, in the question field   # Speak. The words appear as you talk, and the question is sent when you stop
Speaker, under an answer            # Reads that answer only
Stop reading                        # Appears while the phone reads
```

To hear every new answer while it is being written, turn on **Settings > App > Read answers aloud**.

The app uses the voices and the speech recognition of the phone, in the language of the app. It reads only with voices that work offline. If the phone has none for that language, the app says so and offers a button to the phone's voice settings.

When the phone cannot recognise speech by itself, the app asks before it uses the phone's ordinary speech service, which may send the recording to its provider, such as Google.

### Model updates

Once a day, the app asks Hugging Face for the newest version of each model. When the model in use has a newer one, a card appears in the garage and in the assistant. A phone notification appears too, if the owner allows it. **Settings > Models > More models and options > Remind me of new versions** turns the reminder and the daily check off.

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

1. In **Documents**, tap **Add documents > Add website** and enter its address.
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

In a conversation with at least one answer, tap **Make a PDF note**. The assistant writes the note, and the app puts it in **Documents > Generated notes**, where it can be opened, shared, renamed or deleted.

```text
Goal                             # One sentence
Parts, tools                     # A table, and a list to tick off
Drawings of values               # Torque bars, wheel nut order, tyre pressures and fluids
Torques and settings             # Copied from the cited pages without the AI, in the manual's own words
Safety                           # Printed before the steps
Steps                            # One action each, with a symbol and a box to tick
Drawings                         # Cut out of the cited pages and placed beside the steps
Figures to check                 # Values that the conversation does not contain
Sources                          # The pages and websites used
```

A torque in a step is followed by the name the manual gives it. When the two do not match, the assistant mixed up two bolts, and the manual is right.

A note has one or two pages, and up to six for a job card with many steps and drawings. If it is too long, the letters get smaller first, then the drawings go, and then the last steps. The note says so when something was left out.

## Limits to know about

- **Training does not make a small model a large one.** It finds better pages and has advice at hand, but it still writes and reasons as before. Advice from the web can be wrong, so its source stands below the answer.
- **Trainings are counted on the phone.** Removing the app deletes what was learned and gives the two free trainings again.
- **Purchases are not tested yet.** The code is complete, but the products must first exist in the developer's Play Console account. Until then, the buy buttons say that Google Play cannot sell. Debug builds unlock everything.
- **Bought website scans stay on the phone.** They are lost when the app is removed. The other options come back with **Restore my purchases**.
- **There is no backup.** When the phone is lost, so is the garage.
- **Videos need a model that sees and hears**, which are Gemma 4 E2B and E4B. Until such a model has watched a video, it is only found by its title. Up to 60 moments of a video are read, in the background, so a long one takes time.
- **The mark ⚠ only means "not found".** A value without it is printed in a source, but can still belong to another part.
- **The built-in procedures and schematics have not been checked by a mechanic.** Compare each step with the car and its manual.
- **The state of the car is only as good as its records.** The app cannot see the car, and "in order" means that a record says so.
- **Bills must be checked.** Handwriting and unusual layouts can be misread. The scanner needs Google Play services, and the first scan needs the internet once.
- **Small models follow a page too closely.** When a page describes two jobs, steps of the second one can appear in the answer.
- **Search matches words**, with common workshop synonyms in the five languages. A question worded very differently from the manual can miss the right page.
- **Found services need checking.** The app only accepts an interval that is printed on the page, but it can miss a job in an unusual chart, and a web page can be about another version of the car.
- **Inspection rules cover 12 countries** and were noted in December 2026. Some rest on secondary sources, and the screen links to each one. For other countries, and for US states, the owner enters the date on the certificate.
- **A website scan needs the app to stay open.** It reads up to 80 pages of the site and follows its `robots.txt`. A scan that finds nothing is not counted.
- **Answers and notes can be wrong.** Always check torque values and safety steps on the page shown.
- **Looked-up car details need checking.** They come from texts about the model, not about this one car.
- **The automatic choice has not met every chip.** The graphics chip and the NPU could not be tested on the virtual phone.
- **A note can mix languages** when the app's language was changed after the conversation. Small models leave some words untranslated.
- **New model versions are not tested by us.** The app checks that the file is genuine and that it starts, not that its answers are as good.
- **The microphone has only been tested with a simulated voice**, not with a person speaking or in a noisy garage. Reading aloud was tested on the virtual phone.
- **The translations have not been reviewed by native speakers.**
- **Android 12 is not tested.** It uses separate code for the language choice, because Android only handles this itself from version 13.

## What leaves the phone

Documents, photos, bills, the state of the car, conversations, notes and what the assistant has learned stay on the phone. The app goes online for these things only:

- Finding car photos on Wikimedia Commons, which receives the make, model and year.
- Downloading models from Hugging Face, and asking it once a day for new versions. It receives the names of the models in the app's list, and nothing about the cars.
- Speaking a question, only on phones that cannot recognise speech by themselves, and only after the owner agrees. The phone's speech service may then send the recording to its provider.
- Web search, when the owner turns it on in a conversation. DuckDuckGo receives the make, model, year and the question. The app then opens the pages found and loads pictures from them.
- An extra training, when the owner starts one. DuckDuckGo receives the name of a mechanics subject, in every second round with the make, model and year of a car. It never receives questions, documents or what the owner said.
- Opening the same search on Qwant or Google, when the owner taps the button. The browser then sends it.
- Prices and purchases, which the Google Play app on the phone handles.
- Looking for services or car details on the web, when the owner asks. The search contains the make, model and year, and never the chassis, engine or gearbox number.
- Scanning a website the owner added and importing the chosen files, when they ask.

Old car sites often have no https, so the app may read public pages without it. Hugging Face, Wikimedia and DuckDuckGo always use https.

Google's text recognition and document scanner, both part of ML Kit, can also send usage statistics to Google. They process the pictures on the phone. Google Play services downloads the scanner before its first use.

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
deliverables/CarAngels-1.0.0-arm64.apk   # Install directly on a phone. Everyone starts with the free limits
deliverables/CarAngels-1.0.0.aab         # Upload to Google Play. It cannot be installed directly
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

The Fold 3 has a Snapdragon 888. The NPU libraries in the app need Snapdragon 8 Gen 2 or newer, so the app uses its GPU, or its CPU when that is faster or the GPU does not work.

## Models

All come from the [LiteRT Community](https://huggingface.co/litert-community) and need no account. Phi-4 mini has the MIT licence, all others Apache 2.0. Each download is checked against its SHA-256.

| Model | From | Storage | Memory, up to about | Phone |
| --- | --- | --- | --- | --- |
| Gemma 4 E4B, sees and hears | Google | 3.5 GB | 3.3 GB | 8 GB |
| **Gemma 4 E2B** (recommended), sees and hears | Google | 2.5 GB | 1.7 GB | 6 GB |
| Ministral 3 3B | Mistral AI | 2.3 GB | 3.7 GB | 8 GB |
| Phi-4 mini | Microsoft | 3.9 GB | 5.3 GB | 12 GB |
| Granite 4.2 3B | IBM | 2.2 GB | 3.7 GB | 8 GB |
| SmolLM3 3B | Hugging Face | 3.1 GB | 4.4 GB | 8 GB |
| Qwen 3.5 2B | Alibaba | 2.1 GB | 4.2 GB | 8 GB |
| Qwen 3 1.7B | Alibaba | 1.0 GB | 2.5 GB | 6 GB |
| Qwen 2.5 1.5B | Alibaba | 1.6 GB | 2.2 GB | 6 GB |
| Qwen 3 0.6B | Alibaba | 0.6 GB | 2.9 GB | 6 GB |

Gemma 4 E2B, Ministral 3 3B and Qwen 3 0.6B have been run in this app, on the virtual phone. The others have not. The memory figures are the publishers'. The last column is the smallest phone the app suggests a model for.

You can also import another `.litertlm` file, such as one compiled for the Galaxy S25's NPU.
