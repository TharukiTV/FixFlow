r"""Score every saved prediction file on the same test set and print a side-by-side table.

Run from fixflow-ai-service:  .\.venv\Scripts\python.exe -m evaluation.compare
Needs no API key: it only reads the CSV files in evaluation/results.
"""
from statistics import mean, median

from evaluation.common import RESULTS, TARGETS, read_predictions, score

MODELS = {
    "Baseline (TF-IDF + LR)": RESULTS / "baseline_predictions.csv",
    "Gemini (FixFlow prompt)": RESULTS / "gemini_predictions.csv",
}


def main() -> None:
    table = {}
    for name, path in MODELS.items():
        rows = read_predictions(path)
        if not rows:
            print(f"(No predictions yet for {name}: {path.name} is missing.)")
            continue
        table[name] = {target: score(name, target, [r[f"true_{target}"] for r in rows],
                                     [r[f"pred_{target}"] for r in rows]) for target in TARGETS}
        if "seconds" in rows[0]:
            times = [float(r["seconds"]) for r in rows]
            failures = sum(r["pred_category"] == "ERROR" for r in rows)
            table[name]["latency"] = f"median {median(times):.1f}s, mean {mean(times):.1f}s"
            table[name]["failures"] = failures

    print("\n" + "=" * 72)
    print(f"{'Model':<26}{'Cat acc':>9}{'Cat F1':>8}{'Pri acc':>9}{'Pri F1':>8}{'CRIT recall':>13}")
    for name, result in table.items():
        cat, pri = result["category"], result["priority"]
        critical = "n/a" if pri["critical_recall"] is None else f"{pri['critical_recall']:.0%}"
        print(f"{name:<26}{cat['accuracy']:>9.0%}{cat['macro_f1']:>8.2f}"
              f"{pri['accuracy']:>9.0%}{pri['macro_f1']:>8.2f}{critical:>13}")
    for name, result in table.items():
        if "latency" in result:
            print(f"{name}: latency {result['latency']}; failed calls {result['failures']}")


if __name__ == "__main__":
    main()
