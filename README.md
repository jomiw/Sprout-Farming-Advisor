# Sprout — a multilingual farming advisor that runs on the phone

An Android app that answers farming questions in **Tamil, Hindi, Telugu and
English**, by voice, from a knowledge base, with no server and no API key.
Everything happens on the handset.

Built for farmers who cannot read comfortably: the primary interface is a large
microphone button, answers are spoken aloud, and the language picker shows each
language in its own script rather than in English.

---

## What it does

| | |
|---|---|
| **Ask by voice** | Press the mic, speak in your language, hear the answer spoken back |
| **Ask with a photo** | Attach a crop photo and ask about it |
| **Grounded answers** | Every answer is retrieved from the knowledge base and shows which passage it came from |
| **Refuses to guess** | Never produces a pesticide name, dose, or pre-harvest interval |
| **My farm** | Stores crop, sowing date, district; tailors answers to the actual plot |
| **Crop calendar** | Works out the current growth stage and what to do this week |
| **Weekly reminders** | One notification a week in the farmer's language |
| **Fully offline** | No network after setup. No account, no server, no subscription |

---

## How it works

```
  speech  ──►  Android SpeechRecognizer     (free, on-device, ta/hi/te/en)
                        │
                        ▼
  retrieval ──►  BM25 over a 16-passage corpus indexed in all 4 languages
                        │                    (rag/Bm25Retriever.kt)
                        ▼
  prompt   ──►  persona + retrieved passages + farmer profile + safety rules
                        │                    (llm/PromptBuilder.kt)
                        ▼
  answer   ──►  Gemma via MediaPipe LLM Inference   ──or──   the passage itself
                        │                    (llm/MediaPipeLlmEngine.kt)
                        ▼
  speech   ──►  Android TextToSpeech, sentence by sentence as tokens arrive
                                             (voice/Speaker.kt)
```

Three decisions in there are worth explaining, because they are the ones that
make it work on a real phone.

**Speech costs nothing.** Android already ships a recogniser and a TTS engine
that handle Tamil, Hindi and Telugu, and both run offline once the language pack
is installed. No speech model is bundled and no per-minute fee is paid.

**Retrieval is BM25, not embeddings.** On a 16-passage corpus, an embedding
model would cost 120MB, an ONNX runtime and a cold-start delay to beat keyword
search by very little. Instead each passage carries hand-written keywords in all
four languages, so a Tamil question matches the Tamil keywords of a passage and
is then answered from the Tamil copy of it. Cross-language retrieval, no
translation model. Measured 16/16 top-1 accuracy on the test queries in
`docs/RETRIEVAL-EVAL.md`.

**Speech starts before generation finishes.** A mid-range phone produces roughly
6-10 tokens a second, so a four-sentence answer takes 10-20 seconds. Waiting for
all of it leaves the farmer holding a silent phone, which reads as a crash. The
speaker buffers the token stream and speaks each sentence the moment it
completes, while the model works on the next. Perceived latency drops to about
the length of the first sentence.

---

## Running it

```bash
# 1. Open the folder in Android Studio (Ladybug or newer) and let it sync
# 2. Run on a device or emulator
./gradlew :app:assembleDebug
```

Min SDK 26, target 35. **It works immediately, with no model download** — the
app falls back to reading the matching passage aloud, and every other feature
including voice behaves identically. That is "reference mode" in Settings.

### Adding the language model (optional, for conversational answers)

The model is not bundled because Play caps a base APK at 200MB and a 4B model at
int4 is around 2.5GB. Two ways to install one:

```bash
# Push a Gemma .task file directly — fastest for a demo
adb push gemma-3n-E2B-it-int4.task /data/local/tmp/
adb shell run-as app.sprout cp /data/local/tmp/gemma-3n-E2B-it-int4.task files/
```

Or set `ModelManager.REMOTE_URL` to a model you have the rights to redistribute
and use the download button in Settings. Read the Gemma licence first; it
governs how you may pass the weights on.

The filename the app looks for is in `app/build.gradle.kts` as
`MODEL_FILE_NAME`. Change it there if you use a different model.

### Getting voices and recognition working

On a fresh emulator, Tamil and Telugu speech may not be installed. On the
device: **Settings › System › Languages › Text-to-speech output** to install
voices, and the Google app's voice settings for offline recognition. The app
detects both and tells the user in their own language when one is missing
rather than failing silently.

---

## The knowledge base is synthetic

**`app/src/main/assets/kb/kb.json` was written for this demonstration. It has
not been reviewed by an agronomist and must not be used for real farming
decisions.** The app says so on every screen.

It covers 16 passages across rice, cotton, groundnut, tomato, sugarcane and
general soil, irrigation, weather and storage practice, each written in all four
languages.

Where invented content would be dangerous, nothing was invented. Two passages
are marked `"safety": "restricted"`, and both the retriever and the prompt treat
them specially: a question about pesticide quantity routes to a passage that
**declines to give a number** and points at the product label and the local
Krishi Vigyan Kendra instead. That path is tested in all four languages.

Replacing the corpus with real documents — ICAR, TNAU, state KVK package of
practices — needs no code change. Keep the schema and the app picks it up.

---

## Layout

```
app/src/main/
├── assets/kb/kb.json          the corpus, 4 languages per passage
├── java/app/sprout/
│   ├── core/Lang.kt           the four languages, locales, endonyms
│   ├── core/AppContainer.kt   hand-rolled DI, one file
│   ├── data/                  KnowledgeBase, Profile (DataStore)
│   ├── rag/                   Tokenizer, Bm25Retriever, CropLexicon
│   ├── llm/                   LlmEngine, MediaPipe, fallback, PromptBuilder
│   ├── voice/                 SpeechListener, Speaker (sentence streaming)
│   ├── calendar/              CropCalendar, weekly ReminderWorker
│   ├── advisor/               AdvisorViewModel — the whole loop
│   └── ui/                    theme, components, 3 screens
└── res/values{,-ta,-hi,-te}/  60 strings, complete in every language
```

27 Kotlin files, about 2,800 lines.

---

## Design notes

Typography is **Atkinson Hyperlegible**, drawn by the Braille Institute to keep
similar letterforms distinguishable at low visual acuity, with Noto Sans Tamil,
Devanagari and Telugu for the Indic scripts. Compose does not fall back across
scripts inside a font family — it renders empty boxes — so the family is chosen
per language at theme level.

Body text is 18sp rather than Material's 16, with 1.55 line height. This gets
read outdoors, at arm's length, on a scratched screen, by people who may not
read often, and Indic scripts stack vowel marks that the usual Latin leading
crowds. Every colour pair clears 7:1 contrast, the AAA threshold rather than AA,
for sunlight.

The microphone button is 140dp, nearly three times the 48dp minimum, because it
must be findable without reading a label.

Fonts are OFL licensed; see `docs/FONT-LICENSE-OFL.txt`.

---

## Known limitations

- **Not compiled.** This was written in an environment with no Android SDK, so
  it has never been through a compiler. Resource references, string keys across
  all four locales, and cross-layer symbol resolution were verified by script,
  and retrieval was verified by executing the ranking logic against the real
  corpus — but expect the first Android Studio sync to surface small fixes.
- **MediaPipe's GenAI API moves between releases.** If the builder calls in
  `MediaPipeLlmEngine.kt` do not resolve, bump `mediapipeGenai` in
  `gradle/libs.versions.toml`. The image attachment is bound reflectively
  (see `MpImageBridge`) so that a version mismatch cannot break the build.
- The crop calendar stage windows are indicative, not calibrated to any variety
  or agro-climatic zone.
- Speech recognition quality varies by handset and by language pack.
