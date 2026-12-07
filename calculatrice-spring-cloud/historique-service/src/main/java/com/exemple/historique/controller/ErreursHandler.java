package com.exemple.historique.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Diagnostic : renvoie (et affiche en console) la cause exacte d'un corps JSON refuse
@RestControllerAdvice
public class ErreursHandler {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> corpsIllisible(HttpMessageNotReadableException e) {
        String cause = e.getMostSpecificCause().getClass().getSimpleName()
                + " : " + e.getMostSpecificCause().getMessage();
        System.out.println("[historique-service] Corps de requete illisible -> " + cause);
        return ResponseEntity.badRequest().body(Map.of("erreur", "Corps illisible : " + cause));
    }
}
