package it.tesi.ir.model;

import java.util.Set;

public record Question(String id, String question, Set<String> relevantDocIds) {}
