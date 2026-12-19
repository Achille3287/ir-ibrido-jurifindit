# Protocollo sperimentale — IR giuridico ibrido

## Domanda di ricerca

**Ci sono casi in cui l'approccio lessicale ottiene risultati migliori?**

## Sistemi da confrontare

1. **BM25 (lessicale)**: Apache Lucene 10.6.1 con ItalianAnalyzer e BM25Similarity.
2. **Embeddings (semantico)**: intfloat/multilingual-e5-small, stessa rappresentazione per tutti gli articoli e le query (prefissi E5 appropriati), ricerca vettoriale Lucene tramite similarità coseno.
3. **Ibrido**: Reciprocal Rank Fusion (RRF) dei ranking dei precedenti, k=60, profondità iniziale 100.

RRF(d) = 1/(60 + posizione_BM25(d)) + 1/(60 + posizione_semantica(d)).
Se un documento manca in una lista, non contribuisce con il relativo addendo. Il punteggio RRF non è una probabilità di rilevanza.

## Dati

Corpus: JuriFindIT, 23.458 articoli. Query: quelle **di esperti** della configurazione `questions` (train e validation). Riferimenti di rilevanza: `relevant_doc_ids` originali. Query sintetiche escluse da questa prima analisi.

Il progetto contiene **solo un corpus dimostrativo inventato**. Non chiamare i risultati demo misure scientifiche di JuriFindIT.

## Valutazione

Metriche macro-mediate su query con almeno un articolo pertinente:

- Recall@5, Recall@10 = articoli pertinenti recuperati / totale articoli pertinenti.
- MRR@10 = reciproco del rango del primo documento pertinente (0 se assente nei primi 10).
- AP@10 = somma precision@r per ogni pertinente nei primi 10 / min(n. pertinenti,10).
- nDCG@10 = DCG binario sui primi 10 / DCG ideale corrispondente.

**IMPORTANTE**: alcune implementazioni di AP@k normalizzano per il totale dei pertinenti anziché `min(R,k)`: la scelta può cambiare i valori e rende non direttamente confrontabili numeri ottenuti con convenzioni diverse. Verificare la definizione dei risultati del paper prima di riportare confronti numerici.

## Procedura corretta

1. Esportare corpus e query **expert** dal dataset ufficiale.
2. Definire analizzatore/modello/k usando train come sviluppo; non usare validation per la scelta degli iperparametri.
3. Creare gli embeddings del corpus e delle query con lo stesso modello, versionando modello e configurazioni.
4. Indexare il medesimo corpus per BM25 e vettori; nessun documento deve mancare negli embeddings.
5. Eseguire i tre modelli sulle stesse query di validation, ottenendo ranking ordinati.
6. Calcolare metriche e casi individuali in cui `BM25 Recall@10 > semantic Recall@10`.
7. **Interpretare qualitativamente** quei casi: termini giuridici esatti, numeri di articoli, sinonimi, query brevi, normative specifiche, ecc., senza dare per dimostrata un'ipotesi prima di leggere i dati.
8. Esplicitare limiti: incompletezza giudizi di rilevanza, lunghezza/troncamento dell'encoder, pesi/iperparametri scelti, hardware.

## Conclusioni ammissibili

La tesi dovrà riportare **risultati misurati**, non supposizioni. Il fatto che JuriFindIT sia disponibile pubblicamente non significa che siano stati già riprodotti risultati, né che l'ibrido sia necessariamente il sistema migliore.

## Materiale di riferimento

- https://huggingface.co/datasets/jurifindit/JuriFindIT
- https://github.com/nikodallanoce/JuriFindIT
- https://aclanthology.org/2026.findings-eacl.221/
- https://lucene.apache.org/core/
