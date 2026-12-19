package it.tesi.ir.io;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.tesi.ir.model.LegalDocument;
import it.tesi.ir.model.Question;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Legge JSONL nel formato esportato da tools/export_jurifindit.py. */
public final class Jsonl {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private Jsonl() {}

    public static List<LegalDocument> documents(Path input) throws IOException {
        List<LegalDocument> output = new ArrayList<>();
        for (JsonNode node : readNodes(input)) {
            String id = mandatory(node, "id");
            String text = mandatory(node, "content");
            output.add(new LegalDocument(id, text, optional(node, "file_name"), optional(node, "path")));
        }
        if (output.isEmpty()) throw new IllegalArgumentException("Corpus vuoto: " + input);
        return output;
    }

    public static List<Question> questions(Path input) throws IOException {
        List<Question> output = new ArrayList<>();
        for (JsonNode node : readNodes(input)) {
            String id = mandatory(node, "id");
            String text = mandatory(node, "question");
            JsonNode relevant = node.path("relevant_doc_ids");
            if (!relevant.isArray()) throw new IllegalArgumentException("relevant_doc_ids non è una lista, query " + id);
            Set<String> ids = new HashSet<>();
            for (JsonNode docId : relevant) ids.add(docId.asText());
            output.add(new Question(id, text, Set.copyOf(ids)));
        }
        if (output.isEmpty()) throw new IllegalArgumentException("Nessuna query: " + input);
        return output;
    }

    public static Map<String, float[]> vectors(Path input) throws IOException {
        Map<String, float[]> output = new HashMap<>();
        int dimension = -1;
        for (JsonNode node : readNodes(input)) {
            String id = mandatory(node, "id");
            JsonNode array = node.path("vector");
            if (!array.isArray() || array.size() == 0) throw new IllegalArgumentException("Vettore assente: " + id);
            float[] vector = new float[array.size()];
            for (int i = 0; i < vector.length; i++) {
                if (!array.get(i).isNumber()) throw new IllegalArgumentException("Elemento non numerico: " + id);
                vector[i] = (float) array.get(i).asDouble();
                if (!Float.isFinite(vector[i])) throw new IllegalArgumentException("Vettore non finito: " + id);
            }
            if (dimension == -1) dimension = vector.length;
            if (vector.length != dimension) throw new IllegalArgumentException("Dimensioni embedding incoerenti: " + id);
            if (output.put(id, vector) != null) throw new IllegalArgumentException("ID vettore duplicato: " + id);
        }
        if (output.isEmpty()) throw new IllegalArgumentException("File embeddings vuoto: " + input);
        return output;
    }

    private static List<JsonNode> readNodes(Path input) throws IOException {
        if (!Files.isRegularFile(input)) throw new IllegalArgumentException("File non trovato: " + input);
        List<JsonNode> output = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(input, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) continue;
                try {
                    output.add(MAPPER.readTree(line));
                } catch (IOException e) {
                    throw new IOException("JSON non valido alla riga " + lineNumber + " di " + input, e);
                }
            }
        }
        return output;
    }

    private static String mandatory(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull() || value.asText().isBlank())
            throw new IllegalArgumentException("Campo richiesto mancante: " + key);
        return value.asText();
    }

    private static String optional(JsonNode node, String key) {
        return node.path(key).asText("");
    }
}
