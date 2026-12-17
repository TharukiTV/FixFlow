r"""Train a classic ML baseline (TF-IDF + logistic regression) and score it on the held-out test set.

Run from fixflow-ai-service:  .\.venv\Scripts\python.exe -m evaluation.train_baseline

Why a baseline? It shows whether the LLM is actually worth its cost and latency. If a small model
trained in under a second does as well as Gemini, Gemini is not adding value for that task.
"""
import json

from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedKFold, cross_val_score
from sklearn.pipeline import Pipeline

from evaluation.common import RANDOM_STATE, RESULTS, TARGETS, load_dataset, score, split, write_predictions


def build_model() -> Pipeline:
    return Pipeline([
        # TF-IDF: turn each report into a vector of weights. Pieces that are frequent in this
        # report but rare across all reports get high weight.
        # char_wb (2, 5) uses 2-5 letter pieces inside words, so "computer" and "computers" or
        # "leak" and "leaking" share features. Chosen over whole words (1-2 word n-grams) by
        # 5-fold cross-validation on the TRAINING set only: macro F1 0.47 vs 0.30 for category.
        # The test set was not used for this choice, so the test score stays an honest estimate.
        ("tfidf", TfidfVectorizer(analyzer="char_wb", ngram_range=(2, 5), sublinear_tf=True, lowercase=True)),
        # Logistic regression: a linear classifier that learns one weight per word per class.
        # class_weight="balanced" stops it from ignoring rare classes such as CRITICAL.
        ("clf", LogisticRegression(solver="newton-cg", max_iter=1000, class_weight="balanced", C=10)),
    ])


def top_words(model: Pipeline, count: int = 6) -> dict[str, list[str]]:
    """The words with the largest weight for each class: shows WHY the model decides."""
    words = model.named_steps["tfidf"].get_feature_names_out()
    clf = model.named_steps["clf"]
    return {label: [words[i] for i in weights.argsort()[::-1][:count]]
            for label, weights in zip(clf.classes_, clf.coef_)}


def main() -> None:
    rows = load_dataset()
    train, test = split(rows)
    print(f"Dataset: {len(rows)} reports -> {len(train)} train / {len(test)} test")

    predictions = [{"id": row["id"], "description": row["description"]} for row in test]
    summary = {}
    for target in TARGETS:
        model = build_model()
        # Train on description text only.
        model.fit([row["description"] for row in train], [row[target] for row in train])
        y_pred = model.predict([row["description"] for row in test])
        y_true = [row[target] for row in test]
        for prediction, true, pred in zip(predictions, y_true, y_pred):
            prediction[f"true_{target}"] = true
            prediction[f"pred_{target}"] = pred
        summary[target] = score("Baseline (TF-IDF + logistic regression)", target, y_true, list(y_pred))

        # Cross-validation: with only 30 test rows, one split can be lucky or unlucky.
        # 5-fold CV trains and tests 5 times on different parts of ALL data and averages the score.
        folds = StratifiedKFold(n_splits=5, shuffle=True, random_state=RANDOM_STATE)
        cv = cross_val_score(build_model(), [row["description"] for row in rows],
                             [row[target] for row in rows], cv=folds, scoring="f1_macro")
        summary[target]["cv_macro_f1_mean"] = cv.mean()
        summary[target]["cv_macro_f1_std"] = cv.std()
        print(f"5-fold cross-validation macro F1: {cv.mean():.2f} (+/- {cv.std():.2f})")

        if target == "category":
            print("\nTop words per category (what the model learned):")
            for label, words in top_words(model).items():
                print(f"  {label:<11} {', '.join(words)}")

    print("\nMistakes on the test set:")
    for row in predictions:
        if row["true_category"] != row["pred_category"] or row["true_priority"] != row["pred_priority"]:
            print(f"  #{row['id']} \"{row['description'][:70]}\"\n"
                  f"      true {row['true_category']}/{row['true_priority']}"
                  f"  predicted {row['pred_category']}/{row['pred_priority']}")

    write_predictions(RESULTS / "baseline_predictions.csv", predictions)
    (RESULTS / "baseline_summary.json").write_text(json.dumps(summary, indent=2))
    print(f"\nSaved predictions and summary to {RESULTS}")


if __name__ == "__main__":
    main()
