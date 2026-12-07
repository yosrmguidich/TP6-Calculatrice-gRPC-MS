package com.exemple.historique.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

// TP6 : client OpenFeign du TP4/TP5, conserve mais INUTILISE (remplace par CalculGrpcClient,
// voir question D.3 du TP6).
// "calcul-service" = nom Eureka du service : OpenFeign + LoadBalancer
// repartissent les appels entre les instances (8081, 8083)
@FeignClient(name = "calcul-service")
public interface CalculClient {

    // calcul-service repond en texte brut (ex. "10" ou "5.0") ;
    // une reponse 400 leve feign.FeignException.BadRequest
    @GetMapping("/calcul/{operateur}")
    String calculer(@PathVariable("operateur") String operateur,
                    @RequestParam("a") int a,
                    @RequestParam("b") int b);
}
