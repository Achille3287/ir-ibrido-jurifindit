#!/usr/bin/env python3
"""Calcola embeddings REALI di documenti o query e li esporta in JSONL.

Modello default: intfloat/multilingual-e5-small.
NOTA: E5 usa prefissi distinti 'passage:' per articoli e 'query:' per domande.
Occorre usare lo STESSO modello per entrambi i file.
"""
import argparse
import json
from pathlib import Path
from sentence_transformers import SentenceTransformer


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--kind", choices=("passage", "query"), required=True)
    parser.add_argument("--model", default="intfloat/multilingual-e5-small")
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--device", default=None, help="cpu, cuda, mps; default autodetect")
    args = parser.parse_args()
    if args.batch_size < 1:
        parser.error("--batch-size dev'essere positivo")

    text_field = "content" if args.kind == "passage" else "question"
    ids, texts = [], []
    with args.input.open(encoding="utf-8") as f:
        for n, line in enumerate(f, 1):
            if not line.strip():
                continue
            row = json.loads(line)
            ids.append(str(row["id"]))
            texts.append(f"{args.kind}: {row[text_field]}")
    if not ids:
        parser.error("File vuoto: " + str(args.input))

    model = SentenceTransformer(args.model, device=args.device)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8") as f:
        for offset in range(0, len(texts), args.batch_size):
            batch = texts[offset : offset + args.batch_size]
            vectors = model.encode(batch, batch_size=args.batch_size,
                                   normalize_embeddings=True, show_progress_bar=False)
            for id_, vector in zip(ids[offset: offset + len(batch)], vectors):
                f.write(json.dumps({"id": id_, "vector": vector.tolist()}, ensure_ascii=False) + "\n")
            print(f"Codificati {min(offset+args.batch_size,len(texts))}/{len(texts)}", end="\r", flush=True)
    print(f"\nSalvati {len(ids)} embeddings in {args.output}")
    print("Fonte modello:", args.model)


if __name__ == "__main__":
    main()
