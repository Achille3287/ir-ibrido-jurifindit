package it.tesi.ir.engine;

import it.tesi.ir.model.Hit;
import it.tesi.ir.model.LegalDocument;
import org.apache.lucene.analysis.it.ItalianAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.KnnFloatVectorField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.VectorSimilarityFunction;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Indicizzazione e recupero tramite Apache Lucene. */
public final class LuceneEngine {
    public static final String TEXT = "content";
    public static final String VECTOR = "embedding";
    private LuceneEngine() {}

    public static void index(Path indexPath, List<LegalDocument> docs, Map<String, float[]> vectors)
            throws IOException {
        Set<String> ids = new HashSet<>();
        boolean embed = vectors != null && !vectors.isEmpty();
        if (embed && vectors.size() != docs.size())
            throw new IllegalArgumentException("Per il confronto corretto serve un embedding per OGNI articolo: "
                    + vectors.size() + " vettori per " + docs.size() + " articoli.");
        try (Directory dir = FSDirectory.open(indexPath);
             ItalianAnalyzer analyzer = new ItalianAnalyzer()) {
            IndexWriterConfig config = new IndexWriterConfig(analyzer);
            config.setOpenMode(IndexWriterConfig.OpenMode.CREATE);
            config.setSimilarity(new BM25Similarity());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                for (LegalDocument article : docs) {
                    if (!ids.add(article.id())) throw new IllegalArgumentException("Articolo duplicato: " + article.id());
                    Document doc = new Document();
                    doc.add(new StringField("id", article.id(), org.apache.lucene.document.Field.Store.YES));
                    doc.add(new TextField(TEXT, article.content(), org.apache.lucene.document.Field.Store.YES));
                    if (embed) {
                        float[] vector = vectors.get(article.id());
                        if (vector == null) throw new IllegalArgumentException("Embedding mancante per articolo: " + article.id());
                        doc.add(new KnnFloatVectorField(VECTOR, vector, VectorSimilarityFunction.COSINE));
                    }
                    writer.addDocument(doc);
                }
                writer.commit();
            }
        }
    }

    public static final class Searcher implements AutoCloseable {
        private final Directory dir;
        private final DirectoryReader reader;
        private final ItalianAnalyzer analyzer;
        private final IndexSearcher searcher;

        public Searcher(Path indexPath) throws IOException {
            this.dir = FSDirectory.open(indexPath);
            this.reader = DirectoryReader.open(dir);
            this.analyzer = new ItalianAnalyzer();
            this.searcher = new IndexSearcher(reader);
            this.searcher.setSimilarity(new BM25Similarity());
        }

        public List<Hit> bm25(String queryText, int topK) throws Exception {
            if (queryText == null || queryText.isBlank()) return List.of();
            QueryParser parser = new QueryParser(TEXT, analyzer);
            parser.setDefaultOperator(QueryParser.Operator.OR);
            Query query = parser.parse(QueryParser.escape(queryText));
            return asHits(searcher.search(query, topK));
        }

        public List<Hit> semantic(float[] vector, int topK) throws IOException {
            if (vector == null) throw new IllegalArgumentException("Embedding query mancante");
            return asHits(searcher.search(new KnnFloatVectorQuery(VECTOR, vector, topK), topK));
        }

        public boolean hasEmbeddings() {
            for (var leaf : reader.leaves()) {
                if (leaf.reader().getFieldInfos().fieldInfo(VECTOR) != null) return true;
            }
            return false;
        }

        private List<Hit> asHits(TopDocs results) throws IOException {
            List<Hit> output = new ArrayList<>();
            for (ScoreDoc hit : results.scoreDocs) {
                String id = searcher.storedFields().document(hit.doc).get("id");
                output.add(new Hit(id, hit.score));
            }
            return output;
        }

        @Override public void close() throws IOException {
            try { reader.close(); } finally {
                try { analyzer.close(); } finally { dir.close(); }
            }
        }
    }
}
