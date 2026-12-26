# Car Angels 0.6.0: analysis report

26 December 2026. Written for version 0.5.0 and updated for 0.6.0, which adds model updates and voice. It covers the state of the app, its competitors, and the business plan. Prices of other products were read on their own pages that day, unless noted.

## Summary

- **The app is ready for a closed test, not yet for a public release.** All automatic tests pass and the signed release build works on virtual phones. It has never run on a real phone, and no real purchase has been made.
- **Its place in the market is clear.** Garage apps store records but do not explain repairs. AI repair services explain repairs but run online and are mostly subscriptions. We found no product that does both on the phone itself, from the owner's own manuals.
- **One-time prices fit**, because the app has no running costs. The full set of limits costs €32.47 once, about as much as three to four months of the closest garage app.
- **Income will be modest at first.** With 10,000 installs and a typical 2.1% of paying users, about €2,200 remains after tax and Google's fee.
- **Test on real phones first.** Speed, heat and battery use on a phone decide whether owners keep the app, and nobody has measured them.

## 1. Technical analysis

### How it is built

One Android app in Kotlin with Jetpack Compose: 84 source files and about 12,900 lines. There is no server.

| Part | Choice | Consequence |
| --- | --- | --- |
| Assistant | LiteRT-LM with free models of 0.6 to 3.5 GB | Private and free to run. Answers are weaker than those of large online models |
| Documents | PDF text, or text recognition for scans, in a full-text index | Works offline. A question worded very differently can miss a page |
| Web search | DuckDuckGo, only when the owner turns it on | Free. Depends on a page that can change |
| Model updates | Daily check at Hugging Face. The old version stays until the new one has started once | Owners get improvements early. Nobody tests a new version in this app first |
| Voice | The phone's own speech recognition and voices | Nothing to download with the app. Quality depends on the phone |
| Payments | Google Play Billing 9.2.1 | [Accepted for updates until August 2028](https://developer.android.com/google/play/billing/deprecation-faq) |
| Android | Version 12 and newer, built for version 16 | Meets [Google's rule for new apps](https://developer.android.com/google/play/requirements/target-sdk) of August 2026 |

### What was tested

| Test | Result |
| --- | --- |
| Unit tests | 106 of 106 pass |
| Tests on the virtual phone: storage, separation of cars, text recognition, notes, store, voice | 26 of 26 pass. A simulated recogniser stands in for a person speaking |
| Model update: an older Qwen 3 0.6B replaced by the real newer version | Works. The app loads the new version by itself |
| Model update with a damaged file | The app closes once, then returns to the old version by itself |
| Reading aloud in English and French, with voices stored on the phone | Works |
| Android lint | 0 errors, 40 warnings. Most are style hints or newer library versions |
| All main screens, light and dark, on a Galaxy S25 size | Checked by eye |
| Garage, car, edit and store screens on an unfolded Galaxy Fold size | Checked by eye |
| Texts in all five languages | Complete. Store and settings checked by eye |
| Signed release: first start, two-car limit, store, PDF import, text recognition | Works |
| Release code: loading a model, answer, PDF note | Works, in a copy signed with a test key |
| Purchase without a Play account | Ends with a clear message |

Time measured with Gemma 4 E2B on the virtual phone, which uses six cores of a PC and no graphics chip: 29 to 48 seconds for an answer, 17 to 31 seconds for a note. **These figures say nothing about a real phone.**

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

- Any real phone, and so the graphics chip, the Qualcomm NPU, heat and battery use.
- Speech recognition with a person speaking, and in a noisy garage.
- A real purchase, a refund, and restoring purchases. They need the Play Console account.
- Android 12 to 15.
- Large garages: hundreds of documents, or manuals of a thousand pages.
- Translations by native speakers.

### Technical risks

| Risk | Weight | Advice |
| --- | --- | --- |
| A wrong value or step causes damage or injury | High | Keep the manual's own table and page in every note. Have a mechanic check 30 to 50 answers |
| The phone is lost, and all data with it. There is no backup | High | Add an export and import of the garage |
| Slow or impossible on phones with little memory | High | Measure on three phones. Show the need before the download |
| DuckDuckGo changes or blocks its page | Medium | The app then answers from the documents. Watch it, or pay for a search service later |
| Purchases are checked on the phone only | Low | A hacked phone can unlock limits. A server would cost more than it saves at this size |
| Website scans are counted on the phone | Low | Reinstalling gives the free scan again, and bought scans are lost |

## 2. Competition

### Garage and collection apps

| Product | Free | Paid | Compared with Car Angels |
| --- | --- | --- | --- |
| [Collective 93](https://www.collective93.com/), formerly The Curator App | 3 cars | $10 a month for 8 cars, $20 for 16 | Maintenance log, receipt scan and value estimates. No assistant for repairs from the owner's manuals found |
| [Car Collector Studio](https://carcollectorstudio.com/) | 14-day trial | €19 a month for 5 cars, €99 for 15, €149 unlimited | About value and insurance, not repair |
| [CarCollectorz](https://carcollectorz.com/features) | Trial with a code | $199 a year | Records for collectors, on the web |
| [Classic Curator](https://apps.apple.com/us/app/classic-curator/id6762052400) | Yes | $1.99 | iPhone |
| [Fuelio](https://play.google.com/store/apps/details?id=com.kajda.fuelio&hl=en) | Yes | In-app purchases | Fuel and costs of everyday cars. More than 5 million downloads |

### AI repair assistants

| Product | Free | Paid | Compared with Car Angels |
| --- | --- | --- | --- |
| [iFixit FixBot](https://www.ifixit.com/go/fixbot) | Limited | $8.99 a month or $79.99 a year | The strongest one: reads uploaded manuals, has voice and a known brand. Not made for collector cars |
| [Classic Car AI](https://www.classiccarai.com/pricing) | 5 questions a day | £9 a month, announced | The closest idea: workshop manuals for classic cars, on the web |
| [emanuals.ai](https://emanuals.ai/) | A few questions | Subscription. No price found | Its own library of factory manuals, with the page cited |

General assistants such as ChatGPT, Gemini and Claude can also read a manual, and many owners already have one. They are the real alternative for most people.

### Strengths and weaknesses

| Stronger | Weaker |
| --- | --- |
| Works in a garage without a connection | Small models make more mistakes |
| Manuals, photos and chassis numbers stay on the phone | No backup and no use on a second device |
| Notes made for the workshop, with drawings and torques from the manual | The owner must supply the manuals |
| No subscription | No brand, no reviews, Android only |
| Five languages, and inspection rules for 12 countries | Voice not yet tested in a real garage |
| Garage, service plan and assistant in one app | Needs a recent phone and up to 3.5 GB of storage |

**The best position:** the private workshop assistant that works offline, for owners who already have the manuals of an older car. Competing on answer quality with online services would fail.

## 3. Business analysis

### Who would buy

We expect mainly owners who do their own work on cars from about 1950 to 1995. The federation of historic vehicle clubs, FIVA, reported about [three historic vehicles per European owner and direct costs of roughly €3,700 a year](https://www.fbhvc.co.uk/news/article/fiva-largest-ever-survey-of-historic-vehicle-enthusiasts-the-results-are-in) in its survey of 2020 and 2021. We read these two figures while preparing the prices. The page could not be opened again for this report, so check them before quoting them.

A price of €10 to €30 is small beside those costs. Trust is the obstacle, not price.

### Prices

| Section | Free | Option 1 | Option 2 | Only the difference |
| --- | --- | --- | --- | --- |
| Cars | 2 | 10 for €9.99 | Unlimited for €19.99 | €9.99 |
| Documents | 50 | 100 for €4.99 | 200 for €8.99 | €3.99 |
| Conversations | 5 | 10 for €1.99 | 20 for €3.49 | €1.49 |
| Website scans | 1 | 1 for €0.99 | 5 for €3.99 | |

Why these prices:

1. **Paid once.** Everything runs on the owner's phone, so an owner costs nothing after the sale. Collector car owners also keep things for years. Competitors with servers have to charge monthly.
2. **Cars cost the most.** The number of cars shows best how much an owner has invested, and it is what competitors charge for.
3. **Documents come second**, because they make the assistant useful. Conversations are cheap, because deleting an old one is an easy way around the limit.
4. **Nobody pays twice.** Owners who move up from option 1 pay only the difference, and never more in total than for option 2 at once.
5. **Google converts the prices.** They can be changed in Play Console without a new version.

### What remains of a sale

Google's fee is [15% on the first million dollars a year](https://support.google.com/googleplay/android-developer/answer/112622): 10% for the service and 5% for the payment in the EU, UK and US, and 15% elsewhere after enrolling in Google's 15% tier. The table assumes 20% VAT inside the price. Income tax is not included.

| Product | Owner pays | Without VAT | After Google's fee |
| --- | --- | --- | --- |
| 10 cars | €9.99 | €8.33 | €7.08 |
| Unlimited cars | €19.99 | €16.66 | €14.16 |
| 200 documents | €8.99 | €7.49 | €6.37 |
| 20 conversations | €3.49 | €2.91 | €2.47 |
| All three largest options | €32.47 | €27.06 | €23.00 |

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

- **The free limit of two cars is strict.** The closest competitor gives three, and the average owner has about three. Two cars bring an earlier sale but can also end the trial. Compare both during the closed test.
- **Manuals are protected by copyright.** The app imports what the owner chooses, and must never supply manuals itself.
- **Liability.** Get legal advice about repair instructions from an AI before the public release. The warnings in the app are no replacement.
- **Google's rules.** An app with AI answers must offer [a way to report them](https://support.google.com/googleplay/android-developer/answer/13985936) inside the app. Car Angels does not have one yet.
- **Qualcomm's licence** for the NPU libraries has to be read before publishing.

## 4. Recommended order of work

1. Test on a Galaxy Fold 3 and on a phone with a Snapdragon 8 Gen 2 or newer. Measure speed, heat and battery use.
2. Create the Play Console products and make a test purchase. See [docs/GOOGLE_PLAY.md](docs/GOOGLE_PLAY.md).
3. Add an export and import of the garage, and a button to report an answer.
4. Ask a mechanic to check 30 to 50 answers and notes from real manuals.
5. Run the closed test through one or two owners' clubs. Google asks new personal accounts for [12 testers during 14 days](https://support.google.com/googleplay/android-developer/answer/14151465).
6. Decide about the free limit and a backup subscription from what those testers do.
