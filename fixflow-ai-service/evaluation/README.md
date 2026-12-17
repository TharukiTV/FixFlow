# AI evaluation

This folder measures how well FixFlow's ticket classification works, and compares Gemini with a small model trained locally.

## Questions it answers

1. How accurate is the Gemini category and priority suggestion?
2. Does Gemini actually beat a cheap model trained in under a second? If it doesn't, the LLM isn't worth its cost and latency for this task.
3. How often does the system miss a **CRITICAL** report? This is the most costly mistake.

## Method

| Step | What happens |
| --- | --- |
| Dataset | [dataset.csv](dataset.csv): 150 maintenance reports labelled with a category (6 classes, 25 each) and a priority (5 classes). Labels follow the priority rules in the Gemini prompt. The set includes hard cases such as negation ("no sparks noticed"), vague reports ("Not working."), and issues that fit more than one category (water leaking onto an electrical panel). |
| Split | A stratified 80/20 split (120 train / 30 test) with a fixed seed, so it's the same every run. Both models are scored on the **same 30 test reports**. |
| Baseline | TF-IDF on character n-grams + logistic regression ([train_baseline.py](train_baseline.py)). Feature type chosen by 5-fold cross-validation on the training set only. |
| Gemini | The app's real `analyze_with_gemini` function, prompt and JSON schema ([evaluate_gemini.py](evaluate_gemini.py)). A failed call counts as a wrong answer. |
| Metrics | Accuracy, per-class precision/recall/F1, macro F1, confusion matrix, CRITICAL recall, latency. |

## Run it

From `fixflow-ai-service`:

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
.\.venv\Scripts\python.exe -m evaluation.train_baseline   # trains + scores the baseline (no API key)
.\evaluation\run_gemini_eval.ps1                          # 30 Gemini calls, about 3 minutes; prompts for the key
.\.venv\Scripts\python.exe -m evaluation.compare          # side-by-side table from saved results
```

Gemini answers are saved to `results/gemini_predictions.csv` as they arrive. If the quota runs out, rerun the script and it continues where it stopped.

## Results

### Baseline (TF-IDF character n-grams + logistic regression)

| Task | Test accuracy | Test macro F1 | 5-fold CV macro F1 | CRITICAL recall |
| --- | --- | --- | --- | --- |
| Category | 57% | 0.58 | 0.46 ± 0.08 | n/a |
| Priority | 37% | 0.31 | 0.21 ± 0.04 | 0% (0 of 1) |

Random guessing would give about 17% for category (1 in 6) and 20% for priority.

### Gemini

_Not run yet. Run `.\evaluation\run_gemini_eval.ps1` and copy the table that `compare` prints here._

## What the results mean

- **The baseline beats random guessing on category but is weak overall.** With only 120 training examples, many test words never appeared in training. For example, the model can't know that "faucet" relates to "tap" unless it has seen both. Character n-grams help a little, because "computer" and "computers" share pieces, but they don't capture meaning.
- **Priority is much harder than category.** Urgency depends on context, not keywords: "Socket cover is cracked **but the socket still works**" vs "Burning smell and smoke from the wall socket." Both mention "socket". A word-weight model can't reason about that, which is why an LLM is a better fit for priority.
- **CRITICAL recall is the key safety number.** A missed fire report is far worse than a false alarm. The test set contains only one CRITICAL report, so this number is very uncertain. More CRITICAL examples are needed before trusting it.
- **Feature choice used cross-validation, not the test set.** Choosing settings by looking at test scores would make the test score optimistic, which is a form of overfitting to the test set.

## Limitations

- **Small dataset.** 150 rows and 30 test rows: one test report changes accuracy by 3.3 percentage points. The cross-validation spread (± 0.08) shows how much results move.
- **Labels written by one person.** Priority especially is subjective. A better approach is to have two people label the data and measure how often they agree.
- **Synthetic reports.** Real tickets are messier (typos, several issues in one report). FixFlow already stores the original AI suggestion next to the admin's reviewed decision, so real admin corrections could become the next, larger test set.

## Next steps

1. Use admin reviews as labelled data and track agreement between the AI and the admins over time.
2. Add an embedding-based classifier (sentence embeddings + logistic regression). It understands meaning, so it should handle "faucet"/"tap", and it's cheaper than calling an LLM for every ticket.
3. Run this evaluation automatically whenever the prompt changes, so a prompt edit that hurts accuracy is caught before release.
