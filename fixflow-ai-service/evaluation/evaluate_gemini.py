r"""Run FixFlow's real Gemini classifier on the same test set as the baseline and score it.

Run from fixflow-ai-service:  .\evaluation\run_gemini_eval.ps1   (prompts for the API key)

It calls the exact function the app uses (app.gemini.analyze_with_gemini), with the same prompt
and JSON schema, so the numbers describe the real product. Each answer is saved immediately; if
the quota runs out, rerunning skips reports that already have an answer.
"""
import asyncio
import os
import time

from fastapi import HTTPException

from app.gemini import analyze_with_gemini
from evaluation.common import RESULTS, load_dataset, read_predictions, split, write_predictions
from evaluation.compare import main as compare

OUTPUT = RESULTS / "gemini_predictions.csv"
SECONDS_BETWEEN_CALLS = 4  # stay under free-tier requests-per-minute limits


async def main() -> None:
    if not os.getenv("GEMINI_API_KEY", "").strip():
        raise SystemExit("GEMINI_API_KEY is not set. Run .\\evaluation\\run_gemini_eval.ps1")
    _, test = split(load_dataset())
    done = {row["id"]: row for row in read_predictions(OUTPUT) if row["pred_category"] != "ERROR"}
    results = []
    for number, row in enumerate(test, start=1):
        if row["id"] in done:
            results.append(done[row["id"]])
            continue
        started = time.perf_counter()
        try:
            suggestion = await analyze_with_gemini({"description": row["description"], "location": row["location"]})
            category, priority, error = suggestion.category, suggestion.priority, ""
        except HTTPException as failure:
            # A failure counts as a wrong answer in the metrics; it is not silently dropped.
            category, priority, error = "ERROR", "ERROR", str(failure.detail)
        seconds = time.perf_counter() - started
        results.append({"id": row["id"], "description": row["description"],
                        "true_category": row["category"], "pred_category": category,
                        "true_priority": row["priority"], "pred_priority": priority,
                        "seconds": f"{seconds:.2f}", "error": error})
        write_predictions(OUTPUT, results)
        print(f"[{number}/{len(test)}] #{row['id']} -> {category}/{priority} ({seconds:.1f}s) {error}")
        if "quota" in error.lower():
            raise SystemExit("Quota reached. Rerun later; finished answers are saved.")
        await asyncio.sleep(SECONDS_BETWEEN_CALLS)
    compare()


if __name__ == "__main__":
    asyncio.run(main())
