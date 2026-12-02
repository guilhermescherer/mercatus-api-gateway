# mercatus-api-gateway

Ponto de entrada único da plataforma Mercatus. Recebe as requisições dos clientes, encaminha cada recurso ao serviço dono dele e dá a cada requisição um correlation id de origem confiável.

## Funcionalidades

- Rotas por recurso, com o mesmo caminho público dos serviços:

  | Caminho | Serviço |
  |---|---|
  | `/api/v1/categories/**`, `/api/v1/products/**`, `/api/v1/skus/**` | Catalog |
  | `/api/v1/customers/**` | Customer |
  | `/api/v1/stock/**`, `/api/v1/reservations/**` | Inventory |
  | `/api/v1/orders/**` | Order |

- Método, query string, corpo e headers (inclusive `Authorization`) chegam ao serviço como foram enviados; status e corpo do serviço voltam inalterados.
- `X-Correlation-Id`: um valor recebido é mantido se tiver até 64 caracteres `[A-Za-z0-9-]`; caso contrário o gateway gera um UUID. O valor segue para o serviço e volta na resposta, inclusive nas respostas de erro do próprio gateway.
- Uma linha de log de acesso por requisição (método, caminho, status, duração e correlation id), sem token, query nem corpo.
- Autenticação na borda: toda rota em `/api/v1/**` exige um JWT válido emitido pelo Keycloak (assinatura, issuer, validade e audience: o claim `aud` precisa conter `api-gateway`). Sem token, com token inválido ou com token emitido só para serviços internos (como o de client credentials de um serviço), a resposta é `401` e o serviço nem é chamado. Papéis e dono do dado não são avaliados aqui: os serviços recebem o mesmo token e continuam validando tudo.
- Erros do próprio gateway em Problem Details: `401` sem token válido, `503` Keycloak fora do ar ao validar o token, `404` sem rota, `503` serviço fora do ar, `504` serviço sem responder no prazo.

## Stack

- Java 25, Spring Boot 4.1, via `mercatus-parent:1.0.0`
- Spring Cloud Gateway 5.0 (variante WebFlux, reativa, sobre Netty), Spring Cloud 2025.1
- Spring Security reativo (OAuth2 Resource Server, JWT)
- JUnit Jupiter 6; os testes de integração usam serviços falsos em memória e não precisam de Docker

## Estrutura

O gateway não tem domínio nem banco: não há regra de negócio para isolar em camadas.

```
src/main/java/com/mercatus/gateway/
├── GatewayApplication.java
├── config/  # segurança: JWT na borda e respostas 401/503
└── web/     # correlation id, log de acesso e erros da borda
```

As rotas ficam em `application.yml`.

## Configuração

Pré-requisitos: JDK 25 e Maven 3.9+. O parent `com.mercatus:mercatus-parent:1.0.0` deve estar instalado localmente ou acessível no GitHub Packages (acrescente `-s .mvn/settings.xml` com `MAVEN_USERNAME` e `MAVEN_PASSWORD`).

| Variável | Descrição | Padrão |
|---|---|---|
| `CATALOG_URL` | Endereço do Catalog | `http://localhost:8081` |
| `CUSTOMER_URL` | Endereço do Customer | `http://localhost:8082` |
| `INVENTORY_URL` | Endereço do Inventory | `http://localhost:8083` |
| `ORDER_URL` | Endereço do Order | `http://localhost:8084` |
| `GATEWAY_CONNECT_TIMEOUT_MS` | Prazo para abrir conexão com um serviço, em ms | `2000` |
| `GATEWAY_RESPONSE_TIMEOUT` | Prazo para o serviço responder | `10s` |
| `MERCATUS_ISSUER_URI` | Issuer dos tokens JWT (realm do Keycloak) | `http://localhost:8180/realms/mercatus` |
| `MERCATUS_AUDIENCE` | Valor que o claim `aud` do token precisa conter | `api-gateway` |
| `SERVER_PORT` | Porta HTTP | `8080` |

### Rodar localmente

Com o Keycloak e os serviços nas portas padrão acima:

```bash
mvn spring-boot:run
```

- Health: http://localhost:8080/actuator/health
- Exemplo: `curl -i http://localhost:8080/api/v1/orders/<id> -H "Authorization: Bearer <token>"`

### Testes

```bash
mvn verify
```
