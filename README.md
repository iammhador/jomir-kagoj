# জমির কাগজ · Jomir Kagoj

A free, offline Android app that helps families in Bangladesh keep the papers of their land, house, flat and shop in one place, see which paper is still to add, and understand each paper in simple words.

**এই অ্যাপ সরকারি নয়। This is not a government app.** It does not check government records.

> **Status: test version.** Not in any app store yet. The land rules in the app are a draft: each one has a source, but no lawyer has checked them. Please do not rely on them for a legal decision.

<p>
  <img src="docs/screens/home.webp" width="19%" alt="Home: every property and how many papers are still to add">
  <img src="docs/screens/add.webp" width="19%" alt="Adding land by tapping pictures">
  <img src="docs/screens/papers.webp" width="19%" alt="The papers of inherited land, two not added yet">
  <img src="docs/screens/term.webp" width="19%" alt="A sale deed explained in simple Bangla">
  <img src="docs/screens/reminders.webp" width="19%" alt="Reminders for land tax and a trade licence">
</p>

The names and papers in these pictures are invented.

## Download

**[Get the test app (APK)](https://github.com/iammhador/jomir-kagoj/releases)**: open the newest release and download its `.apk` file. It needs Android 7 or newer.

- It is for trying out. Use sample papers, and do not keep your only copy of a paper in it.
- Your phone may ask you to allow an app from outside the store.
- A newer test version installs over the older one and keeps your papers.
- The final app will be a separate app. Your papers move to it with a backup.

## বাংলায়

জমি, বাড়ি, ফ্ল্যাট আর দোকানের কাগজ এক জায়গায় রাখার একটি ফ্রি অ্যাপ।

- কোন কাগজ আছে আর কোনটি রাখা বাকি, ছবি দেখে বোঝা যায়।
- প্রতিটি কাগজ কী, কোথায় পাওয়া যায় আর হারালে কী করতে হয়, সহজ বাংলায় লেখা আছে।
- খাজনা বা দলিল নিবন্ধনের শেষ তারিখ মনে করিয়ে দেয়।
- ইন্টারনেট, অ্যাকাউন্ট বা বিজ্ঞাপন নেই। আপনি নিজে না পাঠালে বা বাইরে ব্যাকআপ না রাখলে, কিছু ফোনের বাইরে যায় না।

**পরীক্ষার অ্যাপ:** [এখান থেকে](https://github.com/iammhador/jomir-kagoj/releases) সবচেয়ে নতুন `.apk` ফাইলটি নামান। অ্যান্ড্রয়েড ৭ বা তার নতুন ফোনে চলে। এটি শুধু পরীক্ষা করে দেখার জন্য, তাই আসল কাগজের একমাত্র কপি এখানে রাখবেন না। অ্যাপের তথ্য এখনও কোনো আইনজীবী দেখে দেননি।

## What it does

- **Asks two simple questions** (what is it, and how did you get it) and shows the papers that kind of property usually needs.
- **Keeps photos and PDFs** of each paper, encrypted, with a note of where the original is.
- **Explains 66 land terms** in everyday Bangla and English, each with its own drawing, a source and a date.
- **Reminds you** of dates such as land tax and deed registration.
- **Records the property's story**: who had it first, and how it came to your family.
- **Makes one PDF** of the papers you choose, to print or send to family.
- **Backs up** to your own cloud or another phone, in one file locked with your password. Two phones can be joined: the same paper from both becomes one, with all its photos.
- **Easy mode** with four big pictures, and a Listen button that reads the screen aloud when the phone has an offline voice.

## What it never does

- It never says that a paper is genuine, who the owner is, or that something is legal.
- It never says "missing" about a paper that is only good to have. For example, heirs who hold land together do not need a partition deed.
- It does not apply the general rules in Rangamati, Khagrachhari and Bandarban, where land rules are different.
- It does not guess the size of a local unit such as a kani. You can enter the size used in your area.

## Privacy

- The app has no internet permission, so it cannot send your papers anywhere. There is no account, no ads and no tracking.
- Photos and PDFs are encrypted with AES-256-GCM. The key is protected by Android Keystore.
- Names, dates and notes are in the app's private storage, which Android protects. They are not encrypted a second time.
- A backup is locked with your password. Nobody can recover that password.
- A PDF or an open export is not locked. The app warns you before it makes one.

## Build it

You need JDK 17 or newer and the Android SDK with platform 37.1. The app runs on Android 7 (API 24) and newer.

```sh
./gradlew :app:assembleDebug                # test build
./gradlew :app:testDebugUnitTest            # rules, dates and backup format
./gradlew :app:connectedDebugAndroidTest    # storage, backup and reminders, on a phone or emulator
```

The connected tests delete the app's data on that device.

Version 0.1.1 passes all of these tests on Android 7 and Android 16 emulators. Its screens were also looked at on small, normal and tablet sizes, sideways, and with text at 200%. It has not been tested on real phones yet.

## Where things are

| Folder | What it holds |
|---|---|
| `app/src/main/assets/content` | The land terms, paper lists and deadlines, as JSON |
| `tools/strings.txt` | Every text on the screens, in Bangla and English |
| `art` | The source of every picture and the script that makes them |
| `app/src/main/java/.../domain` | Rules, dates and land units, with no Android code |
| `app/src/main/java/.../data`, `backup`, `reminders` | Storage, the locked backup file, alarms and notifications |
| `app/src/main/java/.../ui` | Screens |

## Help

The most useful help does not need programming: checking a land rule, improving the Bangla, or trying the app with an older relative. See [CONTRIBUTING.md](CONTRIBUTING.md). For a security problem, see [SECURITY.md](SECURITY.md).

**Never put a real deed, khatian, name or number in an issue.**

## How AI was used

Claude, an AI model by Anthropic, wrote the code, pictures, texts and research in this repository, directed by the project owner. The Bangla and the land rules still need checking by people.

## Licence

The app is free software under the [GNU General Public License, version 3](LICENSE) or later. The fonts, Baloo Da 2 and Noto Sans Bengali, are under the SIL Open Font License. See [licenses](licenses).
