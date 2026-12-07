package com.exemple.historique;

import com.exemple.historique.config.HistoriqueParams;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
@EnableConfigurationProperties(HistoriqueParams.class) // TP5 D.5
public class HistoriqueServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(HistoriqueServiceApplication.class, args);
    }
}
