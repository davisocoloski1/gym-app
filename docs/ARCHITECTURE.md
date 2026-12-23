# Arquitetura do projeto

## 1. Visão geral

O projeto utiliza um monorepositório com um aplicativo Android nativo e um backend monolítico modular em Python. O backend fornece uma API REST versionada, implementa a autenticação, valida as regras de negócio e é responsável pela persistência definitiva no PostgreSQL hospedado no Neon.

O desenho aprovado prevê persistência local para a ficha ativa e para executar e registrar sessões de treino mesmo sem conexão. O backend integra a API da OpenAI para validação fotográfica e está hospedado no Render. O [PROGRESS.md](PROGRESS.md) distingue os componentes já implementados daqueles previstos nesta arquitetura.

```mermaid
flowchart TD
    Android[Android: Kotlin e Jetpack Compose]
    Room[Room: ficha ativa e sessões pendentes]
    Photos[Arquivos temporários privados]
    Android <--> Room
    Android <--> Photos
    Android <-->|HTTPS / REST| FastAPI[Backend FastAPI]
    FastAPI <-->|SQLAlchemy| Postgres[(PostgreSQL - Neon)]
    FastAPI <-->|Análise de imagens| OpenAI[API da OpenAI]
```

## 2. Stack aprovada

| Componente | Tecnologia |
| --- | --- |
| Linguagem Android | Kotlin |
| Interface | Jetpack Compose |
| Tema | Material Design 3 |
| Navegação Android | Navigation 3 |
| Injeção de dependências | Hilt |
| Estado das telas | ViewModel |
| Assincronicidade e estado reativo | Coroutines e Flow |
| Banco local | Room |
| Cliente HTTP | Retrofit e OkHttp |
| Serialização | Kotlinx Serialization |
| Sincronização em segundo plano | WorkManager |
| Captura de imagens | CameraX |
| Linguagem do backend | Python 3.13 |
| Gerenciamento de dependências do backend | uv, com `pyproject.toml` e `uv.lock` |
| API HTTP | FastAPI |
| Modelos e validação da API | Pydantic |
| ORM | SQLAlchemy, utilizando inicialmente sessões síncronas e o driver psycopg |
| Migrations | Alembic |
| Banco de dados definitivo | PostgreSQL hospedado no Neon |
| Autenticação | Implementação própria no backend |
| Análise de imagens | API da OpenAI, GPT-6 Luna (`gpt-6-luna`), configurável |
| Testes | Pytest no backend e JUnit no Android |
| Hospedagem | Render |

## 3. Organização do projeto

Estrutura de referência do projeto:

```text
gym-app-project/
├── android/
├── backend/
│   ├── app/
│   │   ├── core/
│   │   ├── db/
│   │   ├── auth/
│   │   ├── users/
│   │   ├── exercises/
│   │   ├── workouts/
│   │   ├── sessions/
│   │   └── validation/
│   ├── alembic/
│   └── tests/
├── docs/
│   ├── REQUIREMENTS.md
│   ├── ARCHITECTURE.md
│   ├── IMPLEMENTATION_PLAN.md
│   └── PROGRESS.md
└── AGENTS.md
```

No backend, organize as funcionalidades de acordo com seus domínios:

| Diretório | Responsabilidade |
| --- | --- |
| `core/` | Configuração e recursos técnicos compartilhados. |
| `db/` | Configuração SQLAlchemy, conexão e sessões de banco. |
| `auth/` | Cadastro, login, validação de credenciais e gerenciamento de tokens. |
| `users/` | Perfis, peso corporal e altura. |
| `exercises/` | Catálogo de exercícios. |
| `workouts/` | Fichas padrão e personalizadas, treinos e exercícios planejados. |
| `sessions/` | Execução, histórico, regras de conclusão e sincronização de sessões. |
| `validation/` | Análise fotográfica e integração com a OpenAI. |
| `alembic/` | Configuração e arquivos de migrations versionados. |
| `tests/` | Testes automatizados de backend. |

O aplicativo Android usa um único módulo Gradle `:app` em `android/`, organizado por funcionalidades, com recursos compartilhados em `core/`. Cada funcionalidade pode possuir os pacotes `ui/` e `data/`. A interface recebe o estado do ViewModel, e os repositórios coordenam o acesso às fontes de dados. Regras reutilizáveis e complexas poderão ser isoladas em um pacote de domínio quando houver necessidade concreta.

A estrutura inicial concentra o cliente HTTP em `core/network/`, a navegação em `core/navigation/`, o tema em `core/theme/` e a consulta de saúde da API em `home/data/` e `home/ui/`.

## 4. Frontend Android

O nome inicial é **Gym App**, com identificador `com.davi.gymapp`. O Android 10 (API 29) é a versão mínima, com SDK alvo estável e interface otimizada para smartphones. O projeto é gerenciado pelo Gradle Wrapper, Kotlin DSL, Version Catalog e Compose BOM, e pode ser aberto no Android Studio.

As telas seguem MVVM e fluxo unidirecional de dados por ViewModel, StateFlow e Repository. Hilt gerencia dependências e Navigation 3 coordena as telas na única Activity, preservando o estado da navegação. O tema utiliza Material Design 3, com temas claro e escuro segundo a configuração do dispositivo e uma paleta inicial azul sobre tons neutros.

| Aba | Responsabilidade |
| --- | --- |
| Início | Próximo treino, execução e situação diária. |
| Fichas | Gerenciamento de fichas, treinos e seleção de exercícios. |
| Histórico | Sessões anteriores e evolução. |
| Perfil | Conta, medidas corporais, configurações e funcionalidades administrativas conforme o perfil. |

A integração utiliza `GET /api/v1/health` para verificar a conexão, com estados de consulta, disponibilidade e falha recuperável. A URL padrão de desenvolvimento no emulador é `http://10.0.2.2:8000/api/v1/`, configurável por `GYM_DEBUG_API_URL` no Gradle. A URL padrão de produção é `https://gym-app-api-h28c.onrender.com/api/v1/`, configurável por `GYM_RELEASE_API_URL`. O tráfego HTTP sem TLS é restrito à build de desenvolvimento, e as credenciais permanecem nos ambientes correspondentes.

O SDK alvo é Android 17 (API 37), com compilação contra a plataforma estável 37.2. Para o acesso HTTP ao backend local no Android 17, a build de desenvolvimento declara e solicita a permissão de rede local e apresenta o estado correspondente se a autorização for recusada. As regras de extração de dados excluem os arquivos, bancos locais e preferências de transferências e backups automáticos, em preparação para a persistência privada das contas e sessões.

O projeto utiliza Kotlin integrado ao AGP, KSP para geração de código do Hilt e compatibilidade JVM 17. O [Version Catalog](../android/gradle/libs.versions.toml) contém as versões fixadas. `NetworkModule` fornece o cliente Retrofit via Hilt, usa Kotlinx Serialization com tolerância a campos JSON adicionais e configura o OkHttp com timeout de conexão de 10 segundos e de leitura de 35 segundos. A autenticação utiliza a API específica `AuthApi` e um cliente sem reenvios automáticos de conexão ou redirecionamentos, devido à rotação dos refresh tokens.

- Jetpack Compose apresenta a interface em português brasileiro.
- ViewModel mantém o estado das telas e coordena os fluxos de interação.
- Coroutines e Flow suportam operações assíncronas e estados reativos.
- A camada de dados utiliza Retrofit e OkHttp e integra os registros locais do Room.
- Room mantém a cópia da ficha ativa e os registros das sessões em execução ou pendentes de sincronização.
- CameraX integra a captura diretamente pela câmera traseira, prévia e flash quando disponível. As imagens são mantidas temporariamente em arquivos privados do aplicativo.
- WorkManager coordena tarefas persistentes por conta, com conectividade disponível, retentativas progressivas e execução imediata quando houver rede.

### Notificações e cronômetros

O aplicativo programa um lembrete diário às 03:00 no fuso horário local do usuário e configura um canal de notificações de alta importância, silencioso por padrão. O posicionamento e a entrega efetiva dependem das configurações do dispositivo, das permissões e das políticas do Android. `DailyReminder` usa `AlarmManager` com agendamento individual recalculado a cada dia, preferindo alarmes exatos quando autorizados e usando agendamento inexato como alternativa. A conta local, a preferência de ativação e os dias já notificados permitem programar lembretes sem conexão. A retomada do aplicativo, a hora e o fuso alterados, a reinicialização e a recuperação de permissões refazem o agendamento; o logout confirmado cancela o lembrete. O canal permanece disponível para ajustes pelo sistema, e o toque na notificação abre a aba Início sem dispensá-la automaticamente.

Os cronômetros de descanso entre séries e entre exercícios têm limites independentes de 180 e 300 segundos. O estado dos cronômetros mantém a continuidade da contagem e solicita uma vibração de dois segundos ao término, inclusive em segundo plano.

A implementação Android usa o `AlarmManager` para agendar o término do descanso por meio de um `BroadcastReceiver` privado e o relógio persistido na sessão para recuperar a contagem. Solicita a permissão especial de alarmes exatos a partir da tela de execução e, sem ela, usa um alarme inexato e a atualização da própria contagem enquanto o processo estiver ativo. A sessão persiste duração, prazo de término, tempo restante quando pausada e identificador de cada contagem. O término é processado uma vez e solicita a vibração de dois segundos em uso de alarme. A retomada do aplicativo e a reinicialização do aparelho recuperam os agendamentos. A efetividade do aviso em segundo plano depende das permissões, das restrições do sistema e do dispositivo.

### Próxima atualização — decisões aprovadas

**Etapa 1 — notificação de execução (1.2).** O canal `workout_in_progress` é independente do lembrete diário, silencioso e de importância baixa. A notificação ongoing é observada a partir da sessão persistida no Room, em escopo de aplicação, mesmo fora da Activity. A promoção via Live Updates é solicitada a partir do Android 16 por `NotificationCompat` com `POST_PROMOTED_NOTIFICATIONS`; a alternativa convencional usa o mesmo canal. A posição efetiva depende do sistema e do fabricante. A contagem regressiva nativa usa o prazo de `RestTimer`, sem publicar uma nova notificação a cada segundo. Os controles do descanso passam por `ExecutionRepository`, que valida a conta, a sessão e o identificador da contagem sob a mesma trava das operações da tela. `RestAlarm` mantém o aviso de término e a vibração. O campo opcional `activeExerciseId` é persistido no JSON local da sessão. O Room permanece na versão 1 e o contrato de sincronização de sessões permanece compatível com a versão anterior. A finalização, o cancelamento e a troca de conta reconciliam a notificação a partir do Room e da autenticação. As ações de abertura dos formulários e da câmera usam `PendingIntent` explícito para a `MainActivity`, integrado à Navigation 3, e validam conta, sessão, exercício e etapa atual antes de abrir os componentes existentes.

**Etapa 2 — configurações e mensagens (1.2).** O Perfil dá acesso a Configurações e às páginas Lembrete de treino e Mensagens motivacionais personalizadas. O logout com confirmação está em Configurações. A preferência de tema é persistida no dispositivo e aplicada na raiz Compose. A migration Alembic `0010` cria `motivational_messages`, com UUID da conta e UUID da mensagem como chave composta, posição única por conta entre 0 e 14 e texto de até 200 caracteres. A API autentica todas as operações e valida identificadores distintos, textos preenchidos e os limites de tamanho. A substituição integral da lista é transacional, serializada pela trava da linha da conta e idempotente para o mesmo conteúdo.

| Método e rota | Responsabilidade |
| --- | --- |
| GET `/api/v1/users/me/motivational-messages` | Consultar a lista ordenada da conta autenticada. |
| PUT `/api/v1/users/me/motivational-messages` | Substituir a lista ordenada, incluindo criação, edição, exclusão e reordenação. |

O corpo das duas respostas e do PUT contém `messages`, uma lista de objetos com `id` (UUID) e `text`. A lista vazia utiliza as mensagens padrão no aplicativo. O Android mantém uma cópia local por conta em preferências privadas, atualizada após login, retorno ao primeiro plano, consulta ou alteração confirmada pelo servidor. As alterações exigem conexão. A rotação guarda os UUIDs das mensagens já exibidas no ciclo atual, seleciona a primeira ainda não exibida na ordem vigente e reinicia após completar o ciclo. A reordenação e a edição preservam os UUIDs, e as exclusões deixam de contar no ciclo. As mensagens padrão possuem uma rotação própria. O avanço é salvo junto com o dia entregue e o texto exibido, somente após solicitar a publicação com sucesso. Alterações na lista entram em vigor no lembrete seguinte e a entrega pode ocorrer offline.

O `DailyReminder` utiliza o canal silencioso de alta importância e `setOngoing(true)`. A ação Dispensar aparece após a finalização do treino do dia, inclusive quando o resultado está apenas no Room. A ação valida novamente o proprietário, o dia e a conclusão. A conclusão atualiza a notificação sem removê-la. O aplicativo conserva o texto do lembrete entregue e registra a dispensa manual, recuperando a notificação do dia quando necessário. Os controles de ativação e logout permanecem disponíveis. Desde o Android 14, notificações ongoing podem ser dispensadas individualmente por gesto em aparelho desbloqueado, embora resistam à ação Limpar tudo. A API pública não permite garantir a posição nem impedir toda forma de dispensa. Referências: [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update), [cronômetro e ações de notificações](https://developer.android.com/reference/android/app/Notification.Builder) e [comportamento de notificações no Android 14](https://developer.android.com/about/versions/14/behavior-changes-all).

## 5. Backend e API

FastAPI fornece a API HTTP versionada sob o prefixo `/api/v1`. O backend concentra as regras de negócio, o acesso ao PostgreSQL, o controle de acesso aos dados e a integração com a OpenAI. O envio de fotografias utiliza `multipart/form-data`.

O backend está modularizado por domínio, com acesso a dados via SQLAlchemy e validação de entradas e saídas via Pydantic. A simplicidade das interfaces e transações é prioritária.

As rotas utilizam nomes em inglês e são organizadas por recursos. Os contratos implementados estão detalhados neste documento e publicados em `/openapi.json`, para orientar a integração Android.

## 6. Autenticação e segurança

- Permitir cadastro aberto de usuários com nome, e-mail e senha. A política de senha exige pelo menos 12 caracteres, um número e um símbolo.
- A verificação de e-mail não é exigida nesta fase. A recuperação de senha por e-mail via SMTP permanece no backlog.
- Armazenar somente o hash da senha, utilizando Argon2.
- Emitir JWTs de acesso com validade de até 15 minutos e refresh tokens revogáveis. Cada sessão expira 90 dias após o login, independentemente das renovações realizadas.
- Rotacionar o refresh token em cada renovação, invalidando o anterior. Detectar a reutilização dos tokens consumidos e revogar a sessão correspondente.
- Permitir uma sessão autenticada por conta. Revogar a sessão anterior ao realizar um novo login bem-sucedido e revogar a sessão atual no logout.
- Proteger as operações de autenticação contra tentativas abusivas com limites iniciais por janela de um minuto: 5 cadastros por IP, 10 logins por IP, 5 logins por e-mail e 30 renovações por IP. Os limites podem ser reavaliados conforme o uso.
- Validar a autenticação e a autorização em cada operação protegida, restringindo consultas e alterações aos dados legitimamente acessíveis pela conta autenticada.
- Prever dois perfis de acesso: usuário comum e administrador. O cadastro público atribui o perfil comum e as alterações do catálogo são restritas a administradores, com autorização verificada no backend. O primeiro administrador será criado por uma seed executada expressamente no backend, com credenciais fornecidas por configuração segura e sem senha fixa no código.
- Proteger tokens no Android com mecanismos apropriados de armazenamento seguro.
- Manter credenciais do PostgreSQL, chaves da OpenAI e segredos de autenticação exclusivamente em configurações seguras do ambiente do backend.
- Utilizar HTTPS no acesso ao backend hospedado.
- Evitar expor dados sensíveis em respostas, logs, código-fonte ou documentação.

Sessões de treino pendentes de uma conta deverão permanecer relacionadas àquela conta. O usuário previamente autenticado poderá continuar registrando o treino offline mesmo se a autenticação expirar. Ao recuperar a conexão, o aplicativo deverá renovar a autenticação ou solicitar que o usuário entre novamente, preservando os registros locais até que seja possível sincronizá-los com segurança.

Como o cadastro será aberto, os controles de consumo da API de IA, limites de requisições e tratamento de indisponibilidade do provedor deverão ser detalhados antes de disponibilizar a integração a outros usuários.

### Implementação de autenticação

O backend utiliza pwdlib com Argon2 e PyJWT com assinatura HS256. Cada ambiente possui uma chave aleatória própria em `AUTH_JWT_SECRET`. O refresh token é um valor aleatório opaco, armazenado no banco apenas como hash SHA-256. A tabela `auth_sessions` fornece a expiração absoluta e a revogação, e a tabela `refresh_tokens` mantém o histórico de consumo necessário para detectar reutilização. A renovação e a revogação são serializadas por bloqueio transacional da sessão. A criação de uma nova sessão bloqueia a conta, revoga sessões anteriores e emite os novos tokens na mesma transação. Um índice único parcial garante uma única sessão não revogada por usuário.

| Método e rota | Responsabilidade |
| --- | --- |
| POST `/api/v1/auth/register` | Criar conta com nome, e-mail e senha. |
| POST `/api/v1/auth/login` | Criar sessão e emitir tokens a partir de e-mail e senha. |
| POST `/api/v1/auth/refresh` | Receber o refresh token e emitir novos tokens, preservando a expiração da sessão. |
| POST `/api/v1/auth/logout` | Revogar a sessão autenticada pelo access token. |
| GET `/api/v1/users/me` | Consultar os dados da conta autenticada. |

As operações protegidas recebem o access token no cabeçalho `Authorization: Bearer` e verificam também o estado da sessão no banco, permitindo revogação imediata. O cliente Android coordena uma única renovação simultânea por sessão, persiste os novos tokens de modo seguro e solicita novo login quando a renovação é rejeitada. Dados de treino pendentes permanecerão no dispositivo quando a persistência local for integrada.

### Autenticação no Android

- `AuthRepository`, injetado como instância única pelo Hilt, expõe o estado da sessão e coordena o cadastro, o login, as renovações, a recuperação do perfil e o logout. A navegação principal é exibida somente após a autenticação e a obtenção da conta em `/users/me`. O cadastro realiza login automaticamente. Se a conta for criada e o login falhar, a interface informa a criação e permite entrar com os dados cadastrados.
- A sessão, incluindo os dois tokens, a expiração e os dados mínimos de perfil da conta, é persistida conjuntamente em arquivo privado excluído de backup. O `EncryptedSessionStore` utiliza AES-256-GCM, com chave gerada no Android Keystore, IV aleatório e gravação atômica. As senhas permanecem somente na memória durante a entrada e a requisição de acesso.
- O método `authorized(accountId, request)` do repositório é a entrada das operações futuras autenticadas. Ele exige o UUID da conta proprietária, fornece o cabeçalho Bearer, renova o token quando expirado ou após HTTP 401 e permite uma única repetição da requisição com as credenciais atualizadas. Um `Mutex` coordena a renovação simultânea. Mudanças de conta ou de sessão impedem o reaproveitamento de uma resposta para outra identidade.
- Antes de enviar um refresh token, o cliente grava atomicamente uma chave secreta de recuperação de alta entropia junto com a sessão no arquivo criptografado. `POST /auth/refresh` aceita `recovery_key` opcional. Sob o bloqueio transacional da sessão, o backend deriva o sucessor por HMAC-SHA256, com domínio específico, UUID da sessão, hash do token anterior e chave da operação. Somente o hash do sucessor é persistido. Se a mesma operação for reapresentada após consumo do token anterior, o servidor recupera aquele sucessor somente enquanto não estiver consumido e a sessão estiver válida, emitindo novo access token. Uma reapresentação com chave diferente ou ausente continua revogando a sessão, e uma reapresentação autêntica cujo sucessor já foi consumido é rejeitada sem emitir tokens. O Android conserva a chave durante falhas transitórias e elimina após gravar os novos tokens. Uma renovação incerta iniciada por um APK anterior sem chave ainda exige novo login. A API aceita o cliente anterior e suas rotações convencionais.
- Ao abrir ou retornar ao aplicativo, o perfil é consultado no backend. Em falhas transitórias, o perfil previamente autenticado permanece disponível dentro do prazo absoluto da sessão. Se a sessão expirar ou for revogada, os tokens são removidos e o identificador da conta fica disponível para recuperação local. O início de treinos após o prazo absoluto ficará condicionado a novo login, enquanto a execução em andamento poderá ser concluída offline pela funcionalidade da etapa 4.
- O logout exige comunicação com o backend e remove as credenciais locais após sua confirmação ou a constatação de sessão inválida. O perfil apresenta nome, e-mail, identificação administrativa e ação de saída. A navegação é reinicializada em cada nova sessão. A persistência Room e a sincronização deverão manter os registros de treino vinculados à conta proprietária, incluindo os pendentes após logout, expiração, revogação ou troca de conta.

O controle de tentativas é persistido em `auth_rate_limits` com identificadores protegidos por HMAC, evitando registrar o IP ou e-mail diretamente nessa tabela. As respostas de limite excedido usam HTTP 429 com `Retry-After`.

No Render, o limite por IP utiliza `CF-Connecting-IP` para requisições da entrada pública protegida pelo Cloudflare. O cabeçalho `X-Forwarded-For` pode incorporar valores fornecidos pelo cliente e não é utilizado diretamente para esse controle. Quando o IP de entrada não é válido ou está ausente, as tentativas compartilham uma chave de limite. O serviço é único no workspace e não possui consumidores pela rede privada. A inclusão de consumidores privados exige revisar a fronteira de confiança, pois chamadas privadas podem definir o cabeçalho diretamente. Em desenvolvimento, o controle utiliza o endereço da conexão. Referência: [proxy público e privado no Render](https://render.com/articles/host-pocketbase-on-render).

O perfil de acesso é persistido em `users.role` (`user` ou `admin`) e retornado na consulta do usuário autenticado. A autorização administrativa verifica o valor atual no banco. A seed é executada por `python -m app.users.seed_admin` utilizando as variáveis `ADMIN_NAME`, `ADMIN_EMAIL` e `ADMIN_PASSWORD`. É idempotente para um administrador existente e rejeita a atribuição automática de privilégios a uma conta comum com o mesmo e-mail.

### Intervenções administrativas nos treinos (1.1)

O contrato opcional `administrative_actions` em `/sessions/sync` registra ações sobre uma comprovação (`exercise`, `cardio`, `gym`) ou sobre uma meta física (`strength_goal`, `cardio_goal`). As decisões possíveis são `waived`, `accept_result`, `manual_approval` e `incomplete`; o instante é `decided_at`, o motivo opcional é `reason` e, quando pertinente, o alvo é `planned_exercise_id`. O backend confirma o perfil administrativo do proprietário sob bloqueio da conta, valida os alvos, a existência dos resultados definitivos de IA para revisão, as metas efetivamente incompletas e o intervalo temporal da intervenção. Persiste o autor em `actor_id`. A migration `0009` acrescenta o array JSONB imutável com os dados de auditoria em `workout_sessions`, amplia a restrição do estado agregado para `administrative` e permite distância zero com duração positiva em cardio parcial. Mantém a restrição de uma sessão diária por conta.

O estado original das comprovações permanece na tabela de fotos. A dispensa de um alvo permite finalizar sem captura ou sem nova chamada de IA; a aprovação manual e a aceitação antecipada exigem resultado definitivo existente. O agregado de validação distingue a conclusão administrativa quando não restam reprovações, inconclusões ou análises obrigatórias pendentes. O histórico apresenta as ações independentemente do estado agregado. A conclusão de cardio incompleto exibe a proporção efetiva das metas, com zero quando não houve registro. A impressão digital inclui as ações, omitindo a lista vazia para compatibilidade com sessões anteriores.

O Android guarda as ações e o modo sem validação no JSON do Room versão 1. Permite escolher o modo ao iniciar a execução, intervir nas comprovações individuais ou flexibilizar metas com confirmação. O trabalhador de sincronização deixa de enviar fotos dispensadas e mantém os arquivos até o reconhecimento do registro. Uma recusa HTTP 403 mantém a sessão pendente, com mensagem de falta de autorização. Administradores continuam restritos aos próprios dados, inclusive no histórico.

## 7. Modelo de domínio conceitual

O desenho abaixo representa os relacionamentos funcionais aprovados. A estrutura física das tabelas e suas restrições serão detalhadas em migrations do Alembic na fase de implementação.

```mermaid
flowchart TD
    U[Usuário]
    F[Ficha personalizada ou padrão]
    T[Treino planejado]
    PE[Exercício planejado]
    E[Exercício do catálogo]
    S[Sessão]
    EE[Exercício executado]
    SE[Série executada]
    V[Resultado de validação fotográfica]
    RC[Registro corporal]
    U -->|Possui fichas e uma ficha ativa| F
    F -->|Contém| T
    T -->|Contém| PE
    PE -->|Referencia| E
    U -->|Realiza| S
    S -->|Utiliza planejamento do início da sessão| T
    S -->|Contém| EE
    EE -->|Contém| SE
    EE -->|Validação do aparelho| V
    S -->|Validação do ambiente| V
    U -->|Registra| RC
```

- Fichas padrão são modelos compartilhados disponibilizados pelo aplicativo. A cópia personalizada pertence ao usuário e pode ser modificada.
- O usuário pode ter várias fichas personalizadas e somente uma ativa por vez.
- Cada sessão deve preservar o planejamento utilizado e os resultados realizados, para permitir a consulta do histórico independentemente de futuras alterações nas fichas.
- A sessão registra seu instante de início e sua referência ao dia de treino, cujo ciclo começa às 03:00 no horário local do usuário.
- Os registros corporais contemplam peso e altura.
- Os resultados das comprovações são mantidos sem armazenamento permanente dos respectivos arquivos de imagem pelo aplicativo ou backend.

### Fichas e treinos

As fichas padrão serão gerenciadas exclusivamente por administradores e poderão ser copiadas pelos usuários. O usuário poderá criar e editar suas fichas personalizadas, com nome e descrição opcional, e manter uma única ficha ativa. A primeira ficha criada ou copiada será automaticamente ativada. A exclusão da ficha será lógica para preservar referências históricas.

Cada ficha contém uma sequência ordenada e cíclica de treinos, por exemplo, A → B → C → A. Os treinos possuem nome, posição na sequência e uma lista ordenada de exercícios planejados. Cada exercício contempla quantidade de séries e intervalo configurável de repetições, inicialmente de 8 a 12. Os descansos são configuráveis por treino, com valores padrão de 60 segundos entre séries e 120 segundos entre exercícios, respeitando os limites previamente aprovados.

O backend permite a construção gradual de fichas, inclusive a ativação com indicação de planejamento incompleto. Treinos incompletos ficam impedidos de iniciar. A sequência avança automaticamente após a finalização da sessão e permite a escolha manual de outro treino. Excluir a ficha ativa deixa o usuário sem ficha ativa até que ele selecione outra.

O versionamento histórico das fichas fica adiado. Ao iniciar uma sessão, seu planejamento será preservado no registro da execução, incluindo séries, exercícios e repetições planejadas, para garantir que alterações posteriores na ficha não substituam o histórico da sessão.

Cada ficha deverá possuir cardio em pelo menos um de seus treinos, com a possibilidade de selecionar a atividade (por exemplo, esteira ou bicicleta) no catálogo compartilhado, classificada como cardio. O cardio final é planejado com duração e distância, realizado após a musculação e obrigatório quando planejado. O aquecimento opcional em equipamento de cardio precede a musculação e tem duração máxima de 10 minutos. Fichas sem cardio podem ser salvas e ativadas, mas sua execução deve permanecer bloqueada até que exista cardio devidamente planejado. A conclusão da musculação e a do cardio são calculadas separadamente.

A implementação utiliza as tabelas `workout_plans`, `workouts` e `planned_exercises`. Fichas padrão possuem `owner_id` nulo e são compartilhadas para consulta. Fichas pessoais possuem um proprietário e alterações restritas a ele. Um índice único parcial garante uma ficha ativa por usuário. A remoção lógica de fichas, treinos ou itens do planejamento preserva seus identificadores.

No Android, `TrainingRepository` integra os contratos de fichas e catálogo por meio de `AuthRepository.authorized`, com o identificador da conta autenticada. A aba Fichas oferece consultas paginadas de fichas pessoais e padrão, cópia, ativação, edição e exclusão lógica. A área administrativa permite gerenciar fichas padrão. O editor mantém um rascunho na memória do ViewModel, com salvamento explícito do planejamento completo. Os identificadores dos itens existentes são preservados quando a ordem ou os dados são alterados, e a API recebe as listas na ordem escolhida. Séries e metas ainda indefinidas podem ser enviadas como nulas para permitir fichas incompletas. A interface indica os limites de descanso e aquecimento e valida os campos antes de salvar.

A tela Início consulta a ficha ativa, mantém uma cópia no Room com o `signed_plan` e apresenta seu próximo treino e os exercícios planejados. A seleção manual permite iniciar outro treino completo da ficha ativa. A execução usa a cópia local e a situação do dia de treino, com registros persistidos durante toda a sessão. A sincronização será integrada na etapa 7.

| Método e rota | Responsabilidade |
| --- | --- |
| GET `/api/v1/workout-plans` | Listar fichas próprias e padrão, com filtros `kind`, `search`, `limit` e `offset`. |
| GET `/api/v1/workout-plans/active` | Obter a ficha ativa completa para persistência local, ou `null` quando não houver. |
| GET `/api/v1/workout-plans/{plan_id}` | Consultar uma ficha acessível à conta. |
| POST `/api/v1/workout-plans` | Criar ficha personalizada ou, para administradores, uma ficha padrão (`is_template=true`). |
| PUT `/api/v1/workout-plans/{plan_id}` | Atualizar a ficha e sua estrutura ordenada de treinos e exercícios. |
| POST `/api/v1/workout-plans/{plan_id}/copy` | Criar cópia pessoal independente de uma ficha padrão. |
| POST `/api/v1/workout-plans/{plan_id}/activate` | Ativar uma ficha pessoal e desativar a anterior. |
| DELETE `/api/v1/workout-plans/{plan_id}` | Excluir logicamente uma ficha. |
| GET `/api/v1/workout-plans/{plan_id}/workouts/{workout_id}/execution` | Obter o planejamento de um treino completo da ficha ativa, inclusive mediante escolha manual. |

O contrato de criação e atualização recebe os treinos e exercícios em listas ordenadas. O cliente deve enviar o UUID dos itens existentes que deseja manter ao atualizar uma ficha. Itens novos recebem UUIDs do backend, itens omitidos são arquivados e as alterações são transacionais. IDs de outras fichas ou treinos são rejeitados. A cópia de uma ficha cria novos identificadores e é independente do modelo original.

Treinos vazios ou contendo exercícios com quantidade de séries ainda não definida são considerados incompletos. A resposta inclui `is_complete` na ficha e em cada treino, permitindo exibir os avisos. As repetições mínima e máxima são configuráveis e podem ser iguais para definir um valor fixo. Os descansos aceitam valores entre zero e os limites aprovados.

O catálogo desativado é vedado para novas seleções, incluindo novas cópias de fichas padrão que contenham esses exercícios. Referências existentes podem ser conservadas e executadas. A resposta contém o catálogo de cada exercício planejado, inclusive seu status, para que a ficha ativa possa ser carregada no armazenamento local.

O modelo fornece a sequência cíclica e a determinação do treino seguinte a partir da sessão mais recente finalizada da ficha, mesmo quando outra sessão mais antiga for sincronizada posteriormente. Enquanto não houver sessões registradas, `next_workout_id` indica o primeiro treino. O dispositivo deve avançar localmente ao finalizar um treino offline e reconciliar a sequência com a API após a sincronização.

O planejamento de cada treino possui os campos separados `cardio` e `warmup`. Ambos selecionam um exercício da categoria `cardio` e ficam fora da lista de musculação. O cardio final contém `duration_seconds` e `distance_meters` como metas obrigatórias para uma definição completa. O aquecimento opcional contém `duration_seconds`, limitado a 600 segundos. `has_cardio` indica se existe pelo menos um cardio devidamente planejado na ficha. A ausência de cardio impede a execução dos treinos da ficha, mesmo que ela esteja ativa.

### Catálogo de exercícios

O catálogo é compartilhado entre as contas e gerenciado por administradores. Cada exercício terá UUID, nome, grupo muscular principal, grupos musculares secundários, tipo de equipamento, equipamento utilizado, descrição opcional e status de atividade. Os grupos musculares serão armazenados em tabela própria, com gerenciamento administrativo e associação de um grupo principal e vários secundários por exercício. A API permitirá consultas por nome, grupo muscular e equipamento.

O Android oferece pesquisa e filtros de catálogo por nome, grupo muscular, tipo de equipamento, descrição do equipamento e categoria. Os resultados são paginados com opção de carregar mais registros. O seletor reutiliza a consulta de catálogo para incluir exercícios de musculação, cardio ou aquecimento no planejamento, respeitando a categoria e o status ativo. O Perfil administrativo dá acesso ao cadastro, edição, reativação e desativação lógica de exercícios e grupos musculares. A autorização continua sendo verificada pelo backend.

Os exercícios retirados do catálogo serão desativados, preservando as referências necessárias ao histórico. Exercícios desativados ficam indisponíveis para novas seleções, permanecendo executáveis nas fichas em que já estavam incluídos.

As ilustrações anatômicas estáticas do catálogo utilizam tons neutros, vermelho para o grupo principal e laranja para os secundários. Os 87 exercícios iniciais têm mapas derivados de ilustrações MIT, e 65 também exibem o desenho de uma pose de Everkinetic, sob CC BY-SA 4.0. Os demais utilizam o mapa anatômico. Nenhuma imagem foi gerada por IA. Os arquivos WebP são incluídos no APK e referenciados pelo campo opcional `image_url`, com exibição pelo Coil no catálogo. A interface utiliza o arquivo local correspondente quando disponível e a URL para outros recursos cadastrados. Os [créditos, licenças e origens](EXERCISE_IMAGES.md) estão disponíveis na documentação e no detalhe do exercício.

A implementação utiliza as tabelas `exercises`, `muscle_groups` e `exercise_secondary_muscle_groups`. O grupo principal é uma referência obrigatória, e a tabela associativa relaciona grupos secundários distintos do principal. Os nomes dos grupos musculares são únicos, desconsiderando maiúsculas e minúsculas.

Os tipos de equipamento inicialmente suportados são `machine`, `free_weight`, `bodyweight` e `other`; o campo descritivo `equipment` pode ser omitido em exercícios sem equipamento. O campo opcional `image_url` aceita URLs HTTP ou HTTPS. O backend armazena apenas a referência; no release o Android exige HTTPS para imagens remotas.

A categoria `strength` (musculação, padrão para exercícios preexistentes) ou `cardio` distingue os tipos de atividade. A consulta do catálogo aceita também o filtro `category`. Uma categoria vinculada a um planejamento permanece preservada para manter as regras de execução.

| Método e rota | Acesso | Responsabilidade |
| --- | --- | --- |
| GET `/api/v1/muscle-groups` | Autenticado | Pesquisar e listar grupos musculares. |
| GET `/api/v1/muscle-groups/{group_id}` | Autenticado | Consultar um grupo muscular. |
| POST `/api/v1/muscle-groups` | Admin | Cadastrar grupo muscular. |
| PUT `/api/v1/muscle-groups/{group_id}` | Admin | Atualizar grupo muscular e seu status. |
| DELETE `/api/v1/muscle-groups/{group_id}` | Admin | Desativar grupo muscular. |
| GET `/api/v1/exercises` | Autenticado | Pesquisar e listar exercícios. |
| GET `/api/v1/exercises/{exercise_id}` | Autenticado | Consultar um exercício. |
| POST `/api/v1/exercises` | Admin | Cadastrar exercício. |
| PUT `/api/v1/exercises/{exercise_id}` | Admin | Atualizar exercício e seu status. |
| DELETE `/api/v1/exercises/{exercise_id}` | Admin | Desativar exercício. |

As consultas de lista utilizam paginação por `limit` e `offset`, com limite padrão de 50 e máximo de 100 registros. Exercícios podem ser filtrados por `search` (nome), `muscle_group_id` (principal ou secundário), `equipment_type` e `equipment`. Administradores podem incluir registros inativos com `include_inactive=true` e consultá-los individualmente. Usuários comuns consultam somente itens ativos no catálogo.

A desativação de um grupo muscular associado a exercícios ativos retorna HTTP 409 para manter a classificação desses exercícios disponível. A desativação de exercícios preserva os registros e relacionamentos. O planejamento e a execução recuperam as referências já existentes independentemente da atividade do exercício, validando a atividade nas novas seleções.

## 8. Persistência offline e sincronização

O funcionamento offline é restrito à execução de sessões de treino a partir da ficha ativa armazenada localmente. A criação, edição, exclusão e troca de fichas requerem conexão.

O dispositivo deverá salvar os dados da sessão localmente durante toda a execução, inclusive se estiver online. A implementação da sincronização no Android deve preservar a sessão diante de encerramento inesperado do aplicativo, interrupções de comunicação ou falhas transitórias dos serviços.

O Room (`ExecutionDatabase`, versão 1) mantém `active_plans`, `workout_sessions` e `completed_days`. A ficha ativa contém o planejamento assinado, e cada sessão possui uma cópia própria do planejamento, UUID, conta, data e fuso de início, séries, atividades, estado do descanso e comprovações. A sessão permanece em andamento até a conclusão física e todas as capturas obrigatórias. Ao finalizar, seus dados tornam-se imutáveis e ficam pendentes para envio na etapa 7. O próximo treino considera as sessões finalizadas localmente, e a consulta diária combina os dias conhecidos pelo servidor e as conclusões locais. As consultas do aplicativo são isoladas pelo UUID da conta, incluindo a retomada do treino em andamento após expiração de autenticação. A expiração impede iniciar outra sessão. Logout e troca de conta preservam os registros e pausam o descanso anterior.

O backend emite uma cópia assinada do planejamento da ficha ativa para armazenamento local pelo Android. Durante a sincronização, verifica a assinatura e o vínculo do planejamento com o usuário e o treino, permitindo validar os registros anteriores a eventuais alterações da ficha. As sessões de treino preservam o planejamento efetivamente utilizado em sua execução. O histórico de versões das fichas permanece adiado.

O backend restringe a uma sessão finalizada por conta e dia de treino, calculando sua referência temporal pelo instante de início no fuso horário local e pelo ciclo das 03:00 às 03:00. A sincronização idempotente reconhece o UUID de uma sessão já persistida e recusa a criação de uma segunda sessão distinta no mesmo dia de treino. As sessões finalizadas são imutáveis nesta fase, permitindo a correção de repetições e cargas durante a execução no dispositivo.

O cliente poderá registrar séries extras, preservando as séries planejadas como critério de conclusão. Uma sessão cancelada antes do mínimo de 75% poderá ter seus dados temporários descartados após confirmação. O próximo treino da sequência será determinado a partir do treino efetivamente finalizado, mesmo offline, sem aguardar a aprovação fotográfica. A etapa de sincronização deverá distinguir a persistência dos registros da sessão e o processamento das comprovações.

### Contrato da sessão

A API emite o campo `signed_plan` ao consultar `GET /api/v1/workout-plans/active`. Esse documento contém a ficha e os treinos disponíveis no momento de sua emissão. A assinatura HS256 usa uma chave derivada do segredo do backend, com finalidade e audiência específicas, e é verificada na sincronização. O plano precisa ter sido emitido antes do início da sessão, admitindo tolerância de cinco minutos para pequenas diferenças entre relógios. A assinatura permite o uso offline do planejamento previamente obtido e sua posterior sincronização com uma conta novamente autenticada.

| Método e rota | Responsabilidade |
| --- | --- |
| GET `/api/v1/sessions/today?timezone=America/Sao_Paulo` | Consultar o dia de treino e a existência de sessão já concluída. |
| POST `/api/v1/sessions/sync` | Sincronizar o registro imutável de uma sessão finalizada. |
| GET `/api/v1/sessions` | Consultar o histórico paginado de sessões do usuário. |
| GET `/api/v1/sessions/{session_id}` | Consultar o registro persistido e seu status de validação, restrito ao proprietário. |
| GET `/api/v1/sessions/exercise-history/{exercise_id}` | Consultar a evolução da musculação por exercício do catálogo. |

O envio da sessão inclui UUID gerado no dispositivo; UUID do treino escolhido; `signed_plan`; instantes `started_at` e `finished_at` com fuso horário; identificador IANA `timezone`; resultados de musculação, cardio e aquecimento; e metadados das comprovações fotográficas. Cada resultado de musculação referencia `planned_exercise_id` e possui séries com `repetitions`, `weight_kg` e o campo opcional `weight_per_side` (`true` por lado, `false` total, `null` desconhecido). A migration `0008` acrescenta a coluna booleana anulável em `session_sets`. O Room mantém a versão 1 e utiliza o campo opcional no JSON da sessão, inclusive para reenvio de dados antigos. A impressão digital idempotente omite esse campo quando nulo, mantendo a compatibilidade com sessões anteriores. Cardio e aquecimento são registrados separadamente com `duration_seconds` e `distance_meters`; a distância é facultativa para o aquecimento, cujo limite de duração é 600 segundos.

O backend calcula a conclusão de musculação pelo número de exercícios concluídos em relação aos planejados. Cada exercício é considerado concluído quando registra ao menos a quantidade de séries prevista. Se houver cardio final planejado, exigir duração integral e pelo menos 65% da distância ou distância integral e pelo menos 65% da duração. A mesma expressão usa multiplicação inteira no backend e inteiros de 64 bits no Android, evitando arredondamentos e estouros. O cardio concluído tem percentual de conclusão de 100% no histórico, com os valores efetivos preservados. O aquecimento não integra esses cálculos.

Cada comprovação contém UUID da captura, tipo (`exercise`, `cardio` ou `gym`), instante da captura e referência ao exercício planejado quando aplicável. Deve existir uma comprovação para cada exercício de musculação concluído, uma para o cardio final quando planejado e uma geral da academia. O aquecimento não exige comprovação individual. As fotos permanecem temporariamente no Android até a confirmação do processamento.

O backend persiste os resultados nas tabelas `workout_sessions`, `session_exercises`, `session_sets` e `session_photo_proofs`, em uma única transação, preservando a cópia do planejamento assinado. Uma restrição única por usuário e dia de treino impede registrar duas sessões no mesmo ciclo. O hash do conteúdo enviado permite distinguir reenvios idênticos (HTTP 200) de conflitos (HTTP 409). O primeiro registro bem-sucedido retorna HTTP 201. As sessões finalizadas possuem os percentuais de conclusão e o UUID recomendado para o próximo treino da ficha.

O campo `sync_complete` permanece falso enquanto existir alguma comprovação com status `pending`. Quando todas as comprovações tiverem resultados definitivos, o campo se torna verdadeiro, inclusive quando houver reprovações ou resultados inconclusivos. A confirmação determina quando o dispositivo poderá limpar os dados temporários.

No Android, as sessões finalizadas são enfileiradas pelo UUID da conta. O `WorkoutSyncRepository` usa o planejamento e os metadados imutáveis da sessão para o envio idempotente; informações de validação e progresso do envio permanecem no Room. O `WorkoutSyncWorker` utiliza WorkManager com conectividade `CONNECTED` e retentativa exponencial. A execução e o envio em primeiro plano reutilizam o mesmo repositório e são serializados para evitar concorrência na análise de fotos. Resultados pendentes respeitam o `Retry-After`. Conflitos e erros definitivos são exibidos e interrompem as retentativas automáticas daquele registro até ação manual. Ao receber `sync_complete`, o aplicativo exclui os arquivos temporários e a sessão local, preserva a referência mínima ao dia concluído e reconcilia o próximo treino da ficha ativa. O esquema Room permanece na versão 1, pois os campos adicionais de estado fazem parte do conteúdo serializado com valores padrão para os registros existentes.

```mermaid
flowchart TD
    Start[Iniciar sessão com a ficha ativa]
    Start --> Local[Persistir séries e capturas localmente]
    Local --> Finish[Finalizar sessão localmente]
    Finish --> Net{Conexão disponível?}
    Net -- Sim --> Sync[Sincronizar via backend]
    Net -- Não --> Pending[Manter sessão e fotos pendentes]
    Pending --> Sync
    Sync --> Ack{Dados e validações confirmados?}
    Ack -- Sim --> Clean[Limpar dados temporários da sessão]
    Ack -- Não --> Pending
```

- Identificadores UUID permitem relacionar os registros criados no dispositivo aos seus equivalentes no backend.
- Reenvios da mesma operação devem ser idempotentes para impedir duplicidades e inconsistências.
- Quando online, a análise da foto pode ser realizada imediatamente, antes do encerramento da sessão, conforme o fluxo de validação.
- Falhas de conexão, autenticação, processamento fotográfico ou persistência deverão manter os registros pendentes necessários a uma nova tentativa.
- A confirmação de armazenamento dos dados e dos resultados aplicáveis antecede a limpeza dos dados temporários da sessão. Fotografias já processadas podem ser descartadas quando houver confirmação segura do resultado.
- A limpeza abrange apenas os registros temporários da sessão sincronizada. A ficha ativa e outras sessões pendentes permanecem disponíveis.

## 9. Validação de imagens

A API da OpenAI é acionada pelo backend, com a credencial exclusivamente no ambiente do servidor. A integração utiliza o GPT-6 Luna como modelo inicial configurável, por meio da Responses API com resposta estruturada. Para agilizar a análise online, a requisição é imediata, com detalhe visual baixo, raciocínio `none`, limite de resposta curto e timeout de 20 segundos.

```mermaid
flowchart TD
    Photo[Captura pela câmera]
    Photo --> Temp[Arquivo temporário no Android]
    Temp --> Network{Conexão disponível?}
    Network -- Sim --> API[Enviar imagem ao backend]
    Network -- Não --> Wait[Manter foto pendente]
    Wait --> API
    API --> AI[Analisar foto via OpenAI]
    AI --> Result[Registrar resultado da validação]
    Result --> Ack[Confirmar processamento ao aplicativo]
    Ack --> Delete[Descartar arquivo temporário]
```

O backend enviará à IA a fotografia e o contexto necessário, incluindo o exercício esperado quando aplicável. Os critérios serão simples: compatibilidade visual entre o aparelho e o exercício, aceitação temporária de dois halteres para exercícios com pesos livres e compatibilidade da foto geral com um ambiente de academia.

O retorno esperado é aprovado, inconclusivo ou reprovado. O aplicativo permitirá uma nova captura após reprovação ou resultado inconclusivo online, até cinco capturas distintas por comprovação. Ao atingir o limite, o usuário poderá finalizar com o resultado obtido. Falhas de serviço e de conectividade mantêm a análise pendente. A classificação consolidada da sessão permanece pendente enquanto existir qualquer comprovação pendente. Após o processamento de todas, será reprovada se houver alguma reprovação, inconclusiva se houver algum resultado inconclusivo e aprovada quando todas forem aprovadas.

O backend aceita JPEG de até 2 MiB e 1280 pixels no maior lado, verifica o formato e remove metadados antes do envio ao provedor. A tabela `photo_analyses` registra os metadados, o hash da imagem, o status, o motivo resumido, o instante de processamento e o modelo utilizado. A tabela `photo_analysis_calls` contabiliza as chamadas ao provedor, limitadas a 50 por conta e 200 no conjunto das contas em cada ambiente, em uma janela móvel de 24 horas. O limite global é configurável por `OPENAI_GLOBAL_DAILY_LIMIT`. Uma trava transacional do PostgreSQL serializa a reserva do limite global entre processos, liberando a transação antes da chamada externa. A migration `0007` cria o índice temporal para a consulta do limite global. Os arquivos são tratados temporariamente e descartados após a chamada. As requisições ao provedor usam `store=false`.

### Contrato da validação fotográfica

| Método e rota | Responsabilidade |
| --- | --- |
| POST `/api/v1/validation/photos` | Enviar `multipart/form-data` com `metadata` (JSON) e `photo` (JPEG) para análise imediata. |
| GET `/api/v1/validation/photos/{photo_id}` | Consultar o resultado de uma captura da conta autenticada. |

Os metadados incluem `id`, `session_id`, `workout_id`, `signed_plan`, `started_at`, `timezone`, `kind`, `captured_at` e `planned_exercise_id` quando aplicável. A mesma captura, com UUID, contexto e conteúdo idênticos, pode ser reenviada sem consumir nova chamada após resultado definitivo. Uma nova captura recebe outro UUID. O backend limita chamadas simultâneas para a mesma captura; tentativas externas interrompidas podem ser repetidas e contabilizadas.

A validação pode ocorrer antes da sincronização da sessão. Quando os dados do treino são persistidos, o backend associa os resultados das capturas selecionadas. Para uma sessão já finalizada, são aceitas as fotos correspondentes às comprovações registradas. O retorno HTTP 200 indica resultado definitivo, HTTP 202 indica análise pendente e HTTP 429 indica limite de capturas ou de chamadas atingido. As respostas de análise pendente e de limite diário informam `Retry-After`. UUID reutilizado com conteúdo ou contexto diferente retorna HTTP 409.

No aplicativo, a câmera salva uma prévia privada, aplica orientação e redimensionamento de até 1280 pixels no maior lado e gera um JPEG de até 2 MiB. A confirmação cria um UUID de captura persistido com seu contexto e estado de validação. O aplicativo reenvia o mesmo arquivo, UUID e metadados nas retentativas. Uma nova captura confirmada recebe um UUID distinto e conta para o limite de cinco. Séries extras não invalidam a comprovação já capturada. Ao receber resultado definitivo, o aplicativo conserva seus metadados e descarta o arquivo da foto. A finalização permite análise pendente se estiver offline, sem autenticação válida ou se o serviço não conseguir concluir a análise imediata. Quando a conexão e a autenticação estão disponíveis, aguarda a primeira resposta da análise antes de finalizar.

A política de retenção do provedor de IA é independente da limpeza dos arquivos pelo nosso aplicativo. A meta inicial de latência online é de até cinco segundos em condições favoráveis. A rodada de validação real inicial foi concluída e os resultados estão no [roteiro de implementação](IMPLEMENTATION_PLAN.md#etapa-8--validação-integrada). Antes de ampliar o uso para outros usuários, deverão ser revisados os controles de privacidade e consumo, de acordo com as condições do serviço.

O cadastro e a câmera exibem o aviso de privacidade aprovado pelo usuário, informando a finalidade e o envio das fotografias à OpenAI, orientando a evitar pessoas e dados pessoais, explicando o descarte no Gym App e informando que o provedor pode reter dados por até 30 dias para monitoramento de abuso, com exceções. Consulte os [controles de dados da OpenAI](https://developers.openai.com/api/docs/guides/your-data). A política de privacidade e os termos de uso completos continuam previstos antes da disponibilização a outras pessoas.

## 10. Histórico de sessões e evolução corporal

O histórico utiliza os dados existentes das sessões finalizadas. A listagem apresenta a data do treino, os nomes históricos da ficha e do treino, os instantes de início e término, os percentuais de conclusão, os dados do cardio final e os estados de validação e sincronização. Os exercícios, séries, cargas, repetições, aquecimento e comprovantes de cada sessão permanecem disponíveis na consulta individual. Os nomes são recuperados da cópia preservada do planejamento, inclusive após edição ou arquivamento da ficha.

O histórico por exercício agrega as séries realizadas por UUID do exercício do catálogo e UUID da sessão, mesmo quando o mesmo exercício aparece em mais de uma posição da ficha. Cada resultado contém `set_count`, `total_repetitions`, `max_weight_kg`, data, instante de início e estado de validação da sessão. A versão 1.1 acrescenta `max_total_weight_kg`, `max_per_side_weight_kg` e `max_unknown_weight_kg` para gráficos e registros por modalidade. A agregação local utiliza os mesmos filtros e preserva as grandezas originais. Exercícios sem séries registradas ficam fora dessa consulta. As sessões com validação pendente, inconclusiva ou reprovada também integram o histórico com seu status correspondente. O desempenho de cardio utiliza os registros independentes de duração e distância da sessão.

As duas rotas de histórico de treino permitem os filtros inclusivos `date_from` e `date_to` sobre `training_date` e retornam os resultados mais recentes primeiro. As listagens utilizam `limit` (padrão 50, máximo 100) e `offset`, com os campos `items`, `total`, `limit` e `offset` na resposta.

Os registros corporais são persistidos na tabela `body_measurements`. Cada registro tem UUID, proprietário, instante `measured_at` em UTC e pelo menos uma medida positiva (`weight_kg` e `height_cm`), com precisão de duas casas decimais. Uma nova medição acrescenta um registro à sequência cronológica. Os valores mais recentes de peso e altura são determinados independentemente conforme o instante da medição.

| Método e rota | Responsabilidade |
| --- | --- |
| POST `/api/v1/users/me/body-measurements` | Registrar peso e/ou altura com UUID gerado pelo cliente e instante de medição com fuso horário. |
| GET `/api/v1/users/me/body-measurements` | Listar registros corporais paginados, mais recentes primeiro. |
| GET `/api/v1/users/me/body-measurements/latest` | Consultar a medição mais recente de peso e a de altura nos campos `weight` e `height`, respectivamente. |

O registro corporal retorna HTTP 201 na criação e HTTP 200 no reenvio idêntico. O uso do mesmo UUID com outro conteúdo ou proprietário retorna HTTP 409. Todas as consultas usam a conta autenticada como escopo, inclusive para administradores. A migration `0006` cria a tabela, suas restrições e o índice de leitura cronológica.

No Android, `HistoryRepository` consulta as sessões, o desempenho por exercício e as medições corporais por meio do cliente Retrofit autenticado. A apresentação utiliza páginas em memória e combina o resultado do servidor com as sessões finalizadas ainda presentes no Room pelo UUID, preservando os estados locais pendentes. O detalhe utiliza o planejamento histórico preservado, inclusive referências desativadas. A evolução é exibida em gráficos de linha e registros individuais, com seleção de exercício e período. A aba Perfil consulta os valores mais recentes de peso e altura separadamente e permite registrar uma ou ambas as medidas. A data anterior selecionada utiliza o horário local atual. O identificador do registro e o conteúdo de uma tentativa sem confirmação são mantidos de forma temporária no armazenamento privado por conta para o reenvio idêntico e são removidos após confirmação ou rejeição definitiva pelo servidor. As consultas remotas e o registro corporal exigem conexão.

## 11. Banco de dados e migrations

- Utilizar o PostgreSQL no Neon como banco de dados definitivo.
- Utilizar SQLAlchemy com sessões síncronas e transações apropriadas às operações de escrita.
- Versionar toda alteração estrutural com Alembic, incluindo criação ou alteração de tabelas, tipos, índices, restrições e relacionamentos.
- Revisar a migration e seus possíveis efeitos antes de aplicá-la.
- Usar o MCP do Neon para inspeção e validação de esquemas e dados, identificando o ambiente apropriado.
- Operações destrutivas exigem autorização explícita do usuário.
- Preservar consistência entre os modelos SQLAlchemy e o esquema versionado.

## 12. Convenções de desenvolvimento

| Aspecto | Convenção |
| --- | --- |
| Código e nomes técnicos | Inglês. |
| Documentação e interface | Português brasileiro. |
| Python | PEP 8, type hints e Ruff. |
| Kotlin | Convenções oficiais da linguagem e ktlint. |
| API | REST, prefixo `/api/v1` e nomes de recursos em inglês. |
| PostgreSQL | Nomes em inglês, tabelas no plural e `snake_case`. |
| Identificadores | UUID, inclusive para operações iniciadas offline. |
| Datas e horários | UTC para os instantes armazenados, conversão para o horário local quando necessário. |
| Configuração | Variáveis de ambiente e armazenamento seguro de segredos. |
| Testes do backend | Pytest. |
| Testes Android | JUnit. |

O código deverá ser legível e manutenível, com responsabilidades claras, reutilização de lógica compartilhada e abstrações justificadas pela necessidade da solução.

Os testes deverão cobrir especialmente:

- Cadastro, autenticação, renovação de sessão e isolamento de dados entre contas.
- Cópia e edição de fichas, preservação do histórico e ficha ativa.
- Conclusão dos exercícios e percentual mínimo de 75% para finalização de uma sessão.
- Limites dos cronômetros e ciclo diário de treino às 03:00, incluindo sessões que atravessam seu limite.
- Persistência e retomada de sessões offline, validações pendentes, falhas de sincronização, reenvios sem duplicidade e limpeza após confirmação.
- Estados de validação de imagens.

## 13. Desenvolvimento e ambientes

O Neon e o Context7 estão configurados como servidores MCP. Consulte o Context7 para documentação atualizada e o Neon para inspeção e validação do banco.

O backend será executado localmente durante o desenvolvimento com Python 3.13 e dependências gerenciadas pelo uv. A branch `development` do Neon é dedicada ao desenvolvimento e a branch `testing` isola o banco dos testes de integração. A branch `production` é reservada à produção. O contrato OpenAPI em `/openapi.json` descreve as rotas para a integração Android e a interface `/docs` permite consultá-las e exercitá-las.

Utilize `DATABASE_URL` para a conexão da aplicação e `DATABASE_URL_UNPOOLED` para o Alembic. As configurações locais ficam em `backend/.env` e as de integração em `backend/.env.test`, com valores reais ignorados pelo Git. O backend usa o arquivo de seu próprio ambiente, independente da configuração Neon existente na raiz.

A hospedagem de produção utiliza o Render, com credenciais próprias do ambiente e publicação pela branch `main`. Consulte os [procedimentos de produção](../backend/README.md#produção-no-render) e o [roteiro de implementação](IMPLEMENTATION_PLAN.md).

## 14. Referências técnicas

- [Arquitetura offline-first para Android](https://developer.android.com/topic/architecture/data-layer/offline-first)
- [Notificações Android](https://developer.android.com/develop/ui/compose/notifications)
- [Agendamento de alarmes no Android](https://developer.android.com/develop/background-work/services/alarms)
- [Vibração no Android](https://developer.android.com/reference/android/os/Vibrator)
- [Autenticação com JWT e hash de senha no FastAPI](https://fastapi.tiangolo.com/tutorial/security/oauth2-jwt/)
- [Análise de imagens com a API da OpenAI](https://developers.openai.com/api/docs/guides/images-vision)
- [Controles de dados da API da OpenAI](https://developers.openai.com/api/docs/guides/your-data)

Consulte as versões atuais dessas referências e confirme os detalhes técnicos quando a implementação for iniciada.
