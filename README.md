# IR ibrido per documenti giuridici — JuriFindIT

**Titolo del lavoro (provvisorio):** *Progettazione e valutazione di un sistema di Information Retrieval ibrido basato su ricerca lessicale e semantica*.

Progetto sperimentale di tirocinio universitario finalizzato allo studio di tre strategie di ricerca su un corpus di documenti giuridici italiani:

1. **BM25 (ricerca lessicale)** — Apache Lucene e analisi del testo in italiano.
2. **Ricerca semantica** — embeddings multilingue E5 e ricerca vettoriale KNN in Lucene.
3. **Ricerca ibrida** — Reciprocal Rank Fusion (RRF) delle classifiche lessicale e semantica.

> **Domanda di ricerca:** ci sono casi in cui l'approccio lessicale ottiene risultati migliori di quello semantico?

Il progetto è un'applicazione a riga di comando (CLI) sviluppata in Java. Utilizza un encoder preaddestrato, senza addestrare un nuovo modello.

## Stato del progetto

| Componente | Stato |
| --- | --- |
| Motore Java, Gradle e CLI | Implementato |
| Indicizzazione e ricerca BM25 | Implementato |
| Ricerca semantica con embeddings E5 | Implementato |
| Fusione RRF | Implementata |
| Metriche e report per query | Implementati |
| Esportazione JuriFindIT | Implementata |
| Test ed esperimenti su Mac mini | Eseguiti |
| Valutazione su train e validation | Eseguita |
| Analisi qualitativa, verifica di riproducibilità e relazione | Da completare |

L'impostazione del lavoro è in attesa di conferma da parte del docente; il titolo definitivo della tesi è da concordare.

## Dataset

Il dataset [JuriFindIT](https://huggingface.co/datasets/jurifindit/JuriFindIT) fornisce il corpus giuridico, le domande formulate da esperti e i relativi giudizi di rilevanza (`relevant_doc_ids`).

| Dati utilizzati | Quantità |
| --- | ---: |
| Record esportati | 23.617 |
| Nodi strutturali esclusi (`file root node`) | 159 |
| Documenti indicizzati | **23.458** |
| Domande di train | 716 |
| Domande di validation | 179 |

I tre metodi sono confrontati sullo stesso corpus pulito. Le query sintetiche non fanno parte di questa analisi. Lo script di esportazione assegna ID progressivi alle domande prive di identificativo (ad esempio `train-0001`), senza alterare i giudizi di rilevanza.

## Risultati sperimentali

### Validation — 179 domande

| Metodo | Recall@5 | Recall@10 | MRR@10 | MAP@10 | nDCG@10 |
| --- | ---: | ---: | ---: | ---: | ---: |
| BM25 | 0,472 | 0,533 | 0,431 | 0,387 | 0,437 |
| Semantico E5 | 0,486 | 0,538 | 0,444 | 0,401 | 0,448 |
| **Ibrido RRF** | **0,536** | **0,591** | **0,530** | **0,480** | **0,524** |

### Train — 716 domande

| Metodo | Recall@5 | Recall@10 | MRR@10 | MAP@10 | nDCG@10 |
| --- | ---: | ---: | ---: | ---: | ---: |
| BM25 | 0,491 | 0,552 | 0,470 | 0,419 | 0,468 |
| Semantico E5 | 0,525 | 0,592 | 0,501 | 0,449 | 0,498 |
| **Ibrido RRF** | **0,569** | **0,631** | **0,551** | **0,493** | **0,543** |

### Quando BM25 supera la ricerca semantica

Confronto per singola domanda sulla base dell'**AP@10**:

| Esito | Train | Validation |
| --- | ---: | ---: |
| BM25 migliore | 171 | 44 |
| Semantico migliore | 187 | 47 |
| Parità | 358 | 88 |

Nella validation, 48 delle 88 parità corrispondono a un AP@10 pari a zero per entrambi. Avere la stessa metrica non implica necessariamente avere lo stesso ranking.

**Interpretazione:** il sistema ibrido ottiene le medie più elevate in entrambe le partizioni per tutte le metriche riportate. Il vantaggio di BM25 su alcune domande conferma l'interesse del confronto tra i due approcci, ma le cause richiedono un'analisi qualitativa. Non è stato svolto un test di significatività statistica.

I risultati completi sono disponibili nelle cartelle [results/train](results/train/) e [results/validation](results/validation/).

## Requisiti

- **Java 21** e **Gradle** (versione utilizzata: 9.9.4). Il Gradle Wrapper non è incluso.
- **Python** (ambiente sperimentale: 3.13) per esportare il dataset e generare gli embeddings.
- Connessione Internet, RAM e spazio su disco per scaricare ed elaborare dataset e modello.
- Docker Compose, facoltativo per l'esecuzione del motore Java.

## 1. Installazione e verifica iniziale

```bash
git clone https://github.com/Achille3287/ir-ibrido-jurifindit.git
cd ir-ibrido-jurifindit
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r tools/requirements.txt
gradle test
```

Su Windows, creare la venv con `py -3 -m venv .venv` e attivarla da PowerShell con `.\.venv\Scripts\Activate.ps1`.

### Prova immediata con il corpus dimostrativo

```bash
gradle run --args='index --docs data/demo/corpus.jsonl --index build/demo-index'
gradle run --args='search --index build/demo-index --query "sanzioni privacy"'
gradle run --args='evaluate --index build/demo-index --questions data/demo/questions.jsonl --output build/demo-report'
```

I cinque documenti in `data/demo/` sono inventati e servono esclusivamente a verificare la pipeline, non a produrre risultati scientifici.

## 2. Esportazione e preparazione di JuriFindIT

Con l'ambiente Python attivo, eseguire:

```bash
python tools/export_jurifindit.py --output data/jurifindit
```

File generati:

```text
data/jurifindit/
├── corpus.jsonl
├── questions-train.jsonl
└── questions-validation.jsonl
```

### Pulizia del corpus

Per riprodurre gli esperimenti, escludere i nodi strutturali contenenti `file root node`. Il filtraggio non è ancora disponibile come script autonomo nel repository:

```bash
python - <<'PY'
import json
from pathlib import Path

base = Path('data/jurifindit')
src, dst = base/'corpus.jsonl', base/'corpus-clean.jsonl'
total = removed = kept = 0

with src.open(encoding='utf-8') as fi, dst.open('w', encoding='utf-8') as fo:
    for line in fi:
        if not line.strip():
            continue
        d = json.loads(line)
        total += 1
        if 'file root node' in d.get('content', '').lower():
            removed += 1
            continue
        fo.write(json.dumps(d, ensure_ascii=False) + '\n')
        kept += 1

print('Totali:', total, 'Esclusi:', removed, 'Conservati:', kept)
PY
```

Conteggi attesi per la versione utilizzata: **23.617 / 159 / 23.458**. In caso di aggiornamenti della fonte, verificare nuovamente conteggi e ID. Negli esperimenti originali gli identificativi mancanti delle domande erano stati corretti manualmente in file `questions-*-unique.jsonl`; ora l'esportatore esegue tale correzione.

## 3. Generazione degli embeddings

Il modello `intfloat/multilingual-e5-small` produce vettori normalizzati utilizzando i prefissi `passage:` per i documenti e `query:` per le domande.

```bash
python tools/encode.py --input data/jurifindit/corpus-clean.jsonl --kind passage --output data/jurifindit/corpus-clean-vectors.jsonl --batch-size 8 --device cpu
python tools/encode.py --input data/jurifindit/questions-train.jsonl --kind query --output data/jurifindit/questions-train-vectors.jsonl --batch-size 8 --device cpu
python tools/encode.py --input data/jurifindit/questions-validation.jsonl --kind query --output data/jurifindit/questions-validation-vectors.jsonl --batch-size 8 --device cpu
```

La codifica del corpus completo può richiedere molto tempo. Documento o domanda ed embedding devono condividere lo stesso ID.

## 4. Indicizzazione e valutazione

Creare l'indice Lucene:

```bash
# Indice esclusivamente lessicale (facoltativo)
gradle run --args='index --docs data/jurifindit/corpus-clean.jsonl --index build/juri-bm25-clean'

# Indice comune per i tre approcci
gradle run --args='index --docs data/jurifindit/corpus-clean.jsonl --vectors data/jurifindit/corpus-clean-vectors.jsonl --index build/juri-hybrid-clean'
```

Eseguire il confronto su train e validation:

```bash
gradle run --args='evaluate --index build/juri-hybrid-clean --questions data/jurifindit/questions-train.jsonl --query-vectors data/jurifindit/questions-train-vectors.jsonl --output build/juri-comparison-train'
gradle run --args='evaluate --index build/juri-hybrid-clean --questions data/jurifindit/questions-validation.jsonl --query-vectors data/jurifindit/questions-validation-vectors.jsonl --output build/juri-comparison-validation'
```

| File di output | Contenuto |
| --- | --- |
| `summary.csv` | Medie delle metriche per metodo |
| `per_query.csv` | Risultati di ciascun metodo per ogni domanda |
| `lexical_better_cases.csv` | Casi in cui BM25 supera il semantico secondo **Recall@10**, non AP@10 |

### Ricerca manuale

```bash
gradle run --args='search --index build/juri-hybrid-clean --query "capitali e risorse economiche"'
```

Per utilizzare `--mode semantic` o `--mode hybrid`, occorre fornire `--query-id` e `--query-vectors`, riferiti alla stessa domanda già codificata. La CLI non genera automaticamente gli embeddings delle query libere.

## 5. Docker Compose (facoltativo)

```bash
docker compose build
docker compose run --rm ir index --docs data/demo/corpus.jsonl --index build/demo-index
docker compose run --rm ir search --index build/demo-index --query "sanzioni privacy"
```

Il container compila ed esegue il motore Java. L'esportazione del dataset e la generazione degli embeddings Python avvengono sul computer host. Gli indici del container sono persistenti in `output/`.

## 6. Struttura del progetto

```text
ir-ibrido-jurifindit/
├── src/
│   ├── main/java/it/tesi/ir/
│   │   ├── App.java                  # CLI: index, search, evaluate
│   │   ├── engine/                   # Lucene, BM25, KNN e RRF
│   │   ├── eval/                     # Metriche di valutazione
│   │   ├── io/                       # Importazione JSONL
│   │   └── model/                    # Modelli dati
│   └── test/                         # Test JUnit
├── tools/
│   ├── export_jurifindit.py           # Esportazione del dataset
│   ├── encode.py                     # Generazione embeddings
│   └── requirements.txt
├── data/demo/                        # Corpus dimostrativo
├── docs/                             # Piano e protocollo sperimentale
├── results/
│   ├── train/                        # Risultati del train
│   └── validation/                   # Risultati della validation
├── build.gradle
├── Dockerfile
└── compose.yaml
```

Il dataset reale, gli embeddings, il modello scaricato e gli indici generati localmente non sono versionati su GitHub.

## 7. Scelte metodologiche e limiti

- **BM25:** `ItalianAnalyzer` e `BM25Similarity` in Apache Lucene 10.6.1.
- **Semantico:** ricerca vettoriale KNN con similarità coseno; stesso encoder per documenti e domande.
- **Ibrido:** RRF con `k = 60`; durante la valutazione vengono recuperati 100 candidati per metodo con il cutoff predefinito. RRF combina posizioni e non somma direttamente punteggi BM25 e coseno.
- **Valutazione:** Recall@5, Recall@10, MRR@10, MAP@10 e nDCG@10, con rilevanza binaria. L'AP@10 è normalizzata per `min(R, 10)`, dove R è il numero di documenti pertinenti.
- **Partizioni:** train per lo sviluppo, validation per la valutazione; non sono stati scelti nuovi parametri in funzione dei risultati della validation.
- **Troncamento:** l'encoder E5 è configurato con un limite di 512 token. Nel corpus 3.335 documenti su 23.458 (14,22%) superano tale soglia. Tra i 2.067 documenti pertinenti distinti del train, 403 superano il limite; 182 delle 716 domande hanno almeno un pertinente lungo. Il troncamento è una possibile spiegazione di alcuni errori semantici, non una causa dimostrata.
- **Riproducibilità:** le dipendenze Python e le revisioni di dataset e modello non sono tutte bloccate. Per una riproduzione strettamente identica occorre fissarle e verificare la pipeline su un secondo computer.

Per i dettagli metodologici, consultare il [protocollo sperimentale](docs/PROTOCOLLO_SPERIMENTALE.md).

## Riferimenti

- [Dataset JuriFindIT](https://huggingface.co/datasets/jurifindit/JuriFindIT)
- [Repository di riferimento JuriFindIT](https://github.com/nikodallanoce/JuriFindIT)
- [Articolo scientifico sul dataset](https://aclanthology.org/2026.findings-eacl.221/)
- [Apache Lucene](https://lucene.apache.org/core/)
- [Modello multilingue E5](https://huggingface.co/intfloat/multilingual-e5-small)
