# Car Angels 1.0.0: analysis report

31 December 2026. With this version the assistant learns: from the documents of a car, from short trainings, and from its conversations. The app has fewer tabs and buttons. The report covers the state of the app, its competitors, and the business plan. The competition was looked at again for this version.

## Summary

- **The app is ready for a closed test, not yet for a public release.** All automatic tests pass and the signed release build works on virtual phones. Version 0.9.0 is installed on a real Galaxy Z Fold 3, but 1.0.0 has only run on virtual phones. Nobody has measured speed, heat and battery use on a phone. No real purchase has been made.
- **Its place in the market is clear.** Garage apps store records but do not explain repairs. AI repair services explain repairs but run online and are mostly subscriptions. We found no product that does both on the phone itself, from the owner's own manuals. Fixwright is close in technology and Patina Garage in its audience.
- **"Training" helps, but it is not what experts mean by the word.** A phone cannot change the file of a model. The app keeps what the model learned beside it and uses it in later answers. The app says so openly, and advertising should too.
- **One-time prices fit**, because the app has no running costs. The full set of limits costs €38.46 once, about as much as two months of the middle plan of Patina Garage.
- **Wrong values are now visible.** The app compares each value in an answer with its sources and marks what it cannot find. This lowers the largest risk but does not remove it.
- **The app now knows the history of the car.** Bills of garages, services, inspections and the owner's own points come together in one picture of the car. Fixed rules decide about it, not the model.
- **Schematics are drawn by us, not by the model.** 38 principle drawings stand at the steps of the job cards. They show how a part works, not the exact part of the car. That still comes from the owner's manual, whose drawings appear at the right step.
- **Instructions no longer depend on the model.** The app brings the procedures for 33 jobs, and the model only adds what the manual says. Even the smallest model gives a complete job card. **No mechanic has checked these procedures and drawings yet.** That should happen before a public release.
- **Income will be modest at first.** With 10,000 installs and a typical 2.1% of paying users, about €2,200 remains after tax and Google's fee.
- **Test on real phones first.** Speed, heat and battery use on a phone decide whether owners keep the app, and nobody has measured them.

## 1. Technical analysis

### How it is built

One Android app in Kotlin with Jetpack Compose: 146 source files and about 24,300 lines. There is no server.

| Part | Choice | Consequence |
| --- | --- | --- |
| Assistant | LiteRT-LM with ten free models of 0.6 to 3.9 GB, from six makers | Private and free to run. Answers are weaker than those of large online models |
| Job instructions | 33 procedures and two general ones in the app, in five languages. The model adds the details of the car's manual | Complete with every model. Each procedure has to be right, because the app itself now says it |
| Schematics | 38 principle drawings with legends in five languages, and cut-outs from the car's manual at the step that cites them | The same quality with every model. A principle drawing can differ from the real part, and says so |
| Bills of garages | Text recognition and fixed rules. The model only sorts lines that are on the bill | Works without a model. The owner checks each line before it counts |
| State of the car | Fixed rules over services, inspection, garage work and the owner's points | Every colour has a reason that can be looked up. It is only as good as the records |
| Learning | Notes on documents, on pages that explain a job, advice from the web without values, and the owner's own words, in the app's database | Adds up with use and can be read and deleted. It steers an answer and does not make the model more able |
| Processor | The app chooses NPU, graphics chip or CPU, measures the speed, and corrects itself | Nothing to set. The choice rests on rules that only a real phone can confirm |
| Documents | PDF text or text recognition, with columns and tables kept in order, in a full-text index | Works offline. A question worded very differently can miss a page |
| Videos | A model that sees and hears describes up to 60 moments of each video | The assistant can use them. Needs Gemma 4, and time in the background |
| Service intervals | Read from charts, lists and sentences by fixed rules, and only then by the model | Faster and more exact than the model alone. Unusual charts can be missed |
| Web search | DuckDuckGo, only when the owner turns it on | Free. Depends on a page that can change |
| Model updates | Daily check at Hugging Face. The old version stays until the new one has started once | Owners get improvements early. Nobody tests a new version in this app first |
| Voice | The phone's own speech recognition and voices | Nothing to download with the app. Quality depends on the phone |
| Payments | Google Play Billing 9.2.1 | [Accepted for updates until August 2028](https://developer.android.com/google/play/billing/deprecation-faq) |
| Android | Version 12 and newer, built for version 16 | Meets [Google's rule for new apps](https://developer.android.com/google/play/requirements/target-sdk) of August 2026 |

### What was tested

| Test | Result |
| --- | --- |
| Unit tests | 243 of 243 pass |
| Tests on the virtual phone: storage, separation of cars, learning, text recognition, notes, store, voice, state of the car | 40 of 40 pass. A simulated recogniser stands in for a person speaking |
| Update from 0.9.0 with a garage in it | Every table has the same number of rows as before |
| Extra training of Gemma 4 E2B with a connection | Ended by itself after 1 minute 58 seconds: 24 subjects, 24 web pages, 69 pieces of advice, 4 pages of documents. We read all 69: they fit their subjects, and some say little |
| Training stopped early, without a connection, and with none left | Keeps what was learned, uses the documents only, and leads to the store |
| Refresh of the 4 documents of a car | Ready within a few seconds. Three of four descriptions were right, and one document got none |
| The same question before and after the changes: "I fitted a new alternator in May. Why does the battery drain over night?" | Before: one sentence that the documents say nothing. After: likely causes and tests, with the source of the advice. One question is an example, not a measurement |
| A garage bill as a picture: date, odometer, garage, total and five lines of work | All read correctly. One letter was misread, which the app now corrects |
| Work described in the owner's words, in French | Work, date and odometer found, and the matching service offered |
| Document scanner and camera, with the simulated camera of the virtual phone | Both open, and the scanned page arrives in the app. The scanner has to be downloaded once |
| Stamps and points: make, correct, settle, remove and put back | Works. Deleting a stamp also deletes the services it had logged |
| Summary of the state with Gemma 4 E2B, in English and French | Right order and reasons. The explanations are plausible, but some French sentences are clumsy |
| The same with Qwen 3 0.6B | Its explanations were wrong, so the app no longer asks the smallest models |
| Job card for the brake pads and the oil change, with the drawing of the manual | Details of the manual at the right steps, missing values named |
| Job card for a window regulator, which the library does not have, from a test page | All steps of the page in its order, the torque in the table, the letters of the drawing marked |
| Job cards with Gemma 4 E2B: jobs in the library and one outside it, in English and French | Complete. Details of the manual stand in the right steps |
| Job cards with the smallest model, Qwen 3 0.6B | Complete, with fewer details from the manual. Its explanation of a single step only repeats the card |
| DIY notes for all services of a car at once | Works, about 10 seconds for each note |
| Service search in a chart without air and fuel filter | Both suggested with the usual interval, and shown among the essential services |
| Status bar of the documents, with a scanned manual of 50 pages | Shows what is ready and what is being read |
| Assistant with Gemma 4 E2B: a job, a value, a fault, a web question, in English and French | Works. In one French answer, steps of a second job on the same page crept in |
| Assistant with Ministral 3 3B | Works, but took 2 to 3 minutes per answer on the virtual phone. It invented values, which the app marked |
| A test video with three scenes and a spoken text | All scenes and the speech were understood, and a question was answered from them |
| Service search in a test manual with a chart, and on the web for a 1970 Porsche 911 T | Four of four jobs found in the chart. Oil, valves, plugs and filters found on the web |
| Look-up of car details for the same Porsche | Engine size, power and engine type correct |
| Model update: an older Qwen 3 0.6B replaced by the real newer version | Works. The app loads the new version by itself |
| Model update with a damaged file | The app closes once, then returns to the old version by itself |
| Reading aloud in English and French, with voices stored on the phone | Works |
| Android lint | 0 errors, 50 warnings. Most are style hints or newer library versions |
| All main screens, light and dark, on a Galaxy S25 size | Checked by eye |
| Changed screens on a folded and an unfolded Galaxy Fold size | Checked by eye. All five tabs of a car now fit without scrolling |
| Texts in all five languages | Complete. The changed screens were checked by eye in all five |
| Signed release, the delivered file itself: installation on an empty phone, first start, all settings pages | Works |
| Release code: store, a training of two minutes, and a job card | Works, in a copy signed with a test key. The training stopped by itself after 30 subjects with 65 pieces of advice |
| Purchase without a Play account | Ends with a clear message |

The model updates, reading aloud and the unfolded Galaxy Fold size were tested with 0.6.0 and not repeated. Ministral, the video, the look-up of car details, the web search in the assistant and the purchase message were tested with 0.7.0. The DIY notes for all services, the service search and the 50-page scan were tested with 0.8.0. Bills, stamps, the summary of the state and the job cards with drawings were tested with 0.9.0. So were the two-car limit, PDF import, text recognition, PDF notes and the service search in the release code.

Time measured with Gemma 4 E2B on the virtual phone, which uses the processor of a PC and no graphics chip: 15 to 30 seconds for an answer, 5 to 15 seconds for a service search on the web, and 76 seconds for the car details. **These figures say nothing about a real phone.**

### Simpler to use

| Before | Now |
| --- | --- |
| Six tabs for a car, the last one out of sight | Five that fit on every screen. Generated notes are the second page of the documents |
| Five tabs in the settings | Three: models, store, app |
| All models in one long list with three ways to sort it | Your models, the best one for this phone, and a button for the rest |
| Up to five buttons on each service, two on each document | One menu. The buttons that are left are the ones used daily |
| Two buttons to add documents | One |
| Browser buttons under every answer, a sound switch above the conversation | Under the newest answer only. The switch is in the settings |

### Faults found and fixed in 1.0.0

All but the first two were in new functions and never released.

| Fault | Consequence | Fix |
| --- | --- | --- |
| Without a matching page, the model stopped after saying so | A question about a fault got no help | The app now asks for causes and tests all the same, without values |
| The end of a sentence before a Spanish question mark was not recognised | Steps and statements ran together | The sentence rules know "¿" and "¡" |
| A remark such as "I fitted a new alternator" decided what the question was about | Advice about batteries was not found | The app separates what the owner tells from what they ask |
| A training without a connection counted all subjects as done | The next training would have skipped them | A subject only counts when there was something to read |
| Two hints named settings pages that have moved | Owners would have searched for them | The hints name the new pages, in five languages |
| The model put the source of one piece of advice behind every sentence | More trust than the source deserves | Only sentences that the source supports keep the number |

### Faults found and fixed in 0.9.0

The one about the summary was never released, the others are also in 0.8.1.

| Fault | Consequence | Fix |
| --- | --- | --- |
| A contents page and the page after it counted as sources | **An instruction for the oil filter stood in the card for the brake pads** | Contents pages and sections about another job are left out |
| A missing torque was only visible as a gap | An owner could start without it | Each job knows the values it needs. The card names the missing ones before the first step |
| For a job outside the library, the manual's steps were spread over general ones | A drain plug went back in before the filter came out | The manual's steps now stay together, in their order |
| An instruction to take the pads out stood at the step that fits them | Confusing order | Taking apart and putting together are told apart |
| The model wrote the whole summary of the car's state | **It invented an urgent repair and called unknown parts good** | Rules write the state, the order and the reasons. The model only explains single points |
| A German question typed without umlauts was not recognised | A general card instead of the oil change | Such words are corrected first |

### Fault found and fixed in 0.8.1

| Fault | Consequence | Fix |
| --- | --- | --- |
| A partial compile left a field out of a debug build, the same fault as in 0.5.0 | On the Fold 3, the app closed when the store was opened. The files in `deliverables/` were not affected | Partial compiles are now off for every build, not only for releases. The new debug build was searched for missing fields, and every settings page was opened in the debug and in the release build, on virtual phones |

### Faults found and fixed in 0.8.0

| Fault | Consequence | Fix |
| --- | --- | --- |
| Small models shortened a job or left steps out | Instructions that nobody can work with | The app brings the procedure, and the model only adds to it |
| A question that names one part, such as the radiator, was not seen as a job | The model wrote freely and invented a tool size and a torque | One named part is enough for a job card |
| Values from a page about another job were taken | **The cooling system note gave the torque of the engine's sump plug** | Pages about another job are left out |
| A model wrote a torque as a formula | The invented value carried no mark | Formulas are turned into plain values before the check |
| The service search missed services that the manual prints outside its chart | No air or fuel filter in the calendar | Each essential service is looked for by name, and has a usual interval |

### Faults found and fixed in 0.7.0

| Fault | Consequence | Fix |
| --- | --- | --- |
| The service search relied on the model alone | Often no result | Fixed rules read charts and lists first. The web fills the gaps |
| Pages with two columns were read across both | Sentences of two jobs were mixed | Columns and tables are recognised by their position |
| Videos were only known by their title | The assistant ignored them | A model watches them and writes down what happens |
| Models invent torques, whatever they are told | **A wrong torque looks like a right one** | Values without a source are marked, and kept out of drawings and notes |
| A question about one value got the long instructions for a job | Gemma once answered with the single word "Repair" | Such questions get short instructions, and an empty answer is asked again |
| Some models repeat themselves without end | An endless answer that drains the battery | Two barriers stop it. The app's own has only met simulated circles so far |

### Faults found and fixed in 0.6.0

| Fault | Consequence | Fix |
| --- | --- | --- |
| After an update, the runtime could use weights prepared from the old model file | A mix of two versions, and so unreliable answers | The prepared weights are deleted with each replaced file |
| Deleting a model left up to 800 MB of prepared weights | Lost storage | They are deleted with the model |
| A speech service that crashes tells the app nothing | The app kept listening for ever | It gives up after 10 seconds without a sign |

### Faults found and fixed in 0.5.0

| Fault | Consequence | Fix |
| --- | --- | --- |
| Text recognition read scanned tables column by column | **A note gave the brake hose union 130 Nm instead of 14 Nm** | Rows are put together again. Notes copy the torque table from the manual without the model, and print the manual's name next to each torque |
| The model sometimes left all torques out of a note | A job card without values | Same fix |
| Two quick taps on the back arrow | An empty screen until the app was restarted | A screen only reacts while it is the current one |
| The message about the conversation limit pushed the input field away | The field could not be read with the keyboard open | The message is now part of the list |
| A partial compile left a field out of the release build | The first final APK closed when the store was opened | Releases are always compiled from scratch, and the delivered file itself is tested, store included |
| A question about bleeding brakes missed the right page in French, Spanish, Italian and German | Weaker answers | The words were added to the search |

The brake hose torque matters most. It shows that a small model must never be the only source of a safety value.

### What has not been tested

- The 33 procedures, the 38 schematics and their translations, by a mechanic.
- Whether trainings make answers better. That needs a set of questions with known answers, asked before and after several trainings.
- Real garage bills. The tests used one bill made for this purpose, typed and in English. Handwriting, creased paper and bills in other languages are not tested on a phone.
- The speed of the assistant on a real phone, and so the graphics chip, the Qualcomm NPU, heat, battery use, and the automatic choice between them.
- Seven of the ten models: Gemma 4 E4B, Phi-4 mini, Granite 4.2, SmolLM3, Qwen 3.5 2B, Qwen 3 1.7B and Qwen 2.5.
- Speech recognition with a person speaking, and in a noisy garage.
- A real purchase, a refund, and restoring purchases. They need the Play Console account.
- Android 12 to 15, except for one start on the Fold 3 with Android 15.
- Large garages: hundreds of documents, or manuals of a thousand pages.
- Translations by native speakers.

### Technical risks

| Risk | Weight | Advice |
| --- | --- | --- |
| A wrong value or step causes damage or injury | High | Values without a source are marked. A real value beside the wrong part is not noticed. Keep the manual's own table and page in every note, and have a mechanic check 30 to 50 answers |
| A built-in procedure is wrong or does not fit an unusual car | High | Have a mechanic read all 33 before a public release. The card tells the owner to compare each step with the car |
| Owners expect more from "training" than it does | High | The app explains it at the button. Do not advertise a model that becomes a mechanic |
| Advice from the web is wrong | Medium | It never holds a value, each piece shows its page, and the owner can delete it. Blocked and closed sites are skipped |
| "In order" is taken as a safety check | High | The page says that the app cannot see the car. Old work stops counting after two or four years. Get legal advice about the wording |
| A misread bill logs a service that was not done | Medium | The owner confirms each line and each service. Test with 20 real bills |
| The phone is lost, and all data with it. There is no backup | High | Add an export and import of the garage |
| Slow or impossible on phones with little memory | High | Measure on three phones. Show the need before the download |
| DuckDuckGo changes or blocks its page | Medium | The assistant, trainings, service search and car details then only use the documents. Watch it, or pay for a search service later |
| Purchases are checked on the phone only | Low | A hacked phone can unlock limits. A server would cost more than it saves at this size |
| Website scans and trainings are counted on the phone | Low | Reinstalling gives the free ones again. Bought scans are lost, bought training plans come back |

## 2. Competition

Prices and functions were read on 31 December 2026, mostly from the products' own pages and some only from search results. Rows marked with * are from 26 and 27 December. Prices in dollars are for the US.

### The closest products

| Product | What it does | Works offline | Price | Compared with Car Angels |
| --- | --- | --- | --- | --- |
| [Fixwright](https://play.google.com/store/apps/details?id=com.fixwright.app) | Repair help from over 700 manuals that come with it, with the page cited | Yes, after a download of about 4.1 GB | Once. No price found | **The closest in technology.** AI answers need 12 GB of memory, other phones get the pages only. Made for appliances, motors and trades, not for the owner's own car |
| [Patina Garage](https://patinagarage.ai/) | AI companion for collectors of classic cars | No | $4.99, $19.99 or $29.99 a month | **The closest audience.** Its service page may be out of date |
| [Classic Car AI](https://www.classiccarai.com/) | Answers from workshop manuals of Land Rovers and one Range Rover | No | 5 questions a day free. Asks for a £5 tip | The same idea for very few models. It gave up its announced £9 a month, so far as we can see |
| [iFixit FixBot](https://www.ifixit.com/go/fixbot) | Repair assistant with a known brand | No | $79.99 a year | The strongest assistant. Voice and own PDFs only in the paid plan, with 50 uploads |
| [TalkFixAI](https://aickstudio.ai/talkfixai/best-ai-repair-apps) | Spoken and typed repair questions | Yes, after downloading a model. Photos and the better AI need the internet | Not found | Shows that small models on the phone are no longer special |
| [MECH AI](https://mechai.app/pricing/) | Explains 9,415 fault codes and has an AI mechanic | Codes only | See its page | For cars with an OBD2 plug, so mostly from 1996 on. Few collector cars have one |
| [emanuals.ai](https://emanuals.ai/) * | Answers from its own factory manuals | No | Subscription. No price found | Brings the manuals, which Car Angels cannot |

### Garage and collection apps

| Product | Free | Paid | Compared with Car Angels |
| --- | --- | --- | --- |
| MyAutoLog | Yes | $3.99 a month or $24.99 a year | Records of everyday cars |
| MotoriLog | Yes | $49.99 a year | Records, no help with repairs found |
| AUTOFIXER | 3 vehicles with ads, 8 messages to its assistant | Not checked | Shows how little AI a server-based app can give away |
| Kaiju Mechanic | Records without limit, 15 AI credits a month | Not checked | The same |
| [Collective 93](https://www.collective93.com/) * | 3 cars | $10 a month for 8 cars, $20 for 16 | Maintenance log, receipt scan and value estimates |
| [Car Collector Studio](https://carcollectorstudio.com/) * | 14-day trial | €19 a month for 5 cars, €99 for 15, €149 unlimited | About value and insurance, not repair |
| [CarCollectorz](https://carcollectorz.com/features) * | Trial with a code | $199 a year | Records for collectors, on the web |
| [Clubsport Mobile](https://apps.apple.com/app/id6764646194) * | One month | $4.99 to $39.99 a month, or once at similar prices | iPhone. Has an assistant for its records |
| [Proper Miles](https://apps.apple.com/ca/app/proper-miles/id6741582105) * | Yes | $12.99 to $129.99 in the Canadian store | iPhone. Checks repair quotes and values |

General assistants such as ChatGPT, Gemini and Claude can also read a manual, and many owners already have one. They are the real alternative for most people.

### Function by function

"Yes" is what a product says about itself. "No" means that its page describes no such function, and "?" that we could not tell. We have not tried any of them.

| | Car Angels 1.0 | Fixwright | Patina Garage | FixBot | Garage apps |
| --- | --- | --- | --- | --- | --- |
| Answers without a connection | Yes | Yes | No | No | No |
| Works from the owner's own manuals | Yes, up to 500 for each car | No, its own library | ? | Yes, 50 in the paid plan | No |
| Manuals included | No | Over 700 | ? | iFixit's guides | No |
| Learns from the owner and the documents, visible and deletable | Yes | ? | ? | ? | No |
| Job card with steps, missing values and drawings | Yes | ? | ? | Guides | No |
| Service timetable from the car's manual | Yes | No | ? | No | Fixed reminders |
| Reads garage bills | Yes | No | ? | No | Some |
| State of the whole car, with reasons | Yes | No | ? | No | Some |
| No subscription | Yes | Yes | No | No | Few |
| iPhone and web | No | No | Web | Yes | Most |

### Strengths and weaknesses

| Stronger | Weaker |
| --- | --- |
| Works in a garage without a connection | Small models make more mistakes, even if invented values are marked |
| Learns from the owner's own documents and words, on the phone, and shows what it learned | It learns facts and sources, not skill. A large online model still reasons better |
| Manuals, photos and chassis numbers stay on the phone | No backup and no use on a second device |
| A service timetable from the car's own manual | The owner must supply the manuals. Fixwright brings its own |
| One picture of the car's state from bills, services, inspection and own points, each with its reason | Only as complete as the records the owner enters |
| Job cards with schematics, and missing values named | Principle drawings. Printed manuals show the exact part. No mechanic has checked them |
| No subscription | No brand, no reviews, Android only |
| Five languages, and inspection rules for 12 countries | Voice not yet tested in a real garage |
| Garage, service plan and assistant in one app | Needs a recent phone and up to 3.9 GB of storage |

**The best position:** the private workshop assistant that knows the owner's own car. "Offline" alone no longer sets the app apart, since Fixwright and TalkFixAI offer it too. What we found nowhere else is the combination: the owner's manuals, the history of the car and what the owner told the assistant, all on the phone. Every month of use makes it know the car better, and that is hard to copy. Competing on answer quality with online services would fail.

## 3. Business analysis

### Who would buy

We expect mainly owners who do their own work on cars from about 1950 to 1995. The federation of historic vehicle clubs, FIVA, reported about [three historic vehicles per European owner and direct costs of roughly €3,700 a year](https://www.fbhvc.co.uk/news/article/fiva-largest-ever-survey-of-historic-vehicle-enthusiasts-the-results-are-in) in its survey of 2020 and 2021. We read these two figures while preparing the prices. The page could not be opened again for this report, so check them before quoting them.

A price of €10 to €30 is small beside those costs. Trust is the obstacle, not price.

### Prices

| Section | Free | Option 1 | Option 2 | Only the difference |
| --- | --- | --- | --- | --- |
| Cars | 2 | 10 for €9.99 | Unlimited for €19.99 | €9.99 |
| Documents for each car | 70 | 150 for €4.99 | 500 for €8.99 | €3.99 |
| Conversations | 5 | 10 for €1.99 | 20 for €3.49 | €1.49 |
| Trainings of a model | 2 | 5 for €2.99 | Unlimited for €5.99 | €2.99 |
| Website scans | 1 | 1 for €0.99 | 5 for €3.99 | |

Why these prices:

1. **Paid once.** Everything runs on the owner's phone, so an owner costs nothing after the sale. Collector car owners also keep things for years. Competitors with servers have to charge monthly.
2. **Cars cost the most.** The number of cars shows best how much an owner has invested, and it is what competitors charge for.
3. **Documents come second**, because they make the assistant useful. Conversations are cheap, because deleting an old one is an easy way around the limit.
4. **Nobody pays twice.** Owners who move up from option 1 pay only the difference, and never more in total than for option 2 at once.
5. **Trainings are priced low**, because they cost us nothing and improve the app with use. Two free ones show what they do. Most owners who like them will want the unlimited plan, so 5 trainings mainly make that look fair.
6. **Google converts the prices.** They can be changed in Play Console without a new version.

Version 1.0.0 keeps the earlier prices and adds the trainings. The refresh of documents and learning from conversations stay free, because they make an owner stay.

The history of garage work and the state of the car change the value of the app over time: the longer an owner uses them, the more they would lose by leaving. They also make two things more pressing. A lost phone now costs a service history, so **a backup matters more than any new function**. And a printed history with bills would help when a car is sold, which could become a paid export later.

### What remains of a sale

Google's fee is [15% on the first million dollars a year](https://support.google.com/googleplay/android-developer/answer/112622): 10% for the service and 5% for the payment in the EU, UK and US, and 15% elsewhere after enrolling in Google's 15% tier. The table assumes 20% VAT inside the price. Income tax is not included.

| Product | Owner pays | Without VAT | After Google's fee |
| --- | --- | --- | --- |
| 10 cars | €9.99 | €8.33 | €7.08 |
| Unlimited cars | €19.99 | €16.66 | €14.16 |
| 500 documents | €8.99 | €7.49 | €6.37 |
| 20 conversations | €3.49 | €2.91 | €2.47 |
| Unlimited trainings | €5.99 | €4.99 | €4.24 |
| All four largest options | €38.46 | €32.05 | €27.24 |

### Three scenarios

They assume that a paying owner spends €15 on average, which leaves €10.63. The middle row uses the [typical 2.1% of free-to-start apps](https://www.revenuecat.com/state-of-subscription-apps). That figure comes from subscription apps, as we found none for one-time purchases.

| Paying owners | Left from 1,000 installs | Left from 10,000 installs |
| --- | --- | --- |
| 1% | €106 | €1,063 |
| 2.1% | €223 | €2,231 |
| 5% | €531 | €5,313 |

To keep €10,000 in a year, the app needs about 940 paying owners. At 2.1%, that is about 45,000 installs, which is a lot for collector cars.

**A one-time price only earns from new owners.** It suits a side project or a first version. A living from this app needs a second source of income, for something that really costs money every month:

- **Backup and use on several devices**, at about €2 a month or €20 a year. This also removes the largest technical risk.
- **Clubs and garages:** a licence for a club that adds its own manuals for its members.
- **Partners:** parts dealers could offer the parts named in a note. This must stay clearly marked and optional, or it costs trust.

### Business risks

- **The free limit of two cars is strict.** Collective 93 and AUTOFIXER give three, and the average owner has about three. Two cars bring an earlier sale but can also end the trial. Compare both during the closed test.
- **Manuals are protected by copyright.** The app imports what the owner chooses, and must never supply manuals itself.
- **Liability.** Get legal advice about repair instructions from an AI before the public release. The warnings in the app are no replacement.
- **Google's rules.** An app with AI answers must offer [a way to report them](https://support.google.com/googleplay/android-developer/answer/13985936) inside the app. Car Angels does not have one yet.
- **Qualcomm's licence** for the NPU libraries has to be read before publishing.

## 4. Recommended order of work

1. Test the assistant on the Galaxy Z Fold 3 and on a phone with a Snapdragon 8 Gen 2 or newer. Measure speed, heat and battery use, and compare the automatic choice with the other processors.
2. Create the Play Console products and make a test purchase. See [docs/GOOGLE_PLAY.md](docs/GOOGLE_PLAY.md).
3. Add an export and import of the garage, with its bills, and a button to report an answer.
4. Write 30 questions with known answers for three cars. Ask them before and after five trainings, and ask Fixwright and Patina Garage the same.
5. Ask a mechanic to check the 33 procedures with their schematics, and 30 to 50 answers from real manuals.
6. Read 20 real garage bills in several languages, and count what has to be corrected.
7. Run the closed test through one or two owners' clubs. Google asks new personal accounts for [12 testers during 14 days](https://support.google.com/googleplay/android-developer/answer/14151465).
8. Decide about the free limit and a backup subscription from what those testers do.
