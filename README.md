Ricerca giuridica ibrida con Apache Lucene — JuriFindIT
Progetto sperimentale di tirocinio universitario. Il titolo definitivo della tesi è da concordare con il docente.

Domanda di ricerca: «Ci sono casi in cui l'approccio lessicale ottiene risultati migliori di quello semantico?»

Il progetto confronta tre approcci sullo stesso corpus di documenti giuridici italiani:

BM25 (lessicale): Apache Lucene con ItalianAnalyzer.
Ricerca semantica: embeddings del modello preaddestrato intfloat/multilingual-e5-small, ricercati con KNN in Lucene.
Ricerca ibrida: Reciprocal Rank Fusion (RRF) delle classifiche BM25 e semantica.
È un'applicazione sperimentale a riga di comando (CLI), non un sito web. Non viene addestrato alcun nuovo modello.

Stato del progetto
Il motore Java, i test, l'indicizzazione BM25, la codifica semantica, la ricerca vettoriale e la fusione RRF sono stati implementati e verificati sul Mac Mini. Sono stati eseguiti esperimenti sia sul train (716 domande) sia sulla validation (179 domande) di JuriFindIT. Rimangono da rifinire verifiche di riproducibilità, documentazione tecnica e relazione universitaria. L'impostazione è in attesa di conferma da parte del docente.

Dati
L'esportazione della versione utilizzata di JuriFindIT ha prodotto 23.617 record. Sono stati esclusi 159 nodi strutturali il cui campo content contiene file root node, ottenendo 23.458 documenti per tutti e tre gli approcci. Le domande sono 716 per il train e 179 per la validation; i giudizi di rilevanza provengono dal campo originale relevant_doc_ids.

Lo script tools/export_jurifindit.py assegna ID progressivi come train-0001 e validation-0001 alle domande con ID mancante o None, lasciando invariati i giudizi di rilevanza. Questa correzione è stata verificata su dati di prova.

Risultati sperimentali
Le metriche sono calcolate a cutoff 10 e mediate sulle domande. I valori completi sono nei file results/train/summary.csv e results/validation/summary.csv.

Train (716 domande)
Metodo	Recall@10	MRR@10	MAP@10	nDCG@10
BM25	0,552	0,470	0,419	0,468
Semantico E5	0,592	0,501	0,449	0,498
Ibrido RRF	0,631	0,551	0,493	0,543
Validation (179 domande)
Metodo	Recall@10	MRR@10	MAP@10	nDCG@10
BM25	0,533	0,431	0,387	0,437
Semantico E5	0,538	0,444	0,401	0,448
Ibrido RRF	0,591	0,530	0,480	0,524
Casi in cui BM25 supera il semantico
Confronto per domanda tramite AP@10, non Recall@10:

Esito	Train (716)	Validation (179)
BM25 migliore	171	44
Semantico migliore	187	47
Parità	358	88
Tra le 88 parità della validation, 48 hanno AP@10 pari a zero per entrambi i metodi. La parità nella metrica non implica classifiche identiche.

Interpretazione: in questi esperimenti il sistema ibrido presenta le medie migliori in tutte le metriche. BM25 supera comunque il semantico in una parte delle domande. Non è stato svolto un test di significatività statistica, e le cause dei vantaggi lessicali richiedono un'analisi qualitativa prudente.

Requisiti
Java 21 (toolchain Gradle), Gradle installato (esperimenti con Gradle 9.9.4); Gradle Wrapper non incluso.
Python con ambiente virtuale e pacchetti in tools/requirements.txt (ambiente sperimentale su Mac con Python 3.13).
Connessione Internet per scaricare JuriFindIT e il modello E5; memoria e spazio libero sufficienti per la generazione degli embeddings.
Preparazione su macOS / Linux
git clone https://github.com/Achille3287/ir-ibrido-jurifindit.git
cd ir-ibrido-jurifindit
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r tools/requirements.txt
gradle test
Su Windows, creare la venv con py -3 -m venv .venv e attivarla da PowerShell con .\.venv\Scripts\Activate.ps1.

Verifica rapida con corpus demo
gradle run --args='index --docs data/demo/corpus.jsonl --index build/demo-index'
gradle run --args='search --index build/demo-index --query "sanzioni privacy"'
gradle run --args='evaluate --index build/demo-index --questions data/demo/questions.jsonl --output build/demo-report'
I cinque documenti demo sono inventati e servono solo a verificare la pipeline.

Riprodurre gli esperimenti JuriFindIT
Eseguire i comandi dalla radice del progetto con la venv attiva. La preparazione dei 23.458 embeddings è un'elaborazione sostanziale.

1. Esportazione del dataset
python tools/export_jurifindit.py --output data/jurifindit
Produce corpus.jsonl, questions-train.jsonl e questions-validation.jsonl. La versione corrente dello script genera ID univoci per le domande senza ID. Negli esperimenti originali, prima della correzione dello script, erano stati creati manualmente questions-train-unique.jsonl e questions-validation-unique.jsonl con gli stessi ID progressivi.

2. Creazione del corpus pulito
Non è ancora presente uno script autonomo nel repository per questo filtraggio. Il comando utilizzato è:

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
Conteggi attesi per la versione utilizzata: 23.617 / 159 / 23.458. In caso di aggiornamenti della fonte, verificare di nuovo i conteggi e gli ID pertinenti.

3. Embeddings dei documenti e delle query
python tools/encode.py --input data/jurifindit/corpus-clean.jsonl --kind passage --output data/jurifindit/corpus-clean-vectors.jsonl --batch-size 8 --device cpu
python tools/encode.py --input data/jurifindit/questions-train.jsonl --kind query --output data/jurifindit/questions-train-vectors.jsonl --batch-size 8 --device cpu
python tools/encode.py --input data/jurifindit/questions-validation.jsonl --kind query --output data/jurifindit/questions-validation-vectors.jsonl --batch-size 8 --device cpu
Il modello E5 utilizza i prefissi passage: e query: e produce vettori normalizzati. L'ID di ogni embedding deve coincidere con quello della domanda o documento corrispondente.

4. Indice Lucene e valutazione
gradle run --args='index --docs data/jurifindit/corpus-clean.jsonl --index build/juri-bm25-clean'
gradle run --args='index --docs data/jurifindit/corpus-clean.jsonl --vectors data/jurifindit/corpus-clean-vectors.jsonl --index build/juri-hybrid-clean'
gradle run --args='evaluate --index build/juri-hybrid-clean --questions data/jurifindit/questions-train.jsonl --query-vectors data/jurifindit/questions-train-vectors.jsonl --output build/juri-comparison-train'
gradle run --args='evaluate --index build/juri-hybrid-clean --questions data/jurifindit/questions-validation.jsonl --query-vectors data/jurifindit/questions-validation-vectors.jsonl --output build/juri-comparison-validation'
L'output comprende summary.csv, per_query.csv, lexical_better_cases.csv. Quest'ultimo elenca i casi in cui Recall@10 BM25 > Recall@10 semantico, criterio diverso dal confronto AP@10 nelle tabelle sopra.

5. Ricerca manuale
gradle run --args='search --index build/juri-hybrid-clean --query "capitali e risorse economiche"'
Per --mode semantic o --mode hybrid occorre prima codificare la stessa query, quindi indicare --query-id e --query-vectors. La CLI non genera automaticamente gli embeddings delle query libere.

Metodo e limiti
BM25: ItalianAnalyzer e BM25Similarity in Apache Lucene 10.6.1.
Semantico: KNN vettoriale con similarità coseno; encoder intfloat/multilingual-e5-small.
Ibrido: RRF con k=60; in evaluate si recuperano 100 candidati per metodo prima della fusione.
Valutazione: Recall@5/10, MRR@10, MAP@10, nDCG@10 con rilevanza binaria. L'AP@10 è normalizzata per min(numero documenti pertinenti, 10).
Train per lo sviluppo, validation per il confronto conclusivo; non sono stati scelti nuovi parametri in funzione dei risultati della validation.
Troncamento: E5 ha un limite configurato di 512 token. Nel corpus 3.335 documenti su 23.458 (14,22%) superano tale soglia. Tra i 2.067 documenti pertinenti distinti del train, 403 superano il limite e 182 delle 716 domande hanno almeno un pertinente lungo. Il troncamento è una possibile spiegazione di alcuni errori semantici, non la causa dimostrata di tutti.
Riproducibilità: corpus reale, embeddings, modello scaricato e indici non sono versionati su GitHub (.gitignore). Dipendenze Python e revisioni dei dati/modello non sono tutte bloccate; per una riproduzione strettamente identica occorrerà fissarle e verificare il flusso su un secondo computer.
Struttura del repository
src/main/java/it/tesi/ir/       Motore Java e CLI
src/test/                       Test JUnit
tools/export_jurifindit.py      Esportazione JuriFindIT
tools/encode.py                 Generazione embeddings E5
data/demo/                      Corpus dimostrativo inventato
docs/                           Piano e protocollo sperimentale
results/train/                  Report misurati (train)
results/validation/             Report misurati (validation)
build/                          Indici e output locali, ignorati da Git
data/jurifindit/                Corpus e embeddings, ignorati da Git
Dockerfile, compose.yaml        Opzione di esecuzione Java in container
Docker Compose (facoltativo)
docker compose build
docker compose run --rm ir index --docs data/demo/corpus.jsonl --index build/demo-index
docker compose run --rm ir search --index build/demo-index --query "sanzioni privacy"
Il container esegue il motore Java, non la generazione degli embeddings Python. Gli indici del container sono persistenti in output/ sul computer.

Riferimenti
Dataset JuriFindIT: https://huggingface.co/datasets/jurifindit/JuriFindIT
Codice di riferimento: https://github.com/nikodallanoce/JuriFindIT
Articolo sul dataset: https://aclanthology.org/2026.findings-eacl.221/
Apache Lucene: https://lucene.apache.org/core/
