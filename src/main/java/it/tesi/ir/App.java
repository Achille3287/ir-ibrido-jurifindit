package it.tesi.ir;

import it.tesi.ir.engine.LuceneEngine;
import it.tesi.ir.engine.RankFusion;
import it.tesi.ir.eval.Metrics;
import it.tesi.ir.io.Jsonl;
import it.tesi.ir.model.Hit;
import it.tesi.ir.model.Question;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class App {
    private App() {}

    public static void main(String[] args) {
        try {
            if (args.length == 0) { help(); return; }
            String command = args[0];
            Map<String, String> options = parse(args);
            switch (command) {
                case "index" -> index(options);
                case "search" -> search(options);
                case "evaluate" -> evaluate(options);
                default -> { help(); throw new IllegalArgumentException("Comando sconosciuto: " + command); }
            }
        } catch (Exception e) {
            System.err.println("ERRORE: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void index(Map<String, String> o) throws IOException {
        var docs = Jsonl.documents(Path.of(required(o, "docs")));
        var embeddings = o.containsKey("vectors") ? Jsonl.vectors(Path.of(o.get("vectors"))) : null;
        Path index = Path.of(required(o, "index"));
        LuceneEngine.index(index, docs, embeddings);
        System.out.printf("Indice creato in %s: %d articoli, embeddings: %s%n",
                index, docs.size(), embeddings != null ? "SÌ" : "NO (solo BM25)");
    }

    private static void search(Map<String, String> o) throws Exception {
        Path index = Path.of(required(o, "index"));
        String query = required(o, "query");
        String mode = o.getOrDefault("mode", "bm25").toLowerCase(Locale.ROOT);
        int top = Integer.parseInt(o.getOrDefault("top", "10"));
        if (top < 1) throw new IllegalArgumentException("--top dev'essere positivo");
        try (LuceneEngine.Searcher engine = new LuceneEngine.Searcher(index)) {
            List<Hit> bm25 = engine.bm25(query, Math.max(top, 60));
            List<Hit> out;
            if (mode.equals("bm25")) {
                out = bm25;
            } else {
                if (!engine.hasEmbeddings()) throw new IllegalArgumentException("Indice senza embeddings. Esegui index --vectors ...");
                String qid = required(o, "query-id");
                Map<String,float[]> qvec = Jsonl.vectors(Path.of(required(o, "query-vectors")));
                float[] vector = qvec.get(qid);
                if (vector == null) throw new IllegalArgumentException("Vettore mancante per la query ID " + qid);
                List<Hit> semantic = engine.semantic(vector, Math.max(top, 60));
                out = switch (mode) {
                    case "semantic" -> semantic;
                    case "hybrid" -> RankFusion.rrf(bm25, semantic, 60, top);
                    default -> throw new IllegalArgumentException("mode deve essere bm25, semantic o hybrid");
                };
            }
            System.out.printf("Risultati %s per: %s%n", mode, query);
            for (int i = 0; i < Math.min(top, out.size()); i++) {
                Hit h = out.get(i);
                System.out.printf(Locale.ROOT,"%2d. %-28s score=%.5f%n", i+1, h.id(), h.score());
            }
        }
    }

    private static void evaluate(Map<String, String> o) throws Exception {
        Path index = Path.of(required(o, "index"));
        List<Question> questions = Jsonl.questions(Path.of(required(o, "questions")));
        Map<String, float[]> queryVectors = o.containsKey("query-vectors")
                ? Jsonl.vectors(Path.of(o.get("query-vectors"))) : null;
        boolean all = queryVectors != null;
        int top = Integer.parseInt(o.getOrDefault("top", "10"));
        if (top < 10) throw new IllegalArgumentException("La valutazione richiede --top almeno 10 (per @10)");
        Path output = Path.of(o.getOrDefault("output", "build/reports"));
        Files.createDirectories(output);

        Map<String, Aggregate> aggregate = new LinkedHashMap<>();
        aggregate.put("bm25", new Aggregate());
        if (all) {
            aggregate.put("semantic", new Aggregate());
            aggregate.put("hybrid", new Aggregate());
        }
        List<Case> cases = new ArrayList<>();
        int evaluated = 0, skipped = 0;
        try (LuceneEngine.Searcher engine = new LuceneEngine.Searcher(index);
             BufferedWriter metricsFile = Files.newBufferedWriter(output.resolve("per_query.csv"), StandardCharsets.UTF_8)) {
            if (all && !engine.hasEmbeddings())
                throw new IllegalArgumentException("Per valutare tre approcci ricrea l'indice con gli embeddings degli articoli");
            metricsFile.write("query_id,method,recall_at_5,recall_at_10,mrr_at_10,map_at_10,ndcg_at_10\n");
            for (Question q : questions) {
                if (q.relevantDocIds().isEmpty()) { skipped++; continue; }
                int candidates = Math.max(100, top);
                List<Hit> bm25 = engine.bm25(q.question(), candidates);
                Map<String, List<Hit>> rankings = new LinkedHashMap<>();
                rankings.put("bm25", bm25);
                if (all) {
                    float[] vec = queryVectors.get(q.id());
                    if (vec == null) throw new IllegalArgumentException("Embedding mancante per query: " + q.id());
                    List<Hit> semantic = engine.semantic(vec, candidates);
                    rankings.put("semantic", semantic);
                    rankings.put("hybrid", RankFusion.rrf(bm25, semantic, 60, candidates));
                }
                Map<String, Double> recalls = new HashMap<>();
                for (var entry : rankings.entrySet()) {
                    var at5 = Metrics.atK(entry.getValue(), q.relevantDocIds(), 5);
                    var at10 = Metrics.atK(entry.getValue(), q.relevantDocIds(), 10);
                    aggregate.get(entry.getKey()).add(at5, at10);
                    recalls.put(entry.getKey(), at10.recall());
                    metricsFile.write(csv(q.id()) + "," + entry.getKey() + ","
                            + numeric(at5.recall()) + "," + numeric(at10.recall()) + ","
                            + numeric(at10.reciprocalRank()) + "," + numeric(at10.averagePrecision()) + ","
                            + numeric(at10.ndcg()) + "\n");
                }
                if (all) cases.add(new Case(q.id(), q.question(), q.relevantDocIds().size(),
                        recalls.get("bm25"), recalls.get("semantic"), recalls.get("hybrid")));
                evaluated++;
            }
        }
        if (evaluated == 0) throw new IllegalStateException("Nessuna query con giudizi di rilevanza: impossibile produrre medie");
        try (BufferedWriter summary = Files.newBufferedWriter(output.resolve("summary.csv"), StandardCharsets.UTF_8)) {
            summary.write("method,queries,recall_at_5,recall_at_10,mrr_at_10,map_at_10,ndcg_at_10\n");
            for (var entry : aggregate.entrySet()) {
                Aggregate a = entry.getValue();
                summary.write(entry.getKey()+","+a.count+","+numeric(a.rec5/a.count)+","+numeric(a.rec10/a.count)
                        +","+numeric(a.mrr/a.count)+","+numeric(a.map/a.count)+","+numeric(a.ndcg/a.count)+"\n");
            }
        }
        if (all) {
            cases.sort(Comparator.comparingDouble(Case::delta).reversed().thenComparing(Case::id));
            try (BufferedWriter w = Files.newBufferedWriter(output.resolve("lexical_better_cases.csv"), StandardCharsets.UTF_8)) {
                w.write("query_id,question,relevant_count,bm25_recall_at_10,semantic_recall_at_10,hybrid_recall_at_10,delta_bm25_minus_semantic\n");
                for (Case c : cases) if (c.delta() > 0) {
                    w.write(csv(c.id())+","+csv(c.question())+","+c.relevantCount()+","+numeric(c.bm25())
                            +","+numeric(c.semantic())+","+numeric(c.hybrid())+","+numeric(c.delta())+"\n");
                }
            }
        }
        System.out.println("Query valutate: " + evaluated + ", senza giudizi pertinenti: " + skipped);
        System.out.println("Report in: " + output.toAbsolutePath());
        for (var entry : aggregate.entrySet()) {
            Aggregate a = entry.getValue();
            System.out.printf(Locale.ROOT,"%-10s Recall@10 %.3f | MRR@10 %.3f | MAP@10 %.3f | nDCG@10 %.3f%n",
                    entry.getKey(),a.rec10/a.count,a.mrr/a.count,a.map/a.count,a.ndcg/a.count);
        }
    }

    private static String numeric(double value) { return String.format(Locale.ROOT, "%.8f", value); }
    private static String csv(String input) { return "\"" + input.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\""; }
    private static String required(Map<String,String> opts, String key) {
        String v = opts.get(key);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("Parametro obbligatorio: --" + key);
        return v;
    }
    private static Map<String,String> parse(String[] args) {
        if ((args.length - 1) % 2 != 0) throw new IllegalArgumentException("Usa coppie --nome valore");
        Map<String,String> opts = new HashMap<>();
        for (int i = 1; i < args.length; i += 2) {
            if (!args[i].startsWith("--")) throw new IllegalArgumentException("Parametro non valido: " + args[i]);
            opts.put(args[i].substring(2), args[i+1]);
        }
        return opts;
    }
    private static void help() {
        System.out.println("""
                IR Ibrido - JuriFindIT (Java / Apache Lucene)
                COMANDI:
                  index --docs data/demo/corpus.jsonl --index build/demo-index [--vectors data/.../corpus-vectors.jsonl]
                  search --index build/demo-index --query "sanzioni privacy" [--mode bm25|semantic|hybrid --query-id q1 --query-vectors FILE]
                  evaluate --index build/demo-index --questions data/demo/questions.jsonl [--query-vectors FILE] --output build/reports
                Per dettagli leggi README.md.
                """);
    }
    private static final class Aggregate {
        int count;
        double rec5,rec10,mrr,map,ndcg;
        void add(Metrics.Scores p5, Metrics.Scores p10) {
            count++; rec5+=p5.recall(); rec10+=p10.recall(); mrr+=p10.reciprocalRank();
            map+=p10.averagePrecision(); ndcg+=p10.ndcg();
        }
    }
    private record Case(String id, String question, int relevantCount, double bm25, double semantic, double hybrid) {
        double delta() { return bm25 - semantic; }
    }
}
