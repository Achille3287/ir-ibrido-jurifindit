package it.tesi.ir.engine;

import it.tesi.ir.model.LegalDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class LuceneEngineTest {
    @TempDir Path directory;

    @Test void buildsLexicalAndVectorIndex() throws Exception {
        var docs = List.of(
                new LegalDocument("a", "sanzioni per violazione della privacy", "test", "a"),
                new LegalDocument("b", "responsabilita contrattuale", "test", "b"));
        var vectors = Map.of("a", new float[]{1f, 0f}, "b", new float[]{0f, 1f});
        LuceneEngine.index(directory.resolve("index"), docs, vectors);
        try (var searcher = new LuceneEngine.Searcher(directory.resolve("index"))) {
            assertTrue(searcher.hasEmbeddings());
            assertEquals("a", searcher.bm25("privacy", 2).getFirst().id());
            assertEquals("a", searcher.semantic(new float[]{1f, 0f}, 2).getFirst().id());
        }
    }

    @Test void requiresOneVectorForEachDocument() {
        var docs = List.of(new LegalDocument("a", "test", "", ""));
        assertThrows(IllegalArgumentException.class,
                () -> LuceneEngine.index(directory.resolve("bad"), docs,
                        Map.of("wrong", new float[]{1f,0f})));
    }
}
