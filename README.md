<p align="center"><img src="screens/symptomdiary-icon.svg" width="96" height="96" alt="Symptom Diary icon"></p>

<h1 align="center">Symptom Diary</h1>

<p align="center"><b>See the pattern.</b><br>A free Android app. No adverts, no tracking, no account and no internet permission.</p>

<p align="center"><a href="https://torusapps.com/symptomdiary/"><b>Download Symptom Diary APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/symptomdiary/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/symptomdiary-1.webp" width="200" alt="Today, with a symptom that's still going"> <img src="screens/symptomdiary-2.webp" width="200" alt="Rating a migraine, with questions that suit it"> <img src="screens/symptomdiary-3.webp" width="200" alt="Patterns over 30 days"> <img src="screens/symptomdiary-4.webp" width="200" alt="The PDF for a doctor"></p>

## Open source

Symptom Diary is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`SymptomDiary/`](SymptomDiary/) folder.
- **Security problems:** [SECURITY.md](SECURITY.md) says how to report one and where to look.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds Symptom Diary from this code and confirms the published APK matches it file for file. Only the signature may differ, and two start-up speed hints that hold no code.
- **Forks are welcome,** but they must keep the credit "Based on Symptom Diary by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd SymptomDiary
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
python3 ../.github/verify_apk.py SymptomDiary.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

The wording for each language is in `app/src/main/assets/lang/`, one line for each phrase: the English, a tab, then the translation. Corrections from native speakers are very welcome.

## About Symptom Diary

Symptom Diary keeps a record of how you feel, so you can see what comes, when it comes and how bad it gets. It's a diary, not a doctor: it never says what's wrong with you.

### Log it in seconds

- **Over 1,000 symptoms:** Tap one from your own quick list, point at a body, or search in everyday words such as "the runs".
- **One slider is enough:** Rate it from 0 to 10 and save. Add more only if you want to.
- **Questions that suit the symptom:** A migraine asks about light and sound. A cough asks what comes up. Nothing is compulsory.
- **Still going:** A symptom can stay on Today with a timer, to be rated again or ended later.
- **Good days count too:** One tap says you had no symptoms.
- **Photos:** Taken inside the app and kept only in the diary, never in your gallery.

### More than symptoms

- **Medicines:** What you took, and whether it helped.
- **Readings:** Temperature, blood pressure, pulse, oxygen, blood glucose, peak flow and breathing rate. Weight stays hidden unless you add it.
- **Evening check-in:** Sleep, stress, meals and other things that might matter.
- **Cycle, off until you want it,** and air pressure on phones that can measure it.
- **People:** Keep a separate diary for a child or someone you look after.

### See the pattern

- **Your year in colour,** flare-ups, times of day, and where on the body it's felt.
- **What goes together:** Days are set side by side. A gap is only shown when it's bigger than chance would often give, and the app says plainly that this doesn't prove a cause.
- **Photos over time:** The same spot, side by side.
- **Conditions A to Z:** Over 200 conditions with the symptoms each can include, and a link to its NHS page. They're in alphabetical order for looking things up. The app never suggests which one you might have.

### Get more from an appointment

- **What to say and what to ask:** Write it down beforehand, then open it in large print in the room.
- **PDF for a doctor:** A one-page summary with the detail behind it. You choose the dates and what's left out.

### On a bad day

- **Rough-day mode:** A dim screen with a few big buttons.
- **Slow breathing:** One, three or five quiet minutes.
- **When to get help now:** Clear signs that shouldn't wait, with the emergency number for your country. Help lines for 19 countries, checked in December 2026.

### Easy to live with

- **Widget:** Your last two weeks as a wave, with a button to log. It never names a symptom.
- **Gentle reminders,** if you want them: one in the evening, one before an appointment. Neither says what it's about on a locked screen.
- **Lock and disguise:** PIN or fingerprint, six icons and six names for your home screen.
- **Works with a screen reader:** Every button has a spoken name, and each place on the body can be found by touch.
- **Backups:** One file locked with your own password. It can save itself to a folder you choose.
- **Eleven languages:** English, German, Spanish, French, Italian, Portuguese (Brazil), Russian, Turkish, Indonesian, Hindi and Simplified Chinese.

## What it isn't

Symptom Diary isn't a medical device. It doesn't diagnose, treat or say how serious something is, and it doesn't replace professional care. The list of conditions is general information gathered from public sources and hasn't been checked by a doctor, so read the linked NHS page for the full picture.

## Download the Symptom Diary APK

- **Official download:** [torusapps.com/symptomdiary](https://torusapps.com/symptomdiary/), with the app's release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/symptomdiary/releases).
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Account | Internet |
| :---: | :---: | :---: | :---: |
| None | None | None | No permission |

Full details: [privacy policy](https://torusapps.com/symptomdiary/privacy/) and [terms of use](https://torusapps.com/symptomdiary/terms/).

---

Developed by Jonathan Jackson · [hello@torusapps.com](mailto:hello@torusapps.com)
