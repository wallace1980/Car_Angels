# Selling Car Angels on Google Play

The app contains everything it needs to sell its options through Google Play. Google takes the payment, pays the money out to the developer account, and tells the app what the owner bought. The app then unlocks it.

These steps need the developer account, so its owner has to do them. Menu names in Play Console change now and then.

## 1. Prepare the account

1. Open a [Play Console](https://play.google.com/console) developer account, if there is none yet. Google charges a one-time registration fee and checks the owner's identity.
2. Create a payments profile, also called merchant account, and add the bank account that receives the money. Without it, Play Console does not let you create products.

## 2. Upload the app

1. Create an app called **Car Angels**, type **App**, price **Free**.
2. Open **Internal testing**, create a release and upload `deliverables/CarAngels-1.0.0.aab`.
3. Accept **Play App Signing**. Google then keeps the key that signs the app for owners, and yours only proves that an upload comes from you.

The first upload fixes the app id `com.carangels.app` for good. Play Console refuses it if another developer already uses that id. In that case, change `applicationId` in `app/build.gradle.kts` and build again.

## 3. Create the products

Create these fourteen **one-time products** under the monetisation menu. The ids must match exactly. An id cannot be used again after it was deleted.

| Product id | Name | Price |
| --- | --- | --- |
| `cars_10` | 10 cars | €9.99 |
| `cars_unlimited` | Unlimited cars | €19.99 |
| `cars_10_to_unlimited` | From 10 to unlimited cars | €9.99 |
| `documents_150` | 150 documents for each car | €4.99 |
| `documents_500` | 500 documents for each car | €8.99 |
| `documents_150_to_500` | From 150 to 500 documents for each car | €3.99 |
| `conversations_10` | 10 conversations | €1.99 |
| `conversations_20` | 20 conversations | €3.49 |
| `conversations_10_to_20` | From 10 to 20 conversations | €1.49 |
| `trainings_5` | 5 trainings of a model | €2.99 |
| `trainings_unlimited` | Unlimited trainings | €5.99 |
| `trainings_5_to_unlimited` | From 5 to unlimited trainings | €2.99 |
| `website_scans_1` | 1 website scan | €0.99 |
| `website_scans_5` | 5 website scans | €3.99 |

- Give each product one purchase option of the type **Buy**, not **Rent**, and activate it.
- Let Play Console convert the prices to other currencies. The app shows the price Google returns, so a price can be changed in Play Console without a new version of the app.
- The four "From ... to ..." products are only offered to owners of the smaller plan, so nobody pays twice.

To change what a product contains, edit `app/src/main/java/com/carangels/app/billing/Product.kt`.

## 4. Add the licence key

Google signs every purchase. With the app's public licence key, the app can check that signature and ignore forged purchases.

1. In Play Console, copy the key from the page **Monetisation setup**. It is a long text that starts with `MII`.
2. Put it in `%USERPROFILE%\.carangels\signing.properties`, after `playLicenseKey=`, on one line.
3. Raise `versionCode` in `app/build.gradle.kts`. Play Console refuses a number it has already received.
4. Run `scripts\release.ps1` and upload the new `.aab`.

Until this is done, the app accepts purchases without checking the signature.

## 5. Test a purchase

1. Add your own Google account under **Settings > License testing**. Purchases made with it are not charged.
2. Add the same account as a tester of the internal test, and install the app from the link Play Console gives you.
3. Buy each product once. Check that the limit in the store changes, that it survives a restart, and that **Restore my purchases** brings it back after a reinstall.

New products can take some hours to appear. **No purchase has been tested yet**, because this needs the account and the products above.

## 6. Before the public release

- **Closed test:** a personal developer account created after 13 November 2023 needs [12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465) before it can publish.
- **Privacy policy:** Play Console asks for a public web address. The section "What leaves the phone" in the [README](../README.md#what-leaves-the-phone) lists what it must cover.
- **Data safety form:** declare the web searches, the statistics of Google's ML Kit, including its document scanner, and the microphone. Bills with names, addresses and amounts stay on the phone. The app has no camera permission: the scanner of Google Play services or the phone's camera app takes the pictures. On phones without offline speech recognition, the recording can go to the phone's speech service after the owner agrees.
- **AI-generated content:** Google expects a way to report offensive answers from inside the app. The app does not have one yet.
- **Qualcomm licence:** the app contains Qualcomm's NPU libraries, which have their own licence. Read it before publishing.

## The upload key

The key that signs the app is on the computer that built it, outside this project and outside GitHub:

```text
%USERPROFILE%\.carangels\upload-key.jks        # The key
%USERPROFILE%\.carangels\signing.properties    # Its passwords, and the licence key from step 4
```

**Copy both files to a safe place, such as a password manager.** If they are lost, Google can register a new upload key, but only on request and after a wait. Never add them to the project.

`scripts\release.ps1` uses them to build the signed APK and AAB, and copies both to `deliverables\`. Install that APK and open each screen, also the store, before you upload anything: a release can fail where the debug build works.
