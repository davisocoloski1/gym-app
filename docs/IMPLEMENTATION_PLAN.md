# Roteiro de implementação do MVP

Este roteiro registra a ordem de desenvolvimento aprovada, com entregas incrementais, critérios de conclusão e resultados de cada etapa. Consulte o [PROGRESS.md](PROGRESS.md) para o estado atual e o ponto de retomada.

Referências: [REQUISITOS](REQUIREMENTS.md) e [ARQUITETURA](ARCHITECTURE.md).

## Fase 1 — Backend

| Etapa | Entregáveis | Critério de conclusão |
| --- | --- | --- |
| 1. Fundação | Estrutura Python 3.13, uv, FastAPI, Pydantic, SQLAlchemy síncrono, Alembic, conexão com o Neon e configuração de testes. | API local responde, conexão PostgreSQL verificada, Alembic configurado e testes básicos executados em ambiente isolado. |
| 2. Autenticação | Cadastro, login, logout, hash Argon2, JWT, refresh tokens revogáveis e autorização. | Fluxos de autenticação e isolamento de dados entre contas testados. |
| 3. Exercícios | Modelagem do catálogo compartilhado, classificação de músculos e equipamentos, perfis de acesso e seed administrativa, gerenciamento administrativo, pesquisa, filtros e desativação lógica. | Usuários consultam e selecionam os exercícios, administradores gerenciam o catálogo, e as permissões, fichas existentes e referências históricas são preservadas. Os dados iniciais reais e as imagens de fontes existentes na internet serão adicionados posteriormente. |
| 4. Fichas e treinos | Fichas padrão gerenciadas por administradores, CRUD personalizado, cópia, ficha ativa, exclusão lógica, sequência cíclica de treinos, exercícios, séries, intervalos de repetições e descansos planejados. | Usuários organizam suas fichas, recebem indicação de planejamento incompleto e têm as regras de propriedade, ativação, ordem e limites validadas. |
| 5. Sessões de treino | Séries, cargas e repetições, planejamento e registro de cardio, regra de 75%, limite de uma sessão por ciclo diário às 03:00, planejamento assinado, avanço da sequência, referências fotográficas e sincronização idempotente. | Uma sessão pode ser registrada com planejamento preservado e assinatura verificada, inclusive em reenvios, com regras de cardio, conclusão e limite diário validadas. |
| 6. Validação fotográfica | API da OpenAI, classificação das fotos, processamento temporário, retentativas e tratamento de erros. | Resultados de validação são persistidos e associados às sessões sem armazenamento permanente das imagens. |
| 7. Histórico e evolução | Consulta de sessões, desempenho por exercício, registro de peso e altura. | Dados históricos e evolução são consultáveis, respeitando o isolamento das contas. |
| 8. Validação integrada | Testes dos fluxos completos, segurança, consistência das migrations e contratos da API. | Backend do MVP validado em ambiente de teste isolado para integração Android. |

### Etapa 1 — Fundação

Decisões aprovadas:

- Python 3.13.
- Gerenciamento pelo uv, com `pyproject.toml` e `uv.lock`.
- Branch dedicada ao desenvolvimento no Neon.
- Banco PostgreSQL isolado para testes de integração.

Tarefas:

- Preparar a estrutura do backend, as dependências e configurações.
- Criar uma API mínima versionada com verificação de funcionamento e conectividade do banco.
- Configurar a persistência síncrona com SQLAlchemy e preparar o Alembic para migrations futuras.
- Manter configuração de desenvolvimento e de testes em arquivos locais separados, protegendo credenciais.
- Configurar Pytest, testes básicos e Ruff.
- Verificar o funcionamento local e a conexão com os bancos de desenvolvimento e de teste.

**Resultado da etapa 1:** ambiente CPython 3.13.18 gerenciado pelo uv, API local verificada por HTTP, conexões com as branches `development` e `testing` confirmadas, Alembic configurado e verificações de consistência nos dois ambientes sem mudanças estruturais de negócio pendentes. Os testes básicos e o Ruff passaram. A configuração da branch `production` permanece preservada.

Os módulos de negócio e as respectivas tabelas serão desenvolvidos nas etapas correspondentes. A primeira migration de domínio será criada na etapa de autenticação.

### Etapa 2 — Autenticação

- Cadastro aberto, com nome, e-mail e senha de pelo menos 12 caracteres, um número e um símbolo.
- Login, consulta do usuário autenticado, JWT de acesso de 15 minutos e sessão de 90 dias.
- Refresh tokens opacos, rotativos e revogáveis, com detecção de reutilização.
- Gerenciamento de sessões, logout e proteção contra tentativas abusivas. A política inicial de sessões simultâneas foi alterada para sessão única na etapa 4.
- Migration `0001` e testes de integração dos fluxos de autenticação.

**Resultado da etapa 2:** migration `0001` aplicada e validada nas branches `development` e `testing`, com nove testes aprovados e verificações do Ruff concluídas. O MCP do Neon confirmou a preservação da branch `production` e a ausência de registros de teste persistidos.

A integração SMTP, a recuperação de senha e a verificação de e-mail permanecem no backlog.

### Etapa 3 — Catálogo de exercícios

- Perfis `user` e `admin`, autorização administrativa no backend e seed idempotente com configuração segura.
- Tabela padronizada de grupos musculares com gerenciamento administrativo.
- Cadastro, consulta, atualização e desativação lógica de exercícios, com grupo muscular principal, grupos secundários, equipamento e referência opcional de imagem.
- Pesquisa por nome, filtros por grupo muscular e equipamento e paginação.
- Preservação dos registros desativados para uso nas fichas existentes na etapa 4.

**Resultado da etapa 3:** migration `0002` aplicada e validada em `development` e `testing`. Os 13 testes automatizados passaram, incluindo a seed, o isolamento das permissões, os filtros e a desativação lógica. O Ruff foi aprovado e o MCP do Neon confirmou que a branch `production` permanece preservada e os registros de teste foram revertidos.

O catálogo foi preparado sem preencher exercícios, grupos musculares ou imagens reais. A seed administrativa foi testada na branch isolada e está disponível para execução com as credenciais escolhidas para o administrador real.

### Etapa 4 — Fichas e treinos

- Fichas padrão administráveis, cópia independente e CRUD personalizado com treinos e exercícios ordenados.
- Ativação automática da primeira ficha, troca de ficha ativa e exclusão lógica com escolha posterior de outra ficha.
- Intervalo padrão de 8 a 12 repetições, séries configuráveis e descansos padrão de 60 e 120 segundos.
- Construção gradual de fichas e treinos, indicação de planejamento incompleto e bloqueio de execução de treinos incompletos.
- Sequência cíclica com seleção manual do treino e preservação dos identificadores dos planejamentos.
- Política de sessão única por conta, com revogação da sessão anterior no novo login.

**Resultado da etapa 4:** migration `0003` aplicada e validada nas branches `development` e `testing`. Os 19 testes automatizados passaram e o Ruff foi aprovado. A inspeção pelo MCP do Neon confirmou a branch `production` preservada, os índices de unicidade e a reversão dos dados de teste.

A progressão automática após a conclusão real da sessão, a sincronização da sequência offline e a persistência do planejamento utilizado em cada execução serão integradas na etapa 5. O versionamento histórico das fichas permanece adiado.

### Etapa 5 — Sessões de treino

- Categoria de cardio no catálogo, cardio final com duração e distância, aquecimento opcional em máquina de cardio com limite de 600 segundos e obrigação de haver cardio planejado em pelo menos um treino da ficha.
- Registro imutável das sessões de musculação, séries, carga, repetições e séries extras. Conclusão mínima de 75% dos exercícios de musculação e cumprimento independente das metas de cardio quando planejado.
- Limite de uma sessão finalizada por conta e dia de treino, atribuído pelo instante de início em relação ao ciclo das 03:00 às 03:00.
- Planejamento assinado para execução offline, preservação de sua cópia na sessão, sincronização idempotente por UUID e atualização do próximo treino pela sessão finalizada mais recente.
- Referências de comprovação para cada exercício concluído, cardio final e foto geral da academia, com status pendente até a etapa de processamento.

**Resultado da etapa 5:** migration `0004` aplicada e validada em `development` e `testing`, 25 testes automatizados aprovados e verificações do Ruff concluídas. A inspeção pelo MCP do Neon confirmou a preservação da branch `production` e a reversão dos dados de teste. O backend está preparado para a sincronização online e offline a partir do Android, que será desenvolvido na fase correspondente.

O versionamento histórico de fichas permanece adiado.

### Etapa 6 — Validação fotográfica

- Integração com a Responses API da OpenAI, usando GPT-6 Luna configurável, resposta estruturada e parâmetros de baixa latência.
- Recebimento e tratamento temporário de JPEG de até 2 MiB e 1280 pixels, com remoção de metadados.
- Análise imediata durante a sessão online, análise posterior de capturas offline e consolidação automática dos resultados com a sessão persistida.
- Controle de cinco capturas por comprovação e 50 chamadas por conta em uma janela móvel de 24 horas, reaproveitamento de resultados e retentativas de falhas transitórias.
- Migration `0005`, endpoints de envio e consulta de análise, testes de integração com provedor simulado e documentação do contrato.

**Resultado da etapa 6:** migration `0005` aplicada e validada em `development` e `testing`, 30 testes automatizados aprovados e verificações do Ruff concluídas. A inspeção pelo MCP do Neon confirmou a preservação da branch `production` e a reversão dos registros de teste. A execução com fotografias reais, a medição de latência e a revisão dos critérios visuais dependem da configuração de `OPENAI_API_KEY` no ambiente do backend. Os testes automatizados não consomem créditos da API.

### Etapa 7 — Histórico e evolução

- Consulta paginada de sessões anteriores, com datas do ciclo de treino, nomes preservados no planejamento, métricas de conclusão, cardio e estado da validação fotográfica.
- Histórico por exercício de musculação, agregando a carga máxima, as séries realizadas e as repetições por sessão a partir dos registros efetivos.
- Registro de peso em quilogramas e altura em centímetros, aceitando valores independentes, com histórico cronológico e consulta da última medição de cada tipo.
- Isolamento de dados entre contas, reenvio idempotente de medições, migration `0006` e testes de integração.

**Resultado da etapa 7:** migration `0006` aplicada e validada nas branches `development` e `testing`. Os 32 testes automatizados passaram e o Ruff foi aprovado. O MCP do Neon confirmou o índice de registros corporais, a reversão dos dados de teste e a branch `production` preservada.

### Etapa 8 — Validação integrada

Decisões aprovadas:

- Configurar a chave da OpenAI no ambiente privado do backend e utilizar até 15 chamadas reais na validação inicial.
- Testar fotos de aparelhos, pesos livres, equipamentos de cardio, academia, imagens incompatíveis e de baixa qualidade.
- Medir a latência da análise, com meta de até cinco segundos em condições favoráveis.
- Implementar limite global configurável de 200 chamadas em 24 horas, além dos limites por conta e comprovação.
- Revisar os fluxos funcionais, permissões, sincronização, migrations e contratos da API para o Android.

**Validação real da OpenAI:** o teste opt-in executou o envio das fotografias pela API do backend na branch `testing`, com seis chamadas ao GPT-6 Luna. A sessão foi sincronizada entre as análises online e as análises posteriores. O reenvio da captura final reutilizou o resultado existente.

| Cenário | Resultado esperado | Resultado obtido | Tempo |
| --- | --- | --- | --- |
| Imagem incompatível (maçã) | Reprovado | Reprovado | 2,84 s |
| Foto da academia degradada | Inconclusivo | Inconclusivo | 1,06 s |
| Interior da academia | Aprovado | Aprovado | 1,58 s |
| Aparelho leg press | Aprovado | Aprovado | 1,61 s |
| Dois halteres | Aprovado | Aprovado | 1,55 s |
| Aparelhos de esteira | Aprovado | Aprovado | 1,74 s |

A sessão obteve status final aprovado e a análise de todos os cenários ficou abaixo da meta de cinco segundos nesta execução. Os tempos incluem o percurso pelo backend e o banco de testes, em condições locais de conectividade. A amostra é inicial e será complementada pelo uso real no Android.

Fotografias públicas utilizadas temporariamente na validação, redimensionadas e comprimidas em JPEG sem metadados:

- [Gym fitness centre](https://commons.wikimedia.org/wiki/File:Gym_fitness_centre.jpg), Ingridinsydney, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Utilizada também com redução severa de resolução para o caso inconclusivo.
- [Leg Press Machine](https://commons.wikimedia.org/wiki/File:Leg_Press_Machine.jpg), Paulmcdonald, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- [TwoDumbbells](https://commons.wikimedia.org/wiki/File:TwoDumbbells.JPG), GeorgeStepanek, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/).
- [Treadmill-gym](https://commons.wikimedia.org/wiki/File:Treadmill-gym.jpg), GhoziSeptiandri, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- [Apple (1)](https://commons.wikimedia.org/wiki/File:Apple_(1).jpg), Renee Comet, domínio público.

**Resultado da etapa 8:** migration `0007` aplicada e validada em `development` e `testing`. Os 36 testes automatizados foram aprovados, além do teste real de validação fotográfica com seis chamadas. As verificações do Ruff, do arquivo de dependências e da compatibilidade dos pacotes instalados passaram. Foram revisadas as permissões nas 36 operações do contrato OpenAPI, a retomada de uma sessão offline após nova autenticação, a idempotência, o limite global e a exclusão mútua da reserva entre conexões distintas. A cadeia de migrations `0001` a `0007` foi gerada em SQL para inspeção e os modelos correspondem aos esquemas aplicados. O MCP do Neon confirmou os dados de teste revertidos, o índice global presente e a branch `production` preservada. A chave foi utilizada exclusivamente pelo backend e as fotografias temporárias foram descartadas.

O contrato HTTP está disponível no backend em `/openapi.json`, com documentação interativa em `/docs`. A validação em dispositivo real, incluindo câmera, cronômetros, cache, notificações e WorkManager, integra a fase Android. A hospedagem no Render e a disponibilização permanecem na Fase 3.

## Fase 2 — Aplicativo Android

Após a validação dos contratos da API, desenvolver:

1. Estrutura Android, navegação e comunicação com o backend.
2. Cadastro e autenticação.
3. Catálogo, fichas e treinos personalizados.
4. Execução de treino com persistência local via Room.
5. Cronômetros de descanso e vibração.
6. Captura e validação das fotos.
7. Sincronização automática com WorkManager.
8. Histórico e evolução corporal.
9. Notificação motivacional diária.
10. Testes integrados online e offline.

### Etapa 1 — Fundação Android

Decisões aprovadas:

- Android 10 (API 29) como versão mínima, SDK alvo estável e interface inicialmente otimizada para smartphones.
- Android Studio, Gradle Wrapper com Kotlin DSL, Version Catalog e Compose BOM.
- MVVM, fluxo unidirecional de estado, ViewModel, StateFlow, Repository e Hilt, com módulo único `:app` organizado por funcionalidades.
- Abas Início, Fichas, Histórico e Perfil. A área administrativa terá acesso pelo perfil autorizado.
- Material Design 3 com temas claro e escuro, seguindo o dispositivo e paleta inicial azul e neutra, ajustável posteriormente.
- Retrofit, OkHttp e Kotlinx Serialization. URL configurável por ambiente, com backend local em desenvolvimento e HTTPS em produção.
- Nome inicial `Gym App` e identificador `com.davi.gymapp`.

Critérios de conclusão: projeto compilável, navegação principal, tema, estrutura de dependências e estado, cliente HTTP e verificação de conectividade com o backend local, além de testes e documentação do ambiente.

**Resultado da etapa 1 do Android:** Android Studio Rabbit 3 Patch 1, SDK estável 37.2, Build Tools 37.0.0 e Gradle Wrapper 9.6.1 instalados localmente em `.tools`. Projeto `android/` compilado com AGP 9.5.3, Kotlin 2.4.10 e Navigation 3. O APK de desenvolvimento `android/app/build/outputs/apk/debug/app-debug.apk` foi gerado. Os seis testes unitários passaram, incluindo uma chamada real ao FastAPI local. O teste instrumentado das quatro abas passou no dispositivo virtual Android 17 `GymAppApi37`, e a conexão do aplicativo com o servidor foi confirmada visualmente nos temas claro e escuro. O ktlint foi aprovado e o Android Lint retornou zero erros, com seis avisos de versões mais recentes de dependências. O manifesto de release foi conferido, incluindo o isolamento da permissão de rede local da build de desenvolvimento. O backend e as branches do Neon foram preservados. As telas das próximas funcionalidades possuem a navegação e os estados iniciais preparados para suas etapas específicas.

### Etapa 2 — Cadastro e autenticação Android

Decisões aprovadas:

- Telas de login e cadastro com confirmação de senha e login automático depois do cadastro. A navegação principal fica disponível após a autenticação.
- Armazenamento dos dois tokens com criptografia AES-256-GCM e Android Keystore, sem persistir a senha.
- Renovação transparente e coordenada, recuperação do perfil e da sessão ao abrir o aplicativo, e tratamento da revogação, da expiração absoluta e de falhas de comunicação.
- O acesso offline permanece restrito aos treinos da conta previamente autenticada. Após 90 dias, será possível concluir um treino em execução, exigindo nova autenticação para iniciar outro. Treinos pendentes permanecem isolados por conta.
- Logout online com revogação no backend e preservação dos treinos pendentes. Tela Perfil com nome, e-mail, identificação administrativa e ação de saída. Mensagens em português para falhas e limites de autenticação.

Critérios de conclusão: cadastro, login, perfil autenticado, renovação, revogação, logout, recuperação da sessão, armazenamento criptografado e isolamento das operações autenticadas implementados e validados. A integração com a execução de treinos offline e a preservação por conta no Room serão verificadas nas etapas 4 e 7.

Detalhes da implementação e tratamento de interrupções na renovação estão na [arquitetura de autenticação Android](ARCHITECTURE.md#autenticação-no-android). O servidor de integração temporário e a execução dos testes reais estão documentados no [README Android](../android/README.md#integração-de-autenticação).

**Resultado da etapa 2 do Android:** APK debug compilado, 19 testes locais aprovados, incluindo integração HTTP para saúde da API, rotação de tokens e revogação por novo login. Dois testes instrumentados no AVD `GymAppApi37` validaram criptografia e recuperação do arquivo de sessão e o fluxo de cadastro, login automático, perfil, quatro abas, restauração da Activity, logout e novo login. Os testes simulados cobriram renovação concorrente, rejeição de sessão, expiração absoluta, falhas antes e após envio do refresh token, recuperação do perfil e isolamento entre contas. O ktlint passou e o Android Lint apresentou zero erros e seis avisos de atualização de versões. O MCP do Neon confirmou a migration `0007` e a reversão dos dados temporários na branch `testing`. A etapa não exigiu alterações no backend de aplicação nem no esquema do banco.

### Etapa 3 — Catálogo, fichas e treinos personalizados no Android

Decisões aprovadas:

- Catálogo paginado com busca, filtros, detalhes e seleção de exercícios durante a montagem do treino.
- Área administrativa no Perfil para gerenciar grupos musculares, exercícios e fichas padrão, com desativação lógica de registros.
- Aba Fichas com seções de fichas pessoais e padrão, identificação da ficha ativa e sinalização de planejamento incompleto.
- Edição hierárquica de ficha, treino e exercícios com rascunho, salvamento explícito e reordenação. Planejamento de séries, repetições, descansos, aquecimento e cardio conforme as regras existentes.
- Tela Início com ficha ativa, próximo treino, consulta do planejamento e seleção manual. A execução e o Room serão integrados na etapa seguinte.
- Gerenciamento online e preenchimento posterior do catálogo real, fichas padrão e imagens licenciadas.

Critérios de conclusão: consultas, criação, cópia, edição, ativação e arquivamento de fichas, gerenciamento administrativo do catálogo, seleção de exercícios e visualização da ficha ativa integrados ao backend, respeitando as permissões e o planejamento incompleto.

### Etapas 4 e 5 — Execução local e cronômetros no Android

Decisões aprovadas:

- Implementar as duas etapas em conjunto, com uma tela dedicada à execução, exercícios em ordem planejada com seleção livre, sugestão da série anterior e registro manual de aquecimento e cardio.
- Persistir a ficha ativa assinada, a sessão, as séries, as metas, os dados de atividade e o descanso no Room, com recuperação após interrupções e isolamento por conta.
- Preparar a lógica de finalização local, avanço da sequência e estados pendentes. A finalização continua condicionada às capturas obrigatórias, cuja interface será integrada na etapa 6.
- Acionar automaticamente a contagem de descanso, com controle de pausa, retomada, reinício, pulo e ajuste de duração, somente uma contagem ativa por vez e vibração de dois segundos ao término.
- Desenvolver toda a implementação das duas etapas antes da primeira compilação de verificação. Concentrar os testes nas regras e fluxos novos e dispensar a rodada de verificações que ficou pendente na etapa 3, conforme solicitado pelo usuário.

**Resultado das etapas 4 e 5:** APK e APK de teste compilados após a implementação completa, com três testes unitários direcionados e um teste instrumentado aprovados. O teste instrumentado utiliza o Room real com banco temporário e respostas HTTP simuladas, incluindo recuperação offline, expiração de autenticação e finalização com metadados de comprovação simulados. Esquema Room versão 1 exportado. A captura de fotos e a sincronização serão conectadas à execução nas etapas seguintes, e a vibração física em segundo plano será validada em dispositivo real.

### Etapas 6 e 7 — Comprovação fotográfica e sincronização no Android

Decisões aprovadas:

- CameraX para captura pela câmera traseira, com prévia, flash quando disponível, confirmação ou nova prévia. Mostrar a ação após cumprir as séries planejadas ou a meta de cardio. A foto já confirmada continua válida quando o usuário acrescenta séries extras. Solicitar a foto geral ao finalizar o treino.
- Contabilizar até cinco capturas confirmadas por comprovação. A análise online ocorre sem interromper o registro das séries; solicitar nova foto diante de resultado reprovado ou inconclusivo enquanto houver tentativas. Permitir a conclusão com análise pendente quando offline ou quando o serviço estiver indisponível, e manter o resultado após esgotar as tentativas.
- Comprimir e guardar temporariamente as fotos em arquivos privados. Sincronizar automaticamente ao capturar para análise e ao finalizar a sessão, restabelecer a conectividade ou autenticar novamente a conta. Utilizar WorkManager com conectividade disponível, tentativas progressivas e respeito aos prazos do servidor.
- Registrar primeiro as sessões finalizadas e enviar em seguida suas validações pendentes. Preservar a identidade dos registros nos reenvios, informar falhas e permitir nova tentativa manual na tela Início. Manter os dados em conflito até a sincronização ser confirmada e remover dados temporários após essa confirmação.
- Implementar as duas etapas antes de compilar. Executar verificações direcionadas com respostas simuladas, sem chamadas reais à OpenAI.

**Resultado das etapas 6 e 7:** APK debug e APK de teste compilados em uma rodada após a implementação completa. Três testes JUnit direcionados e um teste instrumentado foram aprovados. A verificação com Room real e respostas HTTP simuladas cobriu a compressão de JPEG, preservação da captura após série extra, retentativas, conflito e preservação, perda de resposta após envio e reenvio com o mesmo conteúdo, processamento posterior e descarte após `sync_complete`. O esquema Room versão 1 permaneceu estruturalmente idêntico; os campos de estado foram acrescentados ao conteúdo serializado com valores padrão. A captura com câmera física, o processamento real da IA e os agendamentos em segundo plano serão aferidos na validação integrada.

### Etapas 8 e 9 — Histórico, evolução corporal e lembretes no Android

Decisões aprovadas:

- Organizar a aba Histórico em seções de treinos, exercícios e evolução corporal. Listar as sessões por data, oferecer filtros por período e detalhe individual, com mesclagem dos treinos locais finalizados ainda pendentes e os já recebidos do servidor.
- Exibir a evolução de cargas máximas, séries e repetições por exercício e gráficos independentes de peso e altura, acompanhados dos registros individuais.
- Disponibilizar no Perfil a consulta das medidas mais recentes e o registro de peso e/ou altura, com data atual por padrão e seleção de datas anteriores. Reutilizar o UUID da medição em caso de falha de confirmação.
- Programar diariamente às 03:00 mensagens motivacionais alternadas em canal de alta importância, silencioso por padrão. O lembrete é habilitado inicialmente e pode ser desativado no Perfil, funciona offline, permanece após o treino e abre a aba Início quando tocado. O usuário pode dispensá-lo manualmente. Recuperar o agendamento após reinício, mudanças de fuso e permissões, e cancelar após logout.
- Concluir ambas as etapas antes de iniciar a compilação e concentrar a verificação em testes unitários direcionados e uma rodada instrumentada.

**Resultado das etapas 8 e 9:** APK debug e APK de teste compilados em uma rodada após a implementação completa. Três testes unitários direcionados e um teste instrumentado foram aprovados. A verificação cobriu mesclagem e agregação do histórico, datas, medições independentes, escala dos gráficos, consultas autenticadas, reenvio idempotente da medição, agendamento às 03:00, canal de alta importância silencioso, desativação e logout. O esquema Room versão 1 permaneceu estruturalmente idêntico. A aferição da notificação entregue às 03:00 e a interação visual completa ficam para a etapa 10.

## Fase 3 — Disponibilização

0. Preparar e validar o conteúdo inicial do catálogo e das fichas padrão. A organização dos modelos em fichas e a classificação dos exercícios poderão ser revistas após o uso inicial.
1. Configurar ambientes e hospedagem do backend no Render.
2. Configurar os segredos e credenciais de forma segura.
3. Revisar segurança, privacidade e controles de uso da API de IA.
4. Testar em dispositivo Android real.
5. Gerar o APK.

**Resultado da preparação do conteúdo inicial:** seed executada em desenvolvimento e validada mediante testes automatizados e MCP do Neon. O resultado e as decisões pendentes estão registrados em [PROGRESS.md](PROGRESS.md). A execução da seed administrativa com credenciais reais integra a configuração do ambiente de produção.

**Configuração de distribuição e conteúdo:** a URL HTTPS do Render foi definida como padrão de release do Android e o cliente Retrofit comprovou a conexão. O usuário aprovou o aviso de privacidade das fotos e as metas de cardio final de 20 minutos e 2 km em todos os cinco modelos. Os modelos existentes foram atualizados em desenvolvimento e produção preservando seus identificadores. A revisão de segurança incluiu o tratamento do IP de entrada pública do Render, com deploy e verificação de seu funcionamento. Os resultados estão registrados em [PROGRESS.md](PROGRESS.md).

**Resultado final da disponibilização para uso pessoal:** as 87 ilustrações licenciadas foram integradas ao catálogo e publicadas em desenvolvimento e produção. O APK 0.1.0 foi gerado e assinado com chave de distribuição própria, com verificação de assinatura, alinhamento, versão, URL de produção e recursos internos. O teste em aparelho físico será realizado pelo próprio usuário após a entrega, por sua decisão. Consulte o [progresso](PROGRESS.md) e os [créditos das ilustrações](EXERCISE_IMAGES.md).

## Atualização 1.1

Roteiro definido após o primeiro uso do APK 0.1.0 em duas etapas. A etapa 1 abrange critérios de compatibilidade fotográfica entre fabricantes, modalidade de carga por série e conclusão compensada do cardio. A etapa 2 abrange a recuperação idempotente da renovação de sessão e a ampliação das permissões administrativas aprovadas, incluindo dispensa de provas e metas físicas. Ambas foram implementadas em desenvolvimento com migrations `0008` e `0009`. O código de versão da distribuição é `2` e sua identificação `1.1`. Consulte as decisões e resultados em [FIRST_USE_FEEDBACK.md](FIRST_USE_FEEDBACK.md) e os resultados de código, testes e migrations em [PROGRESS.md](PROGRESS.md).

## Próxima atualização — notificações e configurações

Escopo aprovado para a versão **1.2** (código Android 3), após a publicação da versão 1.1 e antes do segundo teste em aparelho físico. O usuário confirmou a entrega do lembrete às 03:00 no uso real e optou por personalizar as mensagens e aumentar a persistência. As decisões funcionais estão em [REQUIREMENTS.md](REQUIREMENTS.md#rf-05--descanso-e-cronômetros) e [RF-06](REQUIREMENTS.md#rf-06--ciclo-diário-e-motivação), com as decisões técnicas em [ARCHITECTURE.md](ARCHITECTURE.md#próxima-atualização--decisões-aprovadas) e o estado de implementação em [PROGRESS.md](PROGRESS.md).

### Etapa 1 — Notificação interativa de treino em andamento

- Implementar notificação silenciosa persistente desde o início da sessão até sua finalização ou cancelamento, com promoção Live Updates quando disponível e alternativa nos demais dispositivos.
- Exibir estado do treino, exercício e próxima série, aquecimento, cardio, comprovações e finalização. Aplicar a seleção flexível de exercício ativo aprovada e preservar o estado após interrupções.
- Exibir o cronômetro regressivo em tempo real e as ações Pausar/Retomar, Pular e Reiniciar, reutilizando os controles do aplicativo. Abrir os formulários de registro de série, aquecimento e cardio e a câmera da próxima comprovação diretamente pelas ações correspondentes. Tocar no conteúdo abre o treino.
- Verificar início, retomada, execução fora de ordem, séries extras, correções, mudança de exercício, descanso ativo e pausado, término em segundo plano, interação pelos botões, recuperação offline, finalização, cancelamento e isolamento entre contas. Conferir a apresentação promovida e convencional em dispositivos compatíveis, considerando permissões e restrições de ordenação do sistema.

### Etapa 2 — Configurações, persistência do lembrete e mensagens personalizadas

- Criar tela Configurações no Perfil com temas claro, escuro e sistema, acesso ao lembrete de treino e às mensagens motivacionais, e logout com confirmação. Manter as medidas e demais ações do Perfil.
- Criar a página de mensagens com título, descrição, contador, botão com margens laterais e lista com edição, exclusão e reordenação por alça de arraste. Limites de 15 mensagens por conta e 200 caracteres por mensagem.
- Implementar armazenamento e autorização no backend, migration Alembic revisada e cache local por conta. Exigir conexão para adicionar, editar, excluir e reordenar. Preservar a sequência após alterações, seguir a próxima mensagem ainda não exibida após falhas de entrega e usar a lista padrão quando vazia. Alterações entram em vigor no próximo lembrete.
- Tornar o lembrete das 03:00 ongoing e silencioso. Disponibilizar a ação explícita de dispensa após a finalização do treino do dia, incluindo a finalização offline. Manter a notificação até a dispensa manual, respeitando o comportamento do Android a partir da API 34.
- Verificar navegação, temas persistidos, logout confirmado, limites, autorização, ordenação, persistência e recuperação de mensagens por conta, indisponibilidade de rede, rotação sem repetição decorrente de reorganização, lista vazia, lembretes offline e ação de dispensa antes e após a conclusão diária. Validar a migration em desenvolvimento e testes e preparar a distribuição somente após alinhar a publicação com o usuário.

## Fluxo de trabalho

- Cada etapa inclui código, testes e migrations do Alembic quando houver mudanças estruturais.
- Inspecionar e validar o banco via MCP do Neon e consultar a documentação atualizada via Context7 conforme necessário.
- Revisar migrations antes de aplicá-las e obter autorização explícita para operações destrutivas.
- Registrar as decisões pendentes quando forem discutidas e manter os requisitos e a arquitetura atualizados.
