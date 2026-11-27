# Janus Agent (Android)

App Android (Kotlin) que atua como serviço de captura remota: fica em
foreground, consulta periodicamente o backend (webapi Node.js) por comandos
pendentes e, ao receber um, grava áudio, vídeo (câmera frontal ou traseira)
ou tira uma foto por um período determinado, enviando o resultado de volta
ao backend.

## Como abrir e compilar

1. Abra a pasta `janus-agent/` no Android Studio (Koala ou mais recente).
2. Defina a URL do backend e a chave do agente em `app/build.gradle.kts`
   (`janusBaseUrl` / `janusAgentKey`), ou passe na linha de comando:
   ```
   ./gradlew assembleDebug \
     -PjanusBaseUrl=https://sua-webapi.workers.dev/ \
     -PjanusAgentKey=mesma-chave-do-secret-AGENT_SHARED_KEY-na-webapi
   ```
   `janusAgentKey` precisa ser idêntica ao secret `AGENT_SHARED_KEY`
   configurado na webapi (`wrangler secret put AGENT_SHARED_KEY`); o app
   envia esse valor no header `X-Agent-Key` em toda chamada.
3. Instale no dispositivo: `./gradlew installDebug`.
4. Abra o app, conceda as permissões de câmera e microfone e toque em
   "Iniciar serviço". O app passa a rodar em foreground (notificação
   persistente) e faz polling do backend.

`minSdk = 26`, `targetSdk = 34`.

## Arquitetura

- `ui/MainActivity` — pede permissões em runtime e inicia/para o
  `AgentService`.
- `service/AgentService` — `LifecycleService` em foreground. Registra o
  dispositivo, faz polling de comandos e despacha a captura.
- `service/BootReceiver` — reinicia o serviço após reboot do dispositivo.
- `capture/CameraCaptureManager` — captura de foto e vídeo via CameraX,
  com seleção de câmera frontal/traseira.
- `capture/AudioCaptureManager` — captura de áudio via `MediaRecorder`
  (AAC/M4A).
- `network/*` — Retrofit + kotlinx.serialization para falar com o backend.
- `DeviceIdentity` — gera e persiste um `deviceId` (UUID) em
  `SharedPreferences`, usado para identificar o agente nas chamadas.

## Contrato assumido com o backend

Como o contrato exato da webapi ainda não foi definido, o agente assume os
seguintes endpoints REST (ajuste `network/ApiService.kt` se o backend real
usar paths/campos diferentes):

### Registrar dispositivo
```
POST /api/devices/register
{ "deviceId": "...", "deviceModel": "...", "appVersion": "..." }
→ { "accepted": true, "pollIntervalSeconds": 15 }
```

### Buscar comandos pendentes (polling)
```
GET /api/devices/{deviceId}/commands
→ {
    "commands": [
      { "id": "...", "type": "AUDIO|VIDEO|PHOTO", "durationSeconds": 10, "camera": "FRONT|BACK" }
    ]
  }
```

### Atualizar status do comando
```
POST /api/devices/{deviceId}/commands/{commandId}/status
{ "status": "started|failed", "message": "opcional" }
```

### Enviar o arquivo capturado
```
POST /api/devices/{deviceId}/commands/{commandId}/upload?mimeType=...
Multipart: file=<binário>
```

## Pontos em aberto / próximos passos

- **Push vs. polling**: hoje o agente faz polling (intervalo configurável
  pelo backend). Se preferir resposta mais imediata a comandos, trocar por
  Firebase Cloud Messaging (push) é um passo natural — o `AgentService`
  passaria a ser acionado por um `FirebaseMessagingService` em vez do loop
  de `delay()`.
- **Autenticação**: o app envia uma chave compartilhada única
  (`X-Agent-Key`) igual para todos os dispositivos — suficiente para o
  MVP, mas sem identidade nem revogação por dispositivo. Evoluir para um
  token individual por dispositivo (emitido no registro) é recomendado
  antes de expor a webapi publicamente por muito tempo.
- **Persistência do estado "busy"**: se o app for morto pelo sistema
  (apesar do foreground service), não há retomada do comando em andamento;
  é o backend quem deve detectar o timeout e marcar o comando como falho.
- Ícone de launcher é um placeholder de cor sólida — substitua pelos
  assets reais do projeto Janus.
