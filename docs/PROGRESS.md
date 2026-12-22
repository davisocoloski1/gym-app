# Progresso do desenvolvimento

**Último marco:** Fase 3 — Disponibilização. URL HTTPS definitiva configurada no Android, aviso fotográfico aprovado pelo usuário e fichas padrão completadas em desenvolvimento e produção. Ajuste de identificação do IP no proxy do Render implementado e testado localmente, aguardando publicação. A implementação funcional do MVP está concluída (backend 8/8, Android 9/9 etapas de implementação). A etapa 10 do Android teve validação parcial aprovada e foi encerrada por decisão do usuário. A validação ampliada da etapa 3 também permanece dispensada.

Este arquivo registra o estado atual de implementação. As regras de negócio, contratos e critérios detalhados permanecem em [REQUIREMENTS.md](REQUIREMENTS.md), [ARCHITECTURE.md](ARCHITECTURE.md) e [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md).

## Funcionalidades concluídas

- **Backend:** API REST, autenticação e autorização, catálogo de exercícios, gerenciamento de fichas e treinos, registro e sincronização de sessões, cardio e aquecimento, validação fotográfica pela OpenAI, histórico e registros corporais. Todos os módulos do MVP possuem implementação e testes.
- **Conteúdo inicial:** seed transacional e idempotente com 14 grupos musculares, 87 exercícios (81 de musculação e seis de cardio), cinco fichas padrão e 13 treinos de musculação. Inseridos 78 exercícios planejados. A seed foi executada duas vezes na branch `development`, preservando a conta existente e sem gerar duplicidades. Consulte os [procedimentos do backend](../backend/README.md#seed-do-catálogo-e-das-fichas-padrão).
- **Hospedagem:** código publicado em `main` no GitHub, Web Service `gym-app-api` em funcionamento no plano Free do Render, região Virginia. A base da API é `https://gym-app-api-h28c.onrender.com/api/v1/`. As verificações de saúde da API e do banco de produção responderam com sucesso via HTTPS. O redirecionamento HTTP para HTTPS foi confirmado (301).
- **Administração:** criada a conta administrativa de produção por meio da seed existente, com senha gerada de forma segura e entregue ao usuário. A autenticação HTTPS confirmou o perfil administrativo, a consulta dos 87 exercícios e das cinco fichas padrão. A sessão de verificação foi encerrada.
- **Integração de produção Android:** URL padrão de release definida como `https://gym-app-api-h28c.onrender.com/api/v1/`. BuildConfig de release conferido, código Kotlin de release compilado e teste Retrofit real de saúde aprovado. HTTPS respondeu 200 para API e banco; HTTP redirecionou para HTTPS e as consultas protegidas sem autenticação retornaram 401.
- **Fichas padrão:** cardio final na esteira de 20 minutos e 2 km no último treino de cada modelo. Os cinco registros foram atualizados e verificados via MCP do Neon em `development` e `production`, preservando os 13 treinos, 78 exercícios planejados e os identificadores existentes. A seed inicial foi atualizada e validada na branch `testing`.
- **Privacidade:** aviso aprovado e exibido no cadastro e na câmera. Revisados autenticação, autorização, armazenamento de segredos, limites de análise e descarte das fotos. A configuração global do Render foi explicitamente definida em 200 chamadas diárias, a entrar em vigor no próximo deploy.
- **Android:** projeto `Gym App` (`com.davi.gymapp`), navegação autenticada pelas quatro abas principais, temas claro e escuro, estrutura MVVM/Hilt e cliente Retrofit. Cadastro, login automático após cadastro, recuperação de sessão, renovação coordenada de tokens, armazenamento criptografado, consulta do perfil, logout online e tratamento de falhas implementados e validados.
- **Execução local e descansos:** tela de treino com registro e correção de séries e cargas, séries extras, progresso, aquecimento e cardio manuais. Room guarda o planejamento assinado, a sessão em andamento e sessões finalizadas pendentes por conta. Cronômetros independentes com acionamento automático, ajustes, pausa, retomada, reinício, pulo e solicitação de vibração em segundo plano.
- **Captura e sincronização:** CameraX, prévia, confirmação, flash quando disponível, compressão JPEG, validação imediata ou pendente e até cinco capturas confirmadas por comprovação. As séries extras preservam a fotografia já confirmada. A interface permite finalizar o treino e acompanha os envios pendentes e falhas. WorkManager coordena a sincronização por conta, com reenvio idempotente, retomada após conexão e reautenticação e limpeza dos dados temporários após confirmação.
- **Histórico e evolução:** aba Histórico com sessões e detalhes, filtro por período, combinação dos registros pendentes e remotos, evolução por exercício e gráficos independentes de peso e altura. O Perfil exibe as medidas mais recentes e permite registrar medidas atuais ou de datas anteriores, com reenvio idempotente.
- **Lembretes motivacionais:** programação diária às 03:00 no fuso local, mensagens alternadas, canal de alta importância silencioso por padrão, controles no Perfil, recuperação do agendamento e cancelamento após logout. Tocar na notificação conduz à aba Início, mantendo o lembrete disponível para dispensa pelo usuário.
- **Ambiente:** Android Studio, Gradle Wrapper, SDK Android 17 e emulador AOSP instalados localmente. CPython e uv disponíveis para o backend. Consulte os [procedimentos Android](../android/README.md) e [backend](../backend/README.md).

## Funcionalidades parcialmente implementadas

| Funcionalidade | Situação |
| --- | --- |
| Catálogo, fichas e treinos | Implementação Android integrada ao backend, incluindo a ficha ativa persistida localmente. A rodada instrumentada ampliada da etapa 3 foi dispensada pelo usuário. |
| Validação integrada no dispositivo | A etapa 10 confirmou cadastro com login automático, cópia e ativação de ficha padrão, início de treino, registro de séries, sugestão da carga anterior, término do descanso em segundo plano e captura com prévia pelo CameraX. Os cenários restantes foram dispensados pelo usuário. Os testes direcionados anteriores de Room, validação simulada e sincronização continuam registrados. |
| Histórico, evolução e lembretes | Implementados. Consultas, reenvio de medidas e configuração do alarme e do canal foram verificados com Room real e respostas simuladas. A interação visual completa e a entrega efetiva da notificação às 03:00 não foram verificadas na etapa 10. |

## Funcionalidades pendentes

- **Ponto de retomada:** Fase 3 — Disponibilização. Concluir a publicação do ajuste de segurança e avançar para as três etapas finais.
- Revisão das fichas padrão e da classificação dos exercícios após o uso inicial e seleção das imagens anatômicas licenciadas. O conteúdo inicial, incluindo metas de cardio, está disponível no banco de produção.
- Funcionalidades e definições adiadas no [backlog de requisitos](REQUIREMENTS.md#5-backlog-e-decisões-em-aberto), incluindo SMTP e recuperação de senha.

## Decisões técnicas e pontos de retomada

- A fase de disponibilização utiliza o repositório GitHub `davisocoloski1/gym-app` (branch `main`, formato SHA-256), o Web Service Python no plano gratuito do Render e a branch `production` do Neon. A configuração privada de produção fica em `backend/.env.production`, ignorada pelo Git, com segredo JWT exclusivo. Os segredos do serviço são configurados nas variáveis de ambiente do Render. As instruções de implantação estão no [README do backend](../backend/README.md#produção-no-render).
- O usuário confirmou os limites atuais da análise fotográfica: 50 chamadas por conta e 200 chamadas globais por ambiente em janela móvel de 24 horas. O limite global permanece configurável por `OPENAI_GLOBAL_DAILY_LIMIT`. Os testes de integração confirmaram limites e reenvios com provedor simulado. Nenhuma nova chamada real foi executada.
- O conteúdo inicial agrupa os 13 modelos de musculação nas fichas ABCD — Musculação, Pernas e abdômen, Push, Pull e Legs, Upper e Lower e Full Body. A organização, a seleção e a ordem dos exercícios, os equipamentos e os grupos musculares secundários são iniciais e poderão ser alterados após os testes do usuário. O modelo de treino exclusivo de cardio foi adiado por decisão do usuário.
- Preservar três séries por exercício, com quatro séries no primeiro exercício do primeiro treino de cada ficha, e os padrões já aprovados de 8 a 12 repetições e descansos de 60 e 120 segundos. O usuário definiu 20 minutos e 2 km de esteira no último treino de cada ficha.
- O controle de tentativas no Render usa o endereço `CF-Connecting-IP` da entrada pública do Cloudflare, com chave compartilhada em caso de ausência ou valor inválido. A requisição pública com esse cabeçalho fornecido manualmente foi rejeitada na borda com HTTP 403. O serviço é único no workspace e não possui consumidores privados. A política de privacidade e os termos de uso completos ainda serão definidos antes de disponibilizar a outras pessoas.
- A [arquitetura de autenticação Android](ARCHITECTURE.md#autenticação-no-android) registra as decisões aprovadas e o tratamento de perdas de resposta durante a renovação de tokens rotativos. O módulo de autenticação está em `android/app/src/main/java/com/davi/gymapp/auth/`.
- `TrainingRepository` integra o catálogo e as fichas pela sessão de `AuthRepository.authorized(accountId, request)`. O `GymApi` permanece dedicado à consulta de saúde. `ExecutionRepository` integra os registros locais, a situação diária e os cronômetros no pacote `execution/`. O esquema Room versão 1 está exportado em `android/app/schemas/`.
- A expiração permite continuar o treino em andamento da conta anterior, com novo login obrigatório para iniciar outro e voltar a enviar os registros. `WorkoutSyncRepository` integra a API de sessões e comprovações, e `WorkoutSyncWorker` mantém o trabalho persistente por conta. `PhotoFiles` gerencia JPEGs privados temporários. Após a confirmação de `sync_complete`, o dispositivo elimina a sessão e suas fotos temporárias, mantendo a referência mínima ao dia concluído e a ficha ativa atualizada.
- `HistoryRepository` e `HistoryViewModel` integram os contratos de histórico, medição e evolução. As sessões pendentes são provenientes do Room e deduplicadas por UUID; as consultas remotas são paginadas em memória. Uma tentativa de medição sem confirmação mantém localmente o conteúdo e UUID até o reenvio bem-sucedido ou rejeição definitiva. `DailyReminder` mantém as preferências por conta e agenda alarmes no horário local, com alternativa inexata quando necessário e acompanhamento do estado de autenticação em toda a aplicação.
- Reutilizar o ambiente local em `.tools/`. Os processos temporários do FastAPI de teste e do emulador foram encerrados após a validação. Para novos testes, iniciar o backend local e o AVD `GymAppApi37` conforme os READMEs. Usar `backend/.env` em desenvolvimento e o servidor de integração com `backend/.env.test` para testes que criam contas.
- A etapa 10 reutilizou o APK debug e não realizou novas compilações nem alterações no código de produção. O servidor `backend/tests/android_auth_server.py` recebeu o modo opcional `GYM_TEST_MVP=true`, com ficha temporária e respostas fotográficas simuladas (reprovada, inconclusiva e aprovada), além de serialização do acesso à conexão de teste durante toda a dependência de banco. A automação auxiliar do emulador está em `.tools/mvp-ui.py`.

## Problemas conhecidos e limitações

- Android Lint apresentou seis avisos de atualização de dependências e nenhum erro na etapa 2. Na primeira rodada da etapa 3, houve três avisos adicionais de interface e recursos, corrigidos posteriormente. O Lint final e a rodada instrumentada ampliada da etapa 3 foram dispensados pelo usuário. O último servidor temporário da etapa 3 foi afetado por `PendingRollbackError` e encerrado.
- Na compilação das etapas 8 e 9, houve um aviso de depreciação do `TabRow` do Material 3, sem erros de compilação.
- O APK de desenvolvimento usa o backend local. A configuração de release já aponta para o Render e o APK de distribuição assinado será preparado na etapa final.
- O plano gratuito do Render suspende o serviço após inatividade, podendo aumentar a latência da próxima requisição. A efetividade dos controles em uso contínuo será acompanhada nos testes reais de uso.
- Na verificação geral do Ruff durante a disponibilização, o servidor auxiliar preexistente `backend/tests/android_auth_server.py` apresentou seis apontamentos de lint e formatação. O código de aplicação e os arquivos novos da seed passaram nas verificações.
- A build debug atual usa a URL padrão do emulador. Uma build para teste em celular pela rede Wi-Fi pode ser gerada com a URL local correspondente, conforme o README Android.
- A conexão HTTP local exige permissão de rede local no Android 17, tratada na build de desenvolvimento. A prioridade e a entrega exata de notificações dependem do sistema operacional e das permissões, conforme a arquitetura.
- A câmera traseira emulada capturou e exibiu a prévia da fotografia. A conclusão do treino online com validação fotográfica, a execução offline com sincronização automática, a navegação completa do histórico/gráficos/medidas e a simulação da chegada das 03:00 foram dispensadas na etapa 10. A câmera e o flash físicos, a latência real da IA e os agendamentos do WorkManager em condições reais permanecem sem validação em aparelho físico.
- O emulador confirmou o término do descanso em segundo plano e registrou uma vibração de 2000 ms em uso de alarme. A vibração física em aparelho real ainda não foi aferida. Conflitos de sincronização mantêm os dados locais disponíveis para nova tentativa e a limpeza ocorre após a confirmação do servidor.
- O agendamento do lembrete diário, o canal silencioso e o cancelamento no logout já foram verificados nos testes direcionados. A entrega real às 03:00, a exibição com permissões variadas e a abertura da aba Início pelo lembrete ficaram sem validação integrada por decisão do usuário.

## Testes e migrations

Resultados das últimas verificações de cada componente.

| Componente | Último resultado confirmado |
| --- | --- |
| Backend | Fase 3: 40 testes automatizados aprovados com a branch `testing`, incluindo identificação do IP no Render, limites de análise, seed e cópia das fichas completas pela API. Uma verificação real da OpenAI foi excluída da rodada. Ruff e formatação aprovados no código de aplicação e testes alterados. Na etapa 8 foram realizadas seis chamadas reais à OpenAI, aprovadas (1,06–2,84 s). |
| Hospedagem | Primeiro deploy no Render concluído com status `live` (commit `de4e5d268fc8`). Os endpoints `/api/v1/health` e `/api/v1/health/db` responderam com sucesso via HTTPS, e o HTTP respondeu com redirecionamento 301. O MCP do Render confirmou as oito variáveis necessárias. Nenhuma chamada real à OpenAI foi executada nesta etapa. |
| Administração em produção | Seed executada com sucesso. Login HTTPS, perfil administrativo, consultas autenticadas do catálogo e das fichas padrão e logout confirmados. O MCP do Neon confirmou um administrador correspondente à conta criada e nenhuma sessão ativa após o logout. |
| Android | Fase 3: compilação Kotlin de release e teste Retrofit de saúde HTTPS no Render aprovados. Etapa 10: validação manual parcial no `GymAppApi37` com backend FastAPI e PostgreSQL de teste. Confirmados cadastro/login, ficha ativa, início de treino, séries, descanso em segundo plano (vibração registrada de 2000 ms) e captura/prévia pela câmera emulada. A validação restante foi dispensada pelo usuário. |
| Alembic e Room | Head Alembic `0007` validado nas branches `development`, `testing` e `production`. Em produção, a cadeia completa foi revisada e aplicada ao banco vazio, e `alembic check` não detectou divergências. A inclusão do conteúdo não exigiu novas migrations nem alterações na versão 1 do Room. |
| Dados iniciais | O MCP do Neon confirmou em `development` os 14 grupos, 87 exercícios, 128 associações musculares secundárias, cinco fichas padrão, 13 treinos e 78 exercícios planejados. Uma conta comum preexistente foi preservada. Em `production`, o seed inseriu os mesmos totais de catálogo e planejamento, e o reenvio inseriu zero registros. A branch `testing` permaneceu sem registros de catálogo, fichas ou usuários após a reversão dos testes. |

O [APK de desenvolvimento](../android/app/build/outputs/apk/debug/app-debug.apk) é um artefato local regenerável. Os detalhes dos testes reais e o histórico das migrations constam do [roteiro](IMPLEMENTATION_PLAN.md#etapa-8--validação-integrada). A chave da OpenAI foi configurada e validada no ambiente privado do backend. Os testes reais exigem autorização e habilitação explícita.

## Próximas etapas recomendadas

Após publicar o ajuste de segurança, alinhar as três etapas finais da [Fase 3 — Disponibilização](IMPLEMENTATION_PLAN.md#fase-3--disponibilização):

1. Selecionar ilustrações anatômicas licenciadas para o catálogo.
2. Gerar e assinar o APK de distribuição com o endereço definitivo.
3. Testar em aparelho físico e rever o conteúdo após o uso inicial.

A etapa 10 do Android permanece encerrada por decisão do usuário.
