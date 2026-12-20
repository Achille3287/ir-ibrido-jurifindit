#!/usr/bin/env python3
"""Esporta il dataset pubblico JuriFindIT in JSONL per l'applicazione Java.

La fonte rimane Hugging Face: jurifindit/JuriFindIT.
Non inventa etichette: usa relevant_doc_ids pubblicati nel dataset.
"""
import argparse
import json
from pathlib import Path
from datasets import load_dataset


def export(rows, dest: Path, fields):
    dest.parent.mkdir(parents=True, exist_ok=True)
    with dest.open("w", encoding="utf-8") as fp:
        for n, row in enumerate(rows, start=1):
            record = {key: row.get(key) for key in fields}

            raw_id = record.get("id")

            if "question" in fields and (
                raw_id is None or str(raw_id).strip().lower() in ("", "none")
            ):
                split = dest.stem.removeprefix("questions-")
                record["id"] = f"{split}-{n:04d}"
            else:
                record["id"] = str(raw_id)
            if "relevant_doc_ids" in record:
                record["relevant_doc_ids"] = [str(x) for x in (record["relevant_doc_ids"] or [])]
            fp.write(json.dumps(record, ensure_ascii=False) + "\n")
    print(f"Esportato {dest}: {len(rows)} righe")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, default=Path("data/jurifindit"))
    args = parser.parse_args()

    repo = "jurifindit/JuriFindIT"
    corpus = load_dataset(repo, "corpus", split="corpus")
    export(corpus, args.output / "corpus.jsonl", ("id", "content", "file_name", "path"))

    questions = load_dataset(repo, "questions")
    for split, rows in questions.items():
        export(rows, args.output / f"questions-{split}.jsonl",
               ("id", "question", "relevant_doc_ids", "normative_area", "topics"))
    print("IMPORTANTE: usare train per definire le impostazioni; validation per il confronto finale.")


if __name__ == "__main__":
    main()
