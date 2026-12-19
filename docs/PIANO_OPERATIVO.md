# Piano di lavoro — tirocinio e tesi (prima ipotesi)

**14 dicembre 2026 — avvio autonomo del prototipo** sulla base delle indicazioni inviate dal relatore.

| Fase | Obiettivo | Verifica di completamento |
|---|---|---|
| 1 — Setup e baseline | Java, Gradle, Lucene, caricamento dataset, ricerca BM25 | Indicizzazione corpus, query funzionanti, Recall@k e MRR@k |
| 2 — Semantica | Generare embeddings reali con lo stesso modello per documenti e query | Recupero vettoriale su tutte le query di sviluppo |
| 3 — Ibrido | Reciprocal Rank Fusion (RRF) di BM25 e semantica | Ranking ibrido e metriche comparate |
| 4 — Analisi | Raccogliere casi in cui BM25 supera il semantico, evidenze per query | Tabelle, esempi qualitativi verificabili, grafici |
| 5 — Relazione/tesi | Formalizzare metodi, protocollo, risultati, limiti | Bozza completa e riproducibilità |

## Priorità

- Non sviluppare UI web, autenticazione, backoffice, GNN o addestramento costoso nella prima iterazione.
- Completare prima **l'esperimento scientifico**, poi eventuali miglioramenti estetici.
- Non attribuire al relatore scelte di implementazione che non ha approvato: il messaggio conferma il confronto fra tre approcci, ma il modello di embeddings, la formula RRF, l'analizzatore e le metriche restano **nostre ipotesi operative**.
- Se il professore risponde, conservare prototipo e prove già effettuate e adeguare il protocollo alle sue indicazioni.

## Stato al momento della consegna di questa versione

- Sorgenti e test scritti; test isolati Java di RRF e metriche superati.
- Download dipendenze Gradle/Lucene, build completa, unit test con Lucene e benchmark sul dataset reale **non eseguibili nell'ambiente di preparazione privo di accesso a Maven Central**: vanno svolti prima di dichiarare la pipeline verificata end-to-end.
- Nessun risultato numerico relativo a JuriFindIT è stato inventato o attribuito al prototipo.
