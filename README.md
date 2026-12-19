# IR ibrido per documenti giuridici — prima versione

**Titolo del lavoro:** *Progettazione e valutazione di un sistema di Information Retrieval ibrido basato su ricerca lessicale e semantica*.

Questa è una **prima implementazione sperimentale**, non una tesi conclusa. L'obiettivo è confrontare in maniera riproducibile:

1. **BM25** (lessicale), con Apache Lucene;
2. **embeddings** (semantico), con un encoder multilingue esterno e ricerca KNN in Lucene;
3. **RRF** (ibrido), che combina le due graduatorie.

La domanda di ricerca è: **«Ci sono casi in cui l'approccio lessicale ottiene risultati migliori?»**

## Stato delle funzionalità

| Componente | Stato |
| --- | --- |
| Sorgenti Java/Gradle, CLI | Implementato |
| Indicizzazione e ricerca BM25 | Implementato |
| Ricerca semantica tramite embeddings reali importati | Implementato, richiede embeddings da generare |
| Fusione RRF | Implementata |
| Metriche e report per query | Implementati |
| Esportazione JuriFindIT | Script incluso; scarica dataset all'esecuzione |
| Addestramento encoder personalizzato | **Non previsto** |
| Validazione su JuriFindIT reale | **Non ancora eseguita** |

**Ambiente richiesto:** Java 21+, Gradle 9.9.4+, Python 3.10+ per esportazione/embeddings, oppure Docker Compose per il solo motore Java. Il progetto non include il Gradle Wrapper perché non è stato possibile generarlo nell'ambiente di preparazione: con Gradle installato puoi eseguire `gradle wrapper` e poi usare `./gradlew`.

## Verifica iniziale: cosa e cosa non e stato eseguito

- La struttura ZIP e i file del progetto sono stati ispezionati.
- Le componenti Java senza dipendenze esterne (RRF e metriche) sono state verificate localmente.
- Gli script Python sono stati sottoposti a verifica sintattica.
- **La compilazione integrale con Lucene e i test JUnit non sono stati eseguiti** in questo ambiente, che non ha Gradle, Docker o accesso alle dipendenze online. Pertanto il funzionamento integrale deve ancora essere confermato sul PC.
- Il progetto non include il Gradle Wrapper: usare Gradle installato oppure Docker Compose, con accesso a Internet al primo avvio.

## 1. Prova immediata: BM25 con documenti dimostrativi

Apri la cartella in VS Code o nel tuo IDE e apri un terminale al suo interno.

```bash
gradle test
gradle run --args='index --docs data/demo/corpus.jsonl --index build/demo-index'
gradle run --args='search --index build/demo-index --query "sanzioni privacy"'
gradle run --args='evaluate --index build/demo-index --questions data/demo/questions.jsonl --output build/demo-report'
```

Il file `data/demo/corpus.jsonl` **non è un estratto reale del Codice penale**: è composto da cinque testi inventati per verificare la pipeline.

## 2. Dataset vero JuriFindIT

Prepara un ambiente Python e installa le librerie:

```bash
python3 -m venv .venv
source .venv/bin/activate                  # macOS/Linux
python -m pip install -r tools/requirements.txt
python tools/export_jurifindit.py --output data/jurifindit
```

Su Windows, per attivare l'ambiente usa `.venv\\Scripts\\activate` da PowerShell (potrebbe essere necessario usare `Activate.ps1`).

Vengono generati:

```text
data/jurifindit/corpus.jsonl
data/jurifindit/questions-train.jsonl
data/jurifindit/questions-validation.jsonl
```

Il corpus e le associazioni query–articoli provengono direttamente dalla fonte pubblica, senza etichette inventate.

Per costruire l'indice solo lessicale:

```bash
gradle run --args='index --docs data/jurifindit/corpus.jsonl --index build/juri-bm25'
gradle run --args='evaluate --index build/juri-bm25 --questions data/jurifindit/questions-validation.jsonl --output build/bm25-report'
```

## 3. Generare embeddings semantici veri

Dopo l'installazione dei requirements Python:

```bash
python tools/encode.py --input data/jurifindit/corpus.jsonl --kind passage --output data/jurifindit/corpus-vectors.jsonl
python tools/encode.py --input data/jurifindit/questions-validation.jsonl --kind query --output data/jurifindit/query-vectors-validation.jsonl
```

Questi comandi usano `intfloat/multilingual-e5-small`, producono embeddings normalizzati e scaricano il modello al primo utilizzo. Servono RAM, spazio e connettività. Sono embeddings generati da un **modello preaddestrato autentico**, non vettori casuali o simulazioni. Usare **lo stesso modello** per articoli e query. L'encoder può troncare testi lunghi; questo limite va discusso nella tesi.

Indicizza il corpus con entrambe le rappresentazioni:

```bash
gradle run --args='index --docs data/jurifindit/corpus.jsonl --vectors data/jurifindit/corpus-vectors.jsonl --index build/juri-hybrid'
```

Confronta tutti e tre gli approcci sulle **medesime domande**:

```bash
gradle run --args='evaluate --index build/juri-hybrid --questions data/jurifindit/questions-validation.jsonl --query-vectors data/jurifindit/query-vectors-validation.jsonl --output build/juri-report'
```

Risultati generati nella cartella di output:

- `summary.csv`: medie delle metriche per i tre sistemi;
- `per_query.csv`: le misure di ogni query per ogni metodo;
- `lexical_better_cases.csv`: domande in cui BM25 ha Recall@10 maggiore del sistema semantico.

Per cercare una domanda specifica con la parte semantica, il testo di `--query` e l'ID `--query-id` devono riferirsi **alla stessa domanda codificata**:

```bash
gradle run --args='search --index build/juri-hybrid --query "Quali sanzioni per violazione della privacy?" --mode hybrid --query-id q1 --query-vectors data/jurifindit/query-vectors-validation.jsonl'
```

**L'ID `q1` qui è soltanto illustrativo** e deve essere sostituito con un ID effettivamente presente nel file di validazione; anche il testo deve coincidere con quella query. La CLI non crea automaticamente embeddings di nuove domande: usa quelli già generati. Per una query libera, creare una riga di query JSONL con un ID personalizzato, eseguire `encode.py --kind query` e usare quel file.

## 4. Docker Compose (alternativa al Gradle locale)

Se Docker è configurato:

```bash
docker compose build
docker compose run --rm ir index --docs data/demo/corpus.jsonl --index build/demo-index
docker compose run --rm ir search --index build/demo-index --query "sanzioni privacy"
```

Gli indici e i report prodotti dal container sono persistenti in `output/` sul computer. Gli strumenti Python di esportazione e generazione embeddings vanno eseguiti sul computer host; il container compila ed esegue il motore Java.

## 5. Struttura del progetto

```text
src/main/java/it/tesi/ir/
    App.java                     CLI: index, search, evaluate
    engine/LuceneEngine.java     BM25 e ricerca vettoriale
    engine/RankFusion.java      fusione RRF
    eval/Metrics.java           Recall, MRR, MAP, nDCG
    io/Jsonl.java               importazione documenti, query e vettori
    model/                      record dei dati
src/test/                      test unitari
tools/export_jurifindit.py    scarica ed esporta dataset pubblico
tools/encode.py               crea embeddings con modello E5
data/demo/                    testi inventati e query demo
docs/PROTOCOLLO_SPERIMENTALE.md
```

## 6. Scelte metodologiche

- L'analizzatore BM25 è `ItalianAnalyzer` di Lucene, che svolge l'analisi per testo italiano. La scelta dei filtri può essere verificata nella fase di sviluppo, ma non cambiata dopo aver valutato il set finale.
- I punteggi **BM25** e **coseno** non sono direttamente confrontabili per semplice somma. RRF combina **posizioni** (ranks), non punteggi originali.
- Per rendere il confronto equo, tutti i sistemi recuperano articoli dallo stesso corpus.
- Metriche implementate: Recall@5, Recall@10, MRR@10, MAP@10, nDCG@10, con rilevanza binaria. Per MAP@10 è usato il denominatore `min(R,10)`. Vedi protocollo.
- Non si addestra un encoder da zero né si implementano reti grafiche: sarebbe fuori ambito rispetto alla richiesta del relatore.
- Le query di **train** sono per lo sviluppo; quelle di **validation** per la valutazione (non ottimizzare su validation e poi affermare di aver misurato un test indipendente).
- Gli esperimenti di confronto e le analisi qualitative devono essere realmente eseguiti prima di scrivere risultati o conclusioni.

## Trasparenza sui test effettuati

In preparazione sono stati eseguiti con successo un test **Java puro** di RRF/metriche, la verifica sintattica degli script Python e il controllo del formato JSONL demo. **Non è stato possibile scaricare Gradle o Lucene in questo ambiente**: i test JUnit di integrazione inclusi nel progetto e la pipeline completa devono essere verificati sul tuo computer con `gradle test`. In particolare, questo pacchetto non contiene risultati scientifici già misurati.

## Fonti

- JuriFindIT: https://huggingface.co/datasets/jurifindit/JuriFindIT
- Codice di riferimento: https://github.com/nikodallanoce/JuriFindIT
- Articolo scientifico: https://aclanthology.org/2026.findings-eacl.221/
- Apache Lucene: https://lucene.apache.org/core/
