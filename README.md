# TP6 – gRPC et Protocol Buffers : « Calculatrice » (suite du TP5)

**Étudiant(e) :** ………………………  **Filière :** MPSRCC1  **Matière :** Architecture MicroServices

## 1. Présentation
calcul-service expose, **en plus de son API REST**, un serveur gRPC (contrat `calcul.proto`, Spring gRPC). historique-service remplace son client OpenFeign par un **stub gRPC** qui trouve les instances de calcul-service dans Eureka (métadonnée `grpc.port`). La passerelle et Swagger UI ne changent pas.

| Programme | Port REST | Port gRPC | Rôle |
|---|---|---|---|
| eureka-service | 8761 | — | Annuaire |
| config-service | 9999 | — | Serveur de configuration (TP5) |
| calcul-service (instances 1 / 2) | 8081 / 8083 | 9091 / 9093 | REST + serveur gRPC |
| historique-service | 8082 | — | Client gRPC de calcul-service |
| gateway-service | 8888 | — | Passerelle REST |

**Lancement :** eureka → config → calcul 8081 → calcul 8083 (`--server.port=8083 --spring.grpc.server.port=9093`) → historique → gateway.
Génération du code : `mvn clean compile` (le plugin protobuf produit `target/generated-sources/protobuf`).

## 2. Captures des tests
![Postman : réflexion et appel Calculer](images/tp6-1.png)
*Capture 1 – Postman, `localhost:9091`, méthode `calcul.Calcul/Calculer` (réflexion), `{"operateur":"somme","a":8,"b":2}` → `0 OK`, `resultat 10`, `port 8081`.*

![Postman : INVALID_ARGUMENT](images/tp6-2.png)
*Capture 2 – Postman, `{"operateur":"racine","a":9,"b":0}` → `3 INVALID_ARGUMENT` « Erreur : Operateur inconnu ».*



## 3. Réponses aux questions

### Partie A
**A.4.1** C'est le fichier **`calcul.proto`**. Il est écrit une fois ; une incohérence (champ, méthode ou type inexistant dans le code qui utilise le stub) est détectée **à la compilation**, pas à l'exécution.
**A.4.2** Par les **métadonnées Eureka** (`eureka.instance.metadata-map.grpc.port`) lues avec `DiscoveryClient`. Sans cette information, le client utilise le port de repli 9090, où rien n'écoute : appel en échec (`UNAVAILABLE`).
**A.4.3** Non : l'API REST et la passerelle sont inchangées, gRPC est sur un autre port. Avantage : on ajoute un protocole interne sans impacter les clients existants (couplage faible, évolution indépendante).
**A.4.4** Le **port gRPC** non : il est propre à chaque instance (comme `server.port`) et reste dans le fichier local. La **ligne de métadonnée** oui : commune à toutes les instances, elle utilise `${spring.grpc.server.port}` résolu par chaque instance.

### Partie B
**B.1** Renuméroter : un ancien client lirait les champs par numéro, donc `resultat` (double) serait interprété comme `b` (int32) et inversement → valeurs fausses ou erreur de décodage. Renommer sans changer le numéro : sans effet sur le binaire (le nom ne voyage pas). Règle : ne jamais changer ni réutiliser le numéro ou le type d'un champ ; on peut renommer ou ajouter un champ avec un nouveau numéro.
**B.2** Les deux copies peuvent diverger (oubli de recopie) → erreurs à l'exécution. Solution : un module Maven `calcul-api` contenant seulement le `.proto` et le plugin, dont dépendent les deux microservices.

### Partie C
**C.1** Points communs : les deux délèguent à `Calculatrice`. Différences : format (HTTP/texte contre Protobuf binaire), erreurs (statut HTTP 400 contre statut gRPC `INVALID_ARGUMENT`), test (Swagger contre Postman). La logique n'est pas écrite dans une des deux classes pour ne pas la dupliquer ni la faire diverger. La vérification de la limite et le choix de l'opérateur seraient placés **dans `Calculatrice`** (ou un service commun).
**C.2** Le message est dans le **statut gRPC** (sa description), pas dans un corps de réponse. Le client le lit par `e.getStatus().getDescription()` sur la `StatusRuntimeException`.
**C.3** Le serveur expose le service de **réflexion** (`grpc-services`) qui décrit ses services et messages ; Postman l'interroge. En production, c'est imprudent : cela révèle l'API. On la désactive (`spring.grpc.server.reflection.enabled=false`) ou on la protège.

### Partie D
**D.1** Les appels alternent entre 8081 et 8083 (tour de rôle), comme au TP4 avec LoadBalancer. Six lignes `gRPC -> …` pour six appels ; **deux** canaux créés (un par adresse `:9091` et `:9093`).
**D.2** La clé `grpc.prt` n'existe pas : la valeur de repli `9090` est utilisée, rien n'écoute dessus → `StatusRuntimeException` `UNAVAILABLE` → **503** « calcul-service injoignable (gRPC UNAVAILABLE) ».
**D.3** Ont changé : l'attribut et l'import (`CalculClient` → `CalculGrpcClient`, `FeignException` → `StatusRuntimeException`) et la méthode privée `calculer`. La conversion `Double.parseDouble` a disparu : le résultat est un `double` typé dans le message Protobuf, plus un texte.
**D.4** (1) Réessayer sur une autre instance quand le code est `UNAVAILABLE`. (2) Activer le contrôle de santé côté client (`spring.grpc.client.channels.<nom>.health.enabled`). Au TP4, LoadBalancer travaillait sur sa liste d'instances en cache avec la même fenêtre de retard et pouvait réessayer sur une autre instance selon sa configuration.

### Partie E
**E.1** Non : la passerelle route du HTTP classique, pas du gRPC (HTTP/2 + trailers). Il faudrait un proxy compatible, **Envoy** (ou un proxy gRPC-Web pour un navigateur) devant calcul-service.
**E.2** `@Value` + `@RefreshScope` : lu à la (re)création du bean après refresh ; `Environment` : relu **à chaque appel**. Seule la lecture dans l'`Environment` convient à un bean qui ne doit pas être enveloppé dans un proxy. Inconvénient : coût de résolution de la propriété à chaque appel quand il y en a des milliers par seconde.
**E.3** REST direct : client = Swagger ou passerelle, contrat = OpenAPI/annotations, adresse = URL de la passerelle. REST + OpenFeign (remplacé) : client = historique-service, contrat = interface `@FeignClient`, adresse = Eureka (`lb://`). gRPC : client = historique-service (stub), contrat = `.proto`, adresse = `DiscoveryClient` + `grpc.port`. On supprimerait **OpenFeign** (redondant avec gRPC), en gardant REST (clients externes) et gRPC (interne).
**E.4** En REST : une requête par ligne de la table (b requêtes), ou SSE/WebSocket. Un flux **client** servirait à envoyer plusieurs opérations en un seul appel (calcul d'un cumul, import d'un lot).

### Questions de synthèse
1. Tableau A.3 → étapes : contrat B.1–B.3 ; format C.5 et D.4 ; transport C.5 ; code client D.2 ; choix de l'instance D.1 et D.4 ; ports C.3–C.4 ; erreurs C.2, C.5, D.3 ; test direct C.5 ; dépendances B.2 et D.1 ; configuration C.3 ; API REST inchangée E.1.
2. `POST :8888/historique-service/operations` : Swagger → passerelle (consulte Eureka pour HISTORIQUE-SERVICE) → historique-service (HTTP/JSON) → `CalculGrpcClient` (consulte la copie locale d'Eureka : `getInstances("calcul-service")`, lit `grpc.port`) → gRPC HTTP/2 Protobuf `CalculRequest` vers `hôte:909x` → `CalculGrpcService` → `Calculatrice` → `CalculReponse` → historique-service enregistre → `201` JSON → passerelle → Swagger.
3. Devenues erreurs de compilation : (1) faute dans le nom de la méthode/URI (la méthode `rpc` n'existe pas) ; (2) nom de champ inexistant (`getResultat` mal écrit) ; (3) type incompatible (texte à la place d'un `double`).
4. Mon tour de rôle : alterne entre les instances connues. Il ne fait **pas** : cache géré, contrôle de santé (une instance arrêtée reste choisie jusqu'à mise à jour de l'annuaire), réessais, statistiques ou pondération.
5. Eureka ne connaît que le port HTTP ; `grpc.port` donne le port gRPC de chaque instance. Deux instances sur la même machine avec le même port gRPC : « Address already in use », la seconde ne démarre pas son serveur gRPC.
6. `spring.grpc.server.port` : **fichier local** (propre à l'instance, comme `server.port`). `eureka.instance.metadata-map.grpc.port` : **dépôt Git** (commune, résolue par chaque instance). Oui, `calcul.max-operande` agit sans redémarrage : `CalculGrpcService` relit l'`Environment` à chaque appel, après `POST /actuator/refresh`.
7. Ajouter « puissance » : `Calculatrice` (méthode), `CalculController` (REST), `CalculGrpcService` (nouveau `case`), la liste `OPERATEURS` d'`OperationController`. Le `.proto` ne change pas (l'opérateur est une chaîne), donc rien n'est à régénérer ; si le `.proto` changeait, les classes de `target/generated-sources` seraient régénérées.
8. REST/JSON gardé : API publique/navigateur/clients tiers (lisible, simple à déboguer). gRPC s'impose : appels internes fréquents à faible latence, streaming, contrat strict multi-langages. Frontière : REST à l'extérieur (passerelle), gRPC entre microservices.
9. Côté serveur : `CalculGrpc.CalculImplBase` ; côté client : `CalculGrpc.CalculBlockingStub`. Toutes deux sont générées par `protoc` + `protoc-gen-grpc-java` à partir de `calcul.proto`.
10. `mvn clean package -DskipTests` à la racine, puis : `java -jar eureka-service/target/*.jar` ; `java -jar config-service/target/*.jar --spring.cloud.config.server.git.uri=file:///CHEMIN/calculatrice-config-repo` ; `java -jar calcul-service/target/*.jar` ; `java -jar calcul-service/target/*.jar --server.port=8083 --spring.grpc.server.port=9093` ; `java -jar historique-service/target/*.jar` ; `java -jar gateway-service/target/*.jar`.
11. **Pas de TLS** : écoute/interception → certificats via les SSL bundles de Spring Boot/Spring gRPC. **Pas d'authentification** : appels anonymes → Spring Security (jetons). **Réflexion activée** : API découvrable → `spring.grpc.server.reflection.enabled=false`.
12. TP4 : historique → calcul en REST/OpenFeign (HTTP/1.1, texte) ; TP6 : gRPC (HTTP/2, binaire). Ce segment interne change de protocole ; tout ce que voit le client (Swagger → passerelle → historique-service, REST/JSON) reste inchangé.
