import asyncio
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from fastapi import HTTPException

from app.gemini import Suggestion
from evaluation import evaluate_gemini
from evaluation.common import load_dataset, read_predictions, score, split


class EvaluationTests(unittest.TestCase):
    def test_split_is_reproducible_and_stratified(self):
        rows = load_dataset()
        train, test = split(rows)
        self.assertEqual([r["id"] for r in test], [r["id"] for r in split(rows)[1]])
        self.assertEqual(len(train) + len(test), len(rows))
        self.assertFalse({r["id"] for r in train} & {r["id"] for r in test})
        self.assertEqual({r["category"] for r in test}, {r["category"] for r in rows})

    def test_failed_calls_count_as_wrong(self):
        result = score("t", "priority", ["CRITICAL", "LOW"], ["ERROR", "LOW"])
        self.assertEqual(result["accuracy"], 0.5)
        self.assertEqual(result["critical_recall"], 0)

    def test_gemini_run_saves_answers_and_errors(self):
        calls = []

        async def fake(report):
            calls.append(report)
            if len(calls) == 2:
                raise HTTPException(503, "Gemini took too long to respond.")
            return Suggestion(category="IT", priority="LOW", summary="x")

        with tempfile.TemporaryDirectory() as folder, \
                patch.object(evaluate_gemini, "analyze_with_gemini", fake), \
                patch.object(evaluate_gemini, "OUTPUT", Path(folder) / "g.csv"), \
                patch.object(evaluate_gemini, "SECONDS_BETWEEN_CALLS", 0), \
                patch.object(evaluate_gemini, "compare", lambda: None), \
                patch.dict(os.environ, {"GEMINI_API_KEY": "test"}):
            asyncio.run(evaluate_gemini.main())
            rows = read_predictions(Path(folder) / "g.csv")
            self.assertEqual(len(rows), len(split(load_dataset())[1]))
            self.assertEqual(rows[1]["pred_category"], "ERROR")
            self.assertIn("location", calls[0])

            # A rerun retries only the failed report.
            calls.clear()
            asyncio.run(evaluate_gemini.main())
            self.assertEqual(len(calls), 1)


if __name__ == "__main__":
    unittest.main()
