# Drop
Personal expenses tracking application


## Run
Open the folder in Android Studio and press Run, or with a phone connected:

    ./gradlew installDebug

Needs Android 8.0 or newer on a 64-bit ARM device.

## Sorting
Expenses are grouped on the phone by the first step that's confident: past corrections, rules, Naive Bayes, then MiniLM.
Rules and examples live in `sort/StarterList.kt`. `./gradlew testDebugUnitTest --rerun --info` prints an accuracy report.

## Export and import
The menu at the top of the home screen saves everything to a CSV file, and reads one back. Importing only adds what's missing.
The columns are Date, Time, Type (Spent, Received, Salary or Learned), Item, Group, Amount and Currency. Time, Group and Currency can be left out.

The typeface is [Figtree](https://github.com/erikdkennedy/figtree), under the licence in `licenses/`.
The bundled model is [all-MiniLM-L6-v2](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2) (Apache 2.0).
