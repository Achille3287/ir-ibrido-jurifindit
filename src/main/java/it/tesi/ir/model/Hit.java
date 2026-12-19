package it.tesi.ir.model;

/** Un risultato ordinato: ID articolo e punteggio. */
public record Hit(String id, double score) {}
