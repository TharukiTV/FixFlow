"""Shared helpers: load the labelled dataset, make one fixed train/test split, and score predictions.

Every model (baseline and Gemini) is scored on the SAME test rows, so the comparison is fair.
"""
import csv
from pathlib import Path

from sklearn.metrics import accuracy_score, classification_report, confusion_matrix, f1_score
from sklearn.model_selection import train_test_split

HERE = Path(__file__).parent
DATASET = HERE / "dataset.csv"
RESULTS = HERE / "results"

CATEGORIES = ["IT", "PLUMBING", "ELECTRICAL", "FURNITURE", "SAFETY", "GENERAL"]
PRIORITIES = ["LOW", "MEDIUM", "HIGH", "CRITICAL", "UNASSESSED"]
TARGETS = {"category": CATEGORIES, "priority": PRIORITIES}

# Fixed seed: the split is identical every run, so results are reproducible.
RANDOM_STATE = 42
TEST_SIZE = 0.2


def load_dataset() -> list[dict]:
    with DATASET.open(encoding="utf-8", newline="") as file:
        rows = list(csv.DictReader(file))
    for row in rows:
        assert row["category"] in CATEGORIES, f"Bad category in row {row['id']}"
        assert row["priority"] in PRIORITIES, f"Bad priority in row {row['id']}"
    return rows


def split(rows: list[dict]) -> tuple[list[dict], list[dict]]:
    """80% train / 20% test, stratified so each category keeps the same share in both parts."""
    return train_test_split(rows, test_size=TEST_SIZE, random_state=RANDOM_STATE,
                            stratify=[row["category"] for row in rows])


def score(name: str, target: str, y_true: list[str], y_pred: list[str]) -> dict:
    """Print accuracy, per-class precision/recall/F1 and the confusion matrix; return summary numbers."""
    labels = TARGETS[target]
    # Predictions outside the label set (e.g. "ERROR" when Gemini failed) count as wrong.
    present = [label for label in labels if label in y_true or label in y_pred]
    print(f"\n=== {name}: {target} ({len(y_true)} test reports) ===")
    print(classification_report(y_true, y_pred, labels=present, zero_division=0))
    print("Confusion matrix (rows = true label, columns = predicted label):")
    width = max(len(label) for label in present) + 2
    print(" " * width + "".join(label[:6].rjust(8) for label in present))
    for label, counts in zip(present, confusion_matrix(y_true, y_pred, labels=present)):
        print(label.ljust(width) + "".join(str(count).rjust(8) for count in counts))
    summary = {
        "accuracy": accuracy_score(y_true, y_pred),
        "macro_f1": f1_score(y_true, y_pred, labels=present, average="macro", zero_division=0),
    }
    if target == "priority":
        # Missing a CRITICAL report is the most costly mistake, so track its recall on its own.
        critical = [pred for true, pred in zip(y_true, y_pred) if true == "CRITICAL"]
        summary["critical_recall"] = (sum(p == "CRITICAL" for p in critical) / len(critical)) if critical else None
    return summary


def write_predictions(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)


def read_predictions(path: Path) -> list[dict]:
    if not path.exists():
        return []
    with path.open(encoding="utf-8", newline="") as file:
        return list(csv.DictReader(file))
