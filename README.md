# TP complet
 
Microservices avec **Spring Boot / Spring Cloud** : Eureka, Config Server, OpenFeign, Resilience4j, API Gateway Zuul, Docker Compose (TP5) et CQRS / Event Sourcing avec **Axon Server** (TP6).
 
## 1. Introduction et objectifs
 
### TP5 – Configuration centralisée et conteneurisation
 
Ce TP met en place une configuration centralisée avec Spring Cloud Config, puis conteneurise toute l'architecture avec Docker Compose. Il prolonge les TP précédents : Eureka (TP2), Feign (TP3) et Resilience4j (TP4).
 
Objectifs :
 
1. Créer un **Config Server** qui centralise les fichiers de configuration.
2. Connecter `order-service` au Config Server pour qu'il récupère sa configuration au démarrage.
3. Écrire un **Dockerfile** pour chaque microservice.
4. Écrire un **docker-compose.yml** qui orchestre tous les conteneurs.
5. Démarrer l'ensemble avec `docker-compose up`.
En complément, une **API Gateway Zuul** sert de point d'entrée unique.
 
### TP6 – CQRS et Event Sourcing avec Axon
 
Ce TP ajoute le patron **CQRS** (Command Query Responsibility Segregation) avec **Event Sourcing**, à l'aide d'Axon Framework et d'Axon Server.
 
Objectifs :
 
1. Séparer l'écriture (commandes) et la lecture (requêtes) dans deux microservices.
2. Stocker les changements d'état sous forme d'événements dans Axon Server.
3. Construire une vue de lecture (projection) à partir des événements.
4. Ajouter les trois nouveaux conteneurs au même `docker-compose.yml`.
**Environnement :** Windows, VS Code, Docker Desktop, Maven (wrapper `mvnw`). Services en Java 21 / Spring Boot 3.3.5 / Spring Cloud 2023.0.3. Seule la gateway Zuul est en Java 11 / Spring Boot 2.3.12 (voir section 6).
 
## 2. Architecture
 
| Service | Port | Rôle |
| --- | --- | --- |
| `eureka-server` | 8761 | Registre des services |
| `config-server` | 8888 | Sert la configuration depuis `config-repo/` |
| `demo` | 8080 | Service exposant `/hello` |
| `order-service` | 8090 | Appelle `demo` avec Feign, protégé par Resilience4j |
| `zuul-gateway` | 8765 | Point d'entrée unique, routes vers `order-service` et `demo` |
| `axon-server` (TP6) | 8024 (dashboard), 8124 (gRPC) | Transporte commandes, événements et requêtes ; stocke les événements |
| `command-side` (TP6) | 8081 | Reçoit les commandes (écriture) |
| `query-side` (TP6) | 8082 | Répond aux requêtes (lecture) |
 
```mermaid
flowchart TD
    C[Client] -->|HTTP| Z[zuul-gateway :8765]
    Z -->|/order-service/**| O[order-service :8090]
    Z -->|/demo/**| D[demo :8080]
    O -->|Feign| D
    O -.->|configuration| CS[config-server :8888]
    Z -.->|configuration| CS
    R[(config-repo/)] --> CS
    O -.->|enregistrement| E[eureka-server :8761]
    D -.->|enregistrement| E
    Z -.->|enregistrement| E
```
 
Le client n'appelle que `zuul-gateway`, qui résout les adresses des services dans Eureka. `order-service` et `zuul-gateway` lisent leur configuration dans `config-repo/` via le Config Server.
 
Le bloc CQRS (TP6) est indépendant : `command-side` et `query-side` ne s'appellent jamais directement, ils communiquent uniquement par Axon Server.
 
```mermaid
flowchart LR
    CL[Client] -->|POST /books| CMD[command-side :8081]
    CMD -->|CreateBookCommand / BookCreatedEvent| AX[(axon-server :8124)]
    AX -->|BookCreatedEvent| Q[query-side :8082]
    CL -->|GET /books| Q
```
 
Structure du projet sur le disque :
 
![Structure du projet](images/Structure%20du%20projet.png)
 
Arborescence :
 
```
microservices-tp5/
├── docker-compose.yml
├── build-all.ps1
├── config-repo/                          dépôt de configuration (backend "native")
│   ├── order-service.properties          profil par défaut (localhost)
│   ├── order-service-docker.properties   profil "docker" (eureka-server)
│   ├── zuul-gateway.properties
│   └── zuul-gateway-docker.properties
├── eureka-server/    :8761
├── config-server/    :8888   NOUVEAU (TP5)
├── demo/             :8080
├── order-service/    :8090   bootstrap.properties NOUVEAU, application.properties vidé
├── zuul-gateway/     :8765   API Gateway (Spring Boot 2.3 / Java 11)
├── command-side/     :8081   NOUVEAU (TP6) – CQRS, côté écriture
└── query-side/       :8082   NOUVEAU (TP6) – CQRS, côté lecture
```
 
Chaque service a son `Dockerfile`.
 
## 3. Config Server et config-repo
 
Le Config Server utilise le backend **native** (fichiers locaux) ; en production, on utiliserait un dépôt Git (`spring.cloud.config.server.git.uri`).
 
```java
@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(ConfigServerApplication.class, args);
    }
}
```
 
`application.properties` :
 
```properties
server.port=8888
spring.application.name=config-server
spring.profiles.active=native
spring.cloud.config.server.native.search-locations=file:./config-repo/
eureka.client.service-url.defaultZone=http://localhost:8761/eureka/
```
 
Contenu de `config-repo/` :
 
| Fichier | Rôle |
| --- | --- |
| `order-service.properties` | Profil par défaut : port 8090, Eureka sur `localhost`, Resilience4j, Actuator |
| `order-service-docker.properties` | Profil `docker` : Eureka sur `http://eureka-server:8761/eureka/` |
| `zuul-gateway.properties` | Port 8765, routes Zuul, timeouts |
| `zuul-gateway-docker.properties` | Profil `docker` de la gateway |
 
Vérification : `http://localhost:8888/order-service/default` et `http://localhost:8888/order-service/docker`.
 
![Réponse du Config Server](images/Réponse%20du%20Config%20Server.png)
 
## 4. order-service, client du Config Server
 
1. **Dépendances** : `spring-cloud-starter-config`, et avec Spring Boot 3 aussi `spring-cloud-starter-bootstrap` (sans elle, `bootstrap.properties` est ignoré).
2. **`bootstrap.properties`**, chargé avant `application.properties` :
```properties
spring.application.name=order-service
spring.cloud.config.uri=http://localhost:8888
spring.cloud.config.fail-fast=true
```
 
3. **`application.properties` vidé** : toute propriété laissée ici aurait priorité sur celles du Config Server.
Ordre de démarrage en local : `eureka-server` (8761), `config-server` (8888), puis `order-service` (8090).
 
## 5. Conteneurisation
 
`Dockerfile` des services du TP5 (identique pour chaque service ; `openjdk:21-jre-slim` n'existe pas, on utilise `eclipse-temurin`) :
 
```dockerfile
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```
 
Points clés de `docker-compose.yml` :
 
- tous les services sont sur le réseau `microservice-network` et se joignent par leur nom (`eureka-server`, `config-server`, `axon-server`) ;
- `config-server` monte `./config-repo` sur `/app/config-repo` ;
- `depends_on` impose l'ordre de démarrage ;
- `restart: on-failure` relance `order-service` si le Config Server n'est pas prêt (`fail-fast=true`), et `command-side` / `query-side` si Axon Server n'est pas encore prêt.
**Piège de priorité** : les propriétés du Config Server écrasent les variables d'environnement. Une variable `EUREKA_CLIENT_SERVICE_URL_DEFAULTZONE` dans le compose serait remplacée par `localhost`. Solution : `SPRING_PROFILES_ACTIVE=docker`, qui charge `order-service-docker.properties`.
 
## 6. API Gateway Zuul
 
`zuul-gateway` (port 8765) route vers `order-service` et `demo` via Eureka, et lit sa configuration dans le Config Server.
 
Zuul 1 a été retiré de Spring Cloud depuis 2020 et ne fonctionne pas avec Spring Boot 3 : la gateway est donc un projet indépendant en **Spring Boot 2.3.12 / Spring Cloud Hoxton.SR12 / Java 11** (image `eclipse-temurin:11-jre`). Son remplaçant actuel est Spring Cloud Gateway.
 
```java
@SpringBootApplication
@EnableZuulProxy
public class ZuulGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(ZuulGatewayApplication.class, args);
    }
}
```
 
| URL via la gateway | Service appelé |
| --- | --- |
| `http://localhost:8765/order-service/order` | `order-service`, route `/order` |
| `http://localhost:8765/demo/hello` | `demo`, route `/hello` |
| `http://localhost:8765/actuator/routes` | liste des routes |
 
## 7. Lancer et tester (TP5)
 
Générer les JARs (dans chaque projet) puis lancer :
 
```bat
cd eureka-server && mvnw.cmd clean package -DskipTests && cd ..
cd config-server && mvnw.cmd clean package -DskipTests && cd ..
cd demo          && mvnw.cmd clean package -DskipTests && cd ..
cd order-service && mvnw.cmd clean package -DskipTests && cd ..
cd zuul-gateway  && mvnw.cmd clean package -DskipTests && cd ..
 
docker-compose up -d --build
docker-compose ps
```
docker desktop:
 
 ![docker desktop](images/docker%20desktop.png)
 
| Test | Attendu |
| --- | --- |
| `docker-compose ps` | 5 conteneurs `Up` (8 avec le TP6) |
| http://localhost:8761 | `DEMO`, `ORDER-SERVICE`, `CONFIG-SERVER`, `ZUUL-GATEWAY` enregistrés |
| http://localhost:8888/order-service/docker | propriétés servies |
| http://localhost:8090/order | `Commande créée. Réponse du service demo : Hello, Microservice!` |
| http://localhost:8765/order-service/order | même réponse via la gateway |
 
![Tableau de bord Eureka](images/Tableau%20de%20bord%20Eureka.png)
 
![Réponse de /order](images/Réponse%20de%20order.png)
 
Les trois services répondent sur leurs ports. La page « Whitelabel Error Page » (404) est normale : on a ouvert la racine `/`, où aucune route n'est définie. Les vraies routes sont `/order-service/default` (Config Server), `/hello` (demo) et `/order` (order-service).
 
![demo sur le port 8080](images/demo%20(8080).png)
 
![order-service sur le port 8090](images/order-service%20(8090).png)
 
**Disjoncteur (TP4)** : `docker-compose stop demo`, puis au moins 5 appels à `/order` → message de repli et état `OPEN` sur `http://localhost:8090/actuator/circuitbreakers`. Après `docker-compose start demo` et environ 10 secondes : `HALF_OPEN` puis `CLOSED`.
 
![Message de repli](images/Message%20de%20repli.png)
 
![Disjoncteur ouvert](images/Disjoncteur%20ouvert.png)
 
Arrêt : `docker-compose down`.
 
**Exécution locale sans Docker** (dans cet ordre) : `eureka-server` (8761), `config-server` (8888), `demo` (8080), `order-service` (8090), puis `zuul-gateway` (8765). Le Config Server cherche `file:./config-repo/` : le lancer depuis la racine du projet.
 
```bat
java -jar config-server\target\config-server-0.0.1-SNAPSHOT.jar
```
 
## 8. TP6 – CQRS et Event Sourcing avec Axon
 
### 8.1 Principe
 
- **Commande** : une demande de changement (`CreateBookCommand`), traitée par `command-side`.
- **Événement** : un fait qui s'est produit (`BookCreatedEvent`), stocké dans l'Event Store d'Axon Server.
- **Requête** : une lecture des données, traitée par `query-side` à partir d'une vue construite avec les événements.
```
Client --POST /books--> command-side (8081)
                          |  CreateBookCommand
                          v
                     BookAggregate --BookCreatedEvent--> Axon Server (Event Store)
                                                              |
                                                              v
Client <--GET /books--  query-side (8082) <-- BookProjection (@EventHandler) --> BookView (H2)
```
 
### 8.2 Axon Server
 
Image `axoniq/axonserver`.
 
| Port | Usage |
| --- | --- |
| 8024 | Dashboard web : `http://localhost:8024` |
| 8124 | gRPC : connexion des applications (`axon-server:8124` dans Docker) |
 
Sans enregistrement, cette version tourne en mode d'essai limité à 12 heures, ce qui suffit pour le TP. Si le serveur s'arrête : `docker-compose restart axon-server`.
 
### 8.3 command-side (port 8081)
 
```properties
server.port=8081
spring.application.name=command-side
axon.axonserver.servers=axon-server:8124
```
 
| Classe | Rôle |
| --- | --- |
| `CreateBookCommand` | Commande : `bookId`, `title` |
| `BookCreatedEvent` | Événement : `bookId`, `title` |
| `BookAggregate` | `@Aggregate` : `@CommandHandler` reçoit la commande et publie `BookCreatedEvent` ; `@EventSourcingHandler` met à jour l'état |
| `BookCommandController` | `POST /books` : génère un `bookId` (UUID) puis envoie la commande avec `CommandGateway` |
 
`commandGateway.send(...)` est asynchrone : la réponse HTTP revient avant la fin du traitement de la commande.
 
### 8.4 query-side (port 8082)
 
```properties
server.port=8082
spring.application.name=query-side
axon.axonserver.servers=axon-server:8124
spring.datasource.url=jdbc:h2:mem:querydb
spring.jpa.hibernate.ddl-auto=update
```
 
| Classe | Rôle |
| --- | --- |
| `BookCreatedEvent` | Même événement que côté commande (package `com.example.coreapi`) |
| `BookProjection` | `@EventHandler` : à chaque `BookCreatedEvent`, enregistre un `BookView` |
| `BookView` | Entité JPA (`bookId`, `title`) stockée dans H2 |
| `BookViewRepository` | Repository Spring Data JPA |
| `BookQueryController` | `GET /books` : retourne tous les livres |
 
La base H2 est en mémoire : la vue est perdue si `query-side` redémarre. Les événements restent dans Axon Server.
 
### 8.5 Dockerfile multi-stage et docker-compose
 
`command-side` et `query-side` compilent le projet dans Docker : pas besoin de générer le JAR avant.
 
```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests
 
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```
 
Ajout dans `docker-compose.yml` :
 
```yaml
  axon-server:
    image: axoniq/axonserver
    container_name: axon-server
    ports:
      - "8024:8024"   # Dashboard web
      - "8124:8124"   # Port gRPC pour les applications
    networks:
      - microservice-network
 
  command-side:
    build: ./command-side
    container_name: command-side
    ports:
      - "8081:8081"
    networks:
      - microservice-network
    depends_on:
      - axon-server
    restart: on-failure
 
  query-side:
    build: ./query-side
    container_name: query-side
    ports:
      - "8082:8082"
    networks:
      - microservice-network
    depends_on:
      - axon-server
    restart: on-failure
```
 
### 8.6 Lancer et tester (TP6)
 
Démarrer d'abord Axon Server, puis les deux services :
 
```bat
docker-compose up -d axon-server
docker-compose up -d --build command-side query-side
docker-compose ps
```
 
1. Ouvrir `http://localhost:8024` : le dashboard Axon Server s'affiche, et **Overview** liste `command-side` et `query-side`.
   
   ![Dashboard Axon Server](images/axon-dashboard.png)
   
2. Créer un livre (PowerShell) :
```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8081/books `
  -ContentType "application/json" -Body '{"title":"Clean Architecture"}'
```
 
   Réponse : `Commande envoyee pour le livre : Clean Architecture`.
3. Lire les livres :
 
```bat
curl.exe http://localhost:8082/books
```
 
4. Dans Axon Server, **Event Store > Search** montre l'événement `com.example.coreapi.BookCreatedEvent`, et **Overview > Commands** montre `com.example.coreapi.CreateBookCommand`.
| Test | Attendu |
| --- | --- |
| `http://localhost:8024` | Dashboard Axon Server |
| `POST http://localhost:8081/books` | Commande envoyée |
| `GET http://localhost:8082/books` | Le livre créé apparaît |
| Event Store > Search | `BookCreatedEvent` présent |
 
Logs utiles : `docker-compose logs --tail=50 axon-server` (ou `command-side`, `query-side`).
 
## 9. Difficultés rencontrées et solutions
 
| Problème | Cause | Solution |
| --- | --- | --- |
| `openjdk:21-jre-slim` introuvable | l'image n'existe pas | `eclipse-temurin:21-jre` |
| `bootstrap.properties` ignoré | Spring Boot 3 ne le charge plus par défaut | `spring-cloud-starter-bootstrap` |
| `order-service` garde l'URL Eureka `localhost` dans Docker | le Config Server a priorité sur les variables d'environnement | profil `docker` |
| `package org.junit.jupiter.api does not exist` | ancien `pom.xml` sans `spring-boot-starter-test` ; `-DskipTests` saute l'exécution mais pas la compilation des tests | `pom.xml` alignés sur Spring Boot 3.3.5 |
| `mvnw` introuvable | wrapper absent de certains projets | copie de `.mvn` et `mvnw.cmd` |
| Maven dans Docker sans Internet | proxy de Docker Desktop non pris en compte | wrapper Maven local |
| `lstat /target: no such file or directory` | JARs non générés (`COPY target/*.jar`) | `mvnw.cmd clean package -DskipTests`, ou Dockerfile multi-stage (TP6) |
| `container name ... already in use` | conteneurs d'un essai précédent | `docker rm -f eureka-server config-server demo order-service` |
| Whitelabel Error Page (404) | racine `/` sans route | tester `/hello`, `/order`, `/order-service/default` |
| Zuul incompatible avec Spring Boot 3 | Zuul 1 retiré de Spring Cloud 2020+ | gateway séparée en Spring Boot 2.3.12 / Java 11 |
| `'FROM' n'est pas reconnu` (TP6) | les lignes du Dockerfile ont été tapées dans le terminal | les enregistrer dans le fichier `Dockerfile` |
| `UnknownHostException: axon-server` (TP6) | `axon-server` n'était pas démarré quand `command-side` s'est lancé | démarrer `axon-server` en premier, puis `docker-compose restart command-side query-side` |
| `axon-server` en `Exited (255)` (TP6) | arrêt brutal du conteneur (Docker Desktop arrêté, mise en veille) | `docker-compose up -d axon-server` |
| Bandeau « Running in unregistered mode » (TP6) | Axon Server sans licence : essai de 12 h | suffisant pour le TP ; sinon `docker-compose restart axon-server` |
 
## 10. Conclusion
 
**TP5.** La configuration d'`order-service` est centralisée dans le Config Server, et toute l'architecture (Eureka, Config Server, `demo`, `order-service`, Zuul) démarre avec `docker-compose up -d --build`.
 
**TP6.** L'architecture est étendue avec le patron CQRS : `command-side` écrit (commandes et événements), `query-side` lit (vue H2 construite à partir des événements), et Axon Server relie les deux et conserve l'historique des événements.
 
À retenir : la configuration vit dans `config-repo/` ; les propriétés du Config Server l'emportent sur les variables d'environnement (d'où le profil `docker`) ; les conteneurs se joignent par leur nom de service et jamais par `localhost` ; en CQRS, l'écriture et la lecture sont séparées et la vue de lecture est mise à jour par les événements. En production, le backend *native* serait remplacé par un dépôt Git, Zuul par Spring Cloud Gateway, et la base H2 par une vraie base de données.
 
