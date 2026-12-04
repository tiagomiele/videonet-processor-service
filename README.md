# videonet-processor-service

Worker que extrai os frames do vídeo com ffmpeg, gera o ZIP e publica o resultado da Saga. Faz parte da solução **VideoNet** (Hackathon Fase 5 - SOAT/FIAP), que evolui o processador de vídeos síncrono do projeto base para uma arquitetura de microsserviços com fila, persistência e notificação.

> **Documentação central da solução:** [README do videonet-video-service](https://github.com/tiagomiele/videonet-video-service#readme) (arquitetura, Saga, execução e AWS futura) e [requisitos com evidências](https://github.com/tiagomiele/videonet-video-service/blob/main/README-requisitos-obrigatorios-fase5.md).

## Papel na solução

- Consome `video.processar` com concorrência configurável, idempotência, retry e DLQ.
- Baixa o vídeo do MinIO, extrai 1 frame por segundo com ffmpeg e gera o ZIP.
- Envia o ZIP ao MinIO e publica o evento de sucesso ou erro em `video.eventos`.

## Repositórios da solução

| Repositório | Papel |
|---|---|
| [videonet-auth-service](https://github.com/tiagomiele/videonet-auth-service) | Cadastro, login (JWT) e notificação de erro por e-mail |
| [videonet-video-service](https://github.com/tiagomiele/videonet-video-service) | API de vídeos, status e orquestração da Saga |
| [videonet-processor-service](https://github.com/tiagomiele/videonet-processor-service) | Extração de frames com ffmpeg e geração do ZIP |
| [videonet-database-infra](https://github.com/tiagomiele/videonet-database-infra) | PostgreSQL, Redis, RabbitMQ, MinIO e Mailpit locais |
| [videonet-kubernetes-infra](https://github.com/tiagomiele/videonet-kubernetes-infra) | Stack completa, observabilidade e manifests Kubernetes |

## Stack

Java 21, Spring Boot 3.5, Maven, Clean Architecture (4 anéis validados com ArchUnit), Actuator + Prometheus, OpenAPI (Swagger), logs JSON com `correlationId`, JaCoCo (mínimo 80%), Spotless, SonarCloud, Trivy, Gitleaks e imagem Docker publicada no GHCR.

## Estrutura

```text
src/main/java/br/com/videonet/processor
├── domain          # entidades e regras puras (sem frameworks)
├── usecase         # casos de uso, portas (gateways) e contrato das mensagens
├── adapter         # web, persistência, mensageria e integrações
└── infrastructure  # configuração do Spring
```

## Como funciona

1. Consome `video.processar` (prefetch 1, `PROCESSOR_CONCORRENCIA` consumidores; o pico fica na fila).
2. Ignora `messageId` já processado (tabela `processor.mensagens_processadas`).
3. Publica `video.processamento.iniciado`, baixa o vídeo do bucket de vídeos e roda `ffmpeg -vf fps=1`.
4. Gera o ZIP dos PNGs e envia para `zips/<usuario>/<video>.zip` no bucket de ZIPs.
5. Publica `video.processamento.concluido` (com `objetoZip` e `quantidadeFrames`) junto com o registro do `messageId`, na mesma transação.

| Situação | Resultado |
|---|---|
| Vídeo corrompido, sem frames, tempo do ffmpeg esgotado ou arquivo ausente | `video.processamento.falhou` com o motivo, sem retry |
| MinIO, RabbitMQ ou banco fora do ar | 3 tentativas com espera crescente; depois `falhou` + comando em `video.processar.dlq` |
| JSON inválido | `video.processar.dlq` |

A pasta temporária de cada vídeo é apagada no fim, com sucesso ou erro. A métrica `videonet_processamento_seconds` (tag `resultado`) fica em `/actuator/prometheus`, com histograma (`_bucket`) para calcular p50/p95 no Prometheus.

## Variáveis de ambiente

| Variável | Padrão |
|---|---|
| `DB_HOST`, `DB_PORTA`, `DB_NOME`, `DB_USUARIO`, `DB_SENHA` | `localhost`, `5432`, `videonet`, `videonet_processor`, `local-processor-pg` |
| `RABBITMQ_HOST`, `RABBITMQ_PORTA`, `RABBITMQ_USUARIO`, `RABBITMQ_SENHA`, `RABBITMQ_VHOST` | `localhost`, `5672`, `videonet`, `local-rabbit`, `videonet` |
| `MINIO_URL`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` | `http://localhost:9000`, `videonet-app`, `local-minio-app` |
| `MINIO_BUCKET_VIDEOS`, `MINIO_BUCKET_ZIPS` | `videonet-videos`, `videonet-zips` |
| `PROCESSOR_CONCORRENCIA` | `2-4` (mínimo-máximo de consumidores) |
| `FFMPEG_EXECUTAVEL`, `FFMPEG_TIMEOUT`, `FFMPEG_FPS` | `ffmpeg`, `10m`, `1` |
| `PROCESSOR_PASTA_TRABALHO` | `<tmp>/videonet-processor` |

## Como executar (PowerShell)

Pré-requisitos: JDK 21, Docker Desktop, `ffmpeg` no PATH (os testes geram um vídeo de amostra com ele) e a stack do `videonet-database-infra` no ar para rodar o serviço.

```powershell
.\mvnw.cmd spotless:apply verify   # formata, testa e valida a cobertura
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8083"
```

Ou com Docker:

```powershell
docker build -t videonet-processor-service .
docker run --rm --network videonet -e DB_HOST=postgres -e RABBITMQ_HOST=rabbitmq -e MINIO_URL=http://minio:9000 -p 127.0.0.1:8083:8080 videonet-processor-service
```

| Endpoint | Descrição |
|---|---|
| http://localhost:8083/swagger-ui.html | Documentação da API |
| http://localhost:8083/actuator/health | Health check (liveness/readiness em `/actuator/health/*`) |
| http://localhost:8083/actuator/prometheus | Métricas para o Prometheus |

## Fluxo de branches

`feature` → PR para `homolog` → PR de `homolog` para `main`. O CI roda em todo push e PR; o CD publica a imagem `ghcr.io/tiagomiele/videonet-processor-service` nas branches `homolog` e `main`.
