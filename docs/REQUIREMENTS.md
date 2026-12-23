# Requisitos do aplicativo de gerenciamento de treinos

## 1. Objetivo e escopo

O aplicativo permite que usuários organizem fichas, executem treinos de musculação, registrem desempenho, acompanhem a evolução corporal e recebam estímulos para manter uma rotina de treinamento. O uso inicial será pessoal, com suporte a amigos, familiares e outras pessoas que venham a instalar o aplicativo.

O MVP é um aplicativo Android com contas individuais, gerenciamento de fichas, registro de treinos online e offline, comprovação fotográfica com validação automática e lembretes diários.

Este documento descreve o escopo aprovado, incluindo funcionalidades previstas nas etapas restantes. O estado de implementação e as pendências estão em [PROGRESS.md](PROGRESS.md).

## 2. Conceitos do domínio

| Conceito | Significado |
| --- | --- |
| Usuário | Conta individual que possui seus próprios dados, fichas e registros. |
| Exercício | Item reutilizável do catálogo compartilhado do aplicativo. |
| Ficha | Conjunto de treinos. Pode ser uma ficha padrão oferecida pelo aplicativo ou uma ficha personalizada do usuário. |
| Treino | Conjunto ordenado de exercícios planejados pertencente a uma ficha (por exemplo, Treino A). |
| Exercício planejado | Exercício integrante de um treino, com séries e repetições planejadas. |
| Sessão de treino | Execução de um treino em determinada data, com seus resultados efetivos. |
| Exercício executado | Registro do progresso de um exercício durante uma sessão. |
| Série executada | Registro da carga utilizada e das repetições realizadas em uma série. |
| Comprovação fotográfica | Captura feita pela câmera para verificar a compatibilidade do aparelho ou ambiente, com resultado de validação por IA. |
| Registro corporal | Dados de peso corporal e altura do usuário. |

Por exemplo, uma ficha de hipertrofia pode conter os treinos A, B e C, cada um com seu próprio conjunto de exercícios.

## 3. Requisitos funcionais

### RF-01 — Contas e autenticação

- Permitir o cadastro de qualquer pessoa que tenha acesso ao aplicativo.
- Solicitar nome, e-mail e senha no cadastro. A senha deve conter pelo menos 12 caracteres, incluindo ao menos um número e um símbolo.
- Permitir o acesso após o cadastro sem exigir verificação de e-mail nesta fase.
- Permitir login e logout com e-mail e senha, por meio da autenticação implementada no próprio backend.
- Manter uma única sessão autenticada por conta. Um novo login bem-sucedido revoga a sessão anterior; o logout revoga a sessão atual.
- No Android, realizar login automático após cadastro bem-sucedido, disponibilizar as abas principais depois da autenticação e apresentar nome, e-mail e perfil administrativo quando aplicável na aba Perfil. Na versão 1.2, mover a ação de saída para Configurações, acessível pelo Perfil, com confirmação antes do logout. O logout exige conexão para revogar a sessão.
- Manter a sessão autenticada por até 90 dias a partir do login, com access tokens de 15 minutos, renovação transparente e rotação dos refresh tokens. Solicitar novo login após o prazo da sessão.
- Recuperar automaticamente uma renovação iniciada cuja resposta se perdeu, inclusive após reiniciar o aplicativo ou restabelecer a rede. Reapresentar somente a mesma operação com sua chave secreta de recuperação. Exigir novo login se a sessão estiver inválida, revogada ou expirada, ou se a recuperação segura for impossível.
- Preservar os treinos pendentes de usuários previamente autenticados mesmo quando a autenticação expirar durante a execução offline. Renovar a autenticação ou solicitar novo login quando necessário antes da sincronização.
- Uma sessão ainda dentro do prazo absoluto permite continuar a execução offline a partir da ficha ativa local mesmo quando o access token estiver expirado. Após 90 dias, permitir concluir o treino em andamento e exigir novo login antes de iniciar outro. Preservar os treinos pendentes da conta correspondente também em caso de logout ou troca de conta no dispositivo.
- Prever a recuperação de senha por e-mail utilizando SMTP. A implementação do envio de e-mails e do fluxo dependente dessa integração ficará no backlog.
- Aplicar proteção contra tentativas abusivas de autenticação.
- Manter os dados pessoais, as fichas, as sessões de treino e o histórico isolados por conta.
- Distinguir contas de usuário comum e de administrador. As permissões administrativas para gerenciamento do catálogo devem ser verificadas pelo backend.
- Criar contas comuns pelo cadastro público e inicializar o primeiro administrador por uma seed restrita ao ambiente do backend.

### RF-02 — Catálogo de exercícios

- Disponibilizar um catálogo compartilhado de exercícios para composição dos treinos.
- Registrar em cada exercício um UUID, nome, grupo muscular principal, grupos musculares secundários, tipo de equipamento, equipamento utilizado, descrição opcional e status ativo ou inativo.
- Padronizar os grupos musculares do catálogo em uma tabela própria, gerenciada por administradores. Cada exercício terá um grupo principal e poderá possuir vários grupos secundários.
- Permitir pesquisa por nome e filtros por grupo muscular e equipamento.
- Permitir aos administradores cadastrar, consultar, editar e desativar exercícios e suas informações. A exclusão do catálogo será lógica, com preservação dos registros históricos associados ao exercício.
- Permitir aos usuários comuns consultar e selecionar exercícios disponibilizados no catálogo para personalizar fichas, com alterações do catálogo reservadas aos administradores.
- Impedir novas seleções de exercícios desativados e permitir continuar executando as fichas existentes que já os contenham.
- Prever imagens ilustrativas estáticas dos exercícios, obtidas de fontes existentes na internet, com estilo anatômico em tons neutros e destaque cromático para os músculos trabalhados. A referência fornecida pelo usuário define a direção visual. Utilizar imagens com autorização de uso e atribuição quando aplicável, sem geração por IA.
- Disponibilizar o conteúdo inicial do catálogo e das fichas padrão definido na fase de disponibilização, sujeito a revisão após o uso inicial.

### RF-03 — Fichas e treinos

- Disponibilizar fichas padrão reutilizáveis.
- Reservar o cadastro, a edição e o gerenciamento das fichas padrão aos administradores.
- Permitir que o usuário copie uma ficha padrão e personalize sua própria cópia.
- Permitir criar, consultar, editar e excluir fichas e seus treinos personalizados com exercícios do catálogo.
- Permitir possuir várias fichas, com somente uma ficha ativa por usuário.
- Ativar automaticamente a primeira ficha criada ou copiada pelo usuário e permitir a troca da ficha ativa quando houver conexão.
- Permitir nome e descrição opcional da ficha, assim como nome e ordem dos treinos que a compõem.
- Organizar os treinos da ficha em uma sequência cíclica de execução, por exemplo, A → B → C → A, independentemente dos dias da semana.
- Avançar automaticamente na sequência após a finalização de um treino, permitindo também a seleção manual de outro treino da ficha ativa.
- Permitir definir a ordem dos exercícios, a quantidade de séries, os intervalos de repetições planejadas e os tempos de descanso.
- Usar 8 a 12 repetições como intervalo padrão por exercício, permitindo personalizar os limites do planejamento.
- Permitir planejar atividades de cardio em treinos selecionados da ficha, com tipos como esteira e bicicleta. Toda ficha deve possuir pelo menos um treino com cardio atribuído.
- Classificar os exercícios do catálogo em musculação e cardio. O cardio final será planejado com duração e distância e executado após a musculação; o aquecimento em equipamento de cardio poderá ser planejado antes da musculação com limite de 10 minutos.
- Permitir salvar e ativar fichas sem cardio com aviso de incompletude, bloqueando a execução até haver pelo menos um cardio devidamente planejado na ficha.
- Permitir salvar fichas incompletas e informar na interface quando sua construção ou a definição de algum treino estiver incompleta.
- Permitir ativar fichas incompletas com aviso e impedir a execução de treinos incompletos.
- Excluir fichas logicamente, preservando as referências necessárias aos registros históricos.
- Ao excluir a ficha ativa, manter o usuário sem ficha ativa até que escolha outra.
- Preservar o histórico já registrado quando uma ficha ou um treino for alterado ou excluído posteriormente.

### RF-04 — Execução e registro

- Permitir iniciar uma sessão a partir de um treino da ficha ativa.
- Manter somente uma sessão em execução por vez e limitar a conclusão a um treino de academia por dia de treino.
- Registrar as séries realizadas, as repetições efetivas e a carga utilizada em cada série.
- A partir da versão 1.1, registrar o marcador **Carga por lado** em cada série. Marcado, o valor representa cada lado ou halter. Desmarcado, representa a carga total do equipamento, incluindo a barra e as anilhas quando aplicável. O peso corporal fica fora desse valor. Sugerir a modalidade da última série do exercício e adotar carga total inicialmente. Nos exercícios unilaterais, registrar as repetições por lado. Preservar a carga digitada sem multiplicação automática e permitir corrigir o marcador durante a execução. Os registros anteriores têm modalidade desconhecida.
- Permitir corrigir as cargas e repetições registradas durante a execução, preservando o planejamento original da sessão.
- Permitir séries adicionais, sem alterar a quantidade de séries planejadas usada no cálculo de conclusão dos exercícios.
- Permitir o acompanhamento do progresso dos exercícios e do treino em execução.
- Apresentar a execução em uma tela dedicada, com os exercícios na ordem planejada e liberdade para alternar entre eles. Sugerir a carga e as repetições da última série registrada no mesmo exercício. Permitir o registro manual da duração e distância de aquecimento e cardio.
- Considerar concluído um exercício quando todas as suas séries planejadas tiverem sido cumpridas.
- Permitir finalizar a sessão quando pelo menos 75% dos exercícios planejados estiverem concluídos e as capturas fotográficas obrigatórias tiverem sido realizadas.
- Permitir ao administrador aprovar expressamente exceções independentes à conclusão da musculação abaixo de 75% e à meta de cardio. Exibir o resultado físico efetivamente registrado. O limite diário e avanço da sequência seguem a regra geral. As permissões valem somente para sessões da própria conta.
- Calcular a conclusão da musculação separadamente do cardio. Quando houver cardio final planejado, sua conclusão é obrigatória e exige 100% de uma meta (duração ou distância) e pelo menos 65% da outra, em ambos os sentidos, inclusive quando as duas forem atingidas. Aplicar os limites inclusivos em segundos e metros, preservar os valores reais e liberar a comprovação fotográfica somente após a conclusão. O aquecimento possui limite de 10 minutos e seu registro não entra no cálculo de conclusão.
- Permitir cancelar uma sessão que não atingiu 75%, descartando seus dados temporários após confirmação do usuário. O cancelamento não conta como treino concluído.
- Preservar sessões finalizadas sem permitir sua edição ou exclusão no MVP.
- Avançar na sequência após a finalização local, inclusive offline. Uma reprovação fotográfica posterior não interrompe esse avanço.

O percentual de conclusão é calculado pelo número de exercícios concluídos dividido pelo total de exercícios planejados na sessão. Assim, um treino com oito exercícios exige pelo menos seis concluídos. Quando a multiplicação do total por 0,75 não for inteira, a quantidade mínima é arredondada para cima.

O MVP permite finalizar uma sessão parcialmente executada dentro desse limite. A exigência de justificativa para os exercícios não realizados será discutida posteriormente.

### RF-05 — Descanso e cronômetros

Disponibilizar cronômetros com tempos independentes e configuráveis no treino.

| Tipo de descanso | Duração padrão | Limite de duração configurável |
| --- | --- | --- |
| Entre séries do mesmo exercício | 60 segundos | 3 minutos (180 segundos) |
| Entre exercícios | 120 segundos | 5 minutos (300 segundos) |

Ao terminar o descanso, o aplicativo deve solicitar uma vibração contínua de dois segundos, inclusive quando o usuário estiver em outro aplicativo. O comportamento deve respeitar as capacidades do dispositivo, as permissões e as restrições do Android.

O cronômetro inicia automaticamente ao registrar uma série, usando o descanso entre séries ou entre exercícios quando a quantidade planejada é atingida. Somente um descanso fica ativo por vez. Permitir pausar, retomar, reiniciar e pular o descanso. O usuário pode ajustar os dois tempos durante a sessão, dentro dos respectivos limites. O valor zero desativa o descanso daquele tipo. Ao terminar, indicar o término visualmente e vibrar, sem iniciar outro cronômetro automaticamente.

**Versão 1.2, etapa 1 — notificação de treino em andamento:**

- Exibir automaticamente uma notificação silenciosa com o título **Treino em andamento** durante a sessão, removendo-a ao finalizar ou cancelar. Buscar a maior proeminência permitida pelo Android, com Live Updates em dispositivos compatíveis e notificação persistente convencional nos demais.
- Durante o descanso, exibir **Descanso ativo** e a contagem regressiva em minutos e segundos, atualizada em tempo real, com as ações Pausar, Pular e Reiniciar. Quando pausado, exibir **Descanso pausado** e o tempo restante, substituindo Pausar por Retomar. As ações funcionam diretamente na notificação e mantêm a vibração existente ao término.
- Fora do descanso, exibir o nome do exercício ativo seguido de **Série n**, em que n representa a próxima série. Começar pelo primeiro exercício planejado, respeitando o aquecimento quando previsto. Registrar uma nova série de outro exercício torna esse exercício ativo, inclusive ao registrar séries extras. Ao atingir as séries planejadas, selecionar o primeiro exercício ainda incompleto na ordem do treino. Atualizar a seleção ao corrigir ou remover registros quando pertinente.
- Exibir **Aquecimento** até seu registro ou início da musculação, **Cardio final** quando cabível, **Comprovação fotográfica pendente** quando restarem comprovações dos exercícios ou cardio concluídos, e **Aguardando finalização** quando restar finalizar a sessão.
- Tocar no corpo da notificação abre a tela do treino. As ações Registrar série, Registrar aquecimento e Registrar cardio abrem diretamente os respectivos formulários existentes, com sugestões de carga e repetições ou campos de duração e distância aplicáveis. A ação Tirar foto abre diretamente a câmera do aplicativo para a próxima comprovação pendente. Na finalização, oferecer Abrir treino. As mesmas regras de validação e autorização da tela se aplicam às ações da notificação.

### RF-06 — Ciclo diário e motivação

- Considerar o dia de treino como o intervalo iniciado às 03:00 e encerrado às 03:00 do dia seguinte, tendo como referência o horário local do usuário.
- Atribuir uma sessão ao dia de treino de seu início, mesmo quando ela terminar após a virada do ciclo.
- Permitir apenas uma sessão finalizada por usuário em cada dia de treino, considerando o ciclo das 03:00 às 03:00.
- Programar diariamente a notificação motivacional para as 03:00, inclusive nos dias sem treino.
- Configurar a notificação como de alta importância para dar destaque ao lembrete.
- Manter o lembrete após a conclusão do treino, sem remoção automática pelo aplicativo em razão dessa conclusão.
- Alternar mensagens motivacionais curtas. O canal de alta importância será silencioso por padrão, sujeito às configurações do usuário no sistema. Tocar no lembrete abre a aba Início. Na versão 1.2, configurar `setOngoing(true)` e disponibilizar uma ação explícita de dispensa apenas depois da finalização do treino do dia, inclusive quando finalizado localmente sem conexão. A conclusão não remove o lembrete automaticamente. O Android 14 e versões posteriores podem permitir a dispensa por gesto mesmo antes da conclusão.
- Habilitar os lembretes por padrão e permitir sua ativação ou desativação. Na versão 1.2, mover os controles do Perfil para a página Lembrete de treino em Configurações. Mantê-los disponíveis offline, interrompê-los após logout e recuperar o agendamento após reinicialização, mudança de fuso horário ou recuperação das permissões.

**Versão 1.2, etapa 2 — configurações e mensagens personalizadas:**

- Disponibilizar Configurações a partir do Perfil, com seleção de tema claro, escuro ou conforme o sistema, acesso às páginas Lembrete de treino e Mensagens motivacionais personalizadas, e ação Sair com confirmação.
- Na página de mensagens, apresentar título, breve descrição, botão **Adicionar mensagem** em toda a largura disponível com margens laterais, contador de mensagens e lista ordenada com opções de edição e exclusão.
- Permitir até 15 mensagens de até 200 caracteres por conta. Permitir reordenar a lista por uma alça de arraste vertical, sustentando o dedo na alça para mover a mensagem. Preservar a ordem salva e sincronizá-la com o backend.
- Utilizar uma mensagem por dia no lembrete das 03:00, começando pela primeira na ordem cadastrada e retornando ao início após a última. Manter a continuidade do ciclo quando a lista for reorganizada ou editada, sem reiniciar pela primeira mensagem. Ao excluir uma mensagem, preservar a sequência das restantes. Após dias sem entrega, retomar pela próxima mensagem ainda não exibida. Alterações feitas durante o dia entram em vigor no próximo lembrete. Com lista vazia, utilizar as mensagens padrão.
- Armazenar as mensagens no backend por conta e manter cópia local para leitura e entrega offline. Exigir conexão para adicionar, editar, excluir ou reordenar mensagens.

O Android controla a ordenação, as permissões e o momento efetivo de exibição das notificações. O aplicativo deve buscar o horário e a prioridade definidos, dentro dessas condições.

### RF-07 — Comprovação fotográfica

- Exigir uma foto do aparelho após cumprir as séries planejadas de cada exercício concluído. Séries extras acrescentadas posteriormente não exigem nova fotografia.
- Exigir também uma foto geral do interior da academia ao finalizar a sessão.
- Exigir uma foto do aparelho após a conclusão do cardio final planejado.
- Permitir ao administrador dispensar comprovações individuais de exercício, cardio ou academia, dispensar todas as restantes ao finalizar ou selecionar o modo de treino sem validação desde o início da execução. Registrar a intervenção, mesmo quando efetuada offline.
- Permitir capturar as fotos diretamente pela câmera do aplicativo. A seleção de imagens existentes na galeria é vedada.
- Disponibilizar a câmera traseira após a série planejada final, com prévia, flash quando disponível, confirmação e opção de refazer a foto antes de confirmá-la. O cronômetro permanece em andamento. A foto geral é solicitada na finalização, após verificar as demais comprovações e requisitos físicos.
- Para exercícios com pesos livres, como rosca martelo, rosca na barra e elevação lateral, adotar temporariamente um critério mínimo que aceite a foto de dois halteres.
- Manter em backlog a definição de uma comprovação mais prática e específica para pesos livres e exercícios sem aparelhos.

As fotos têm finalidade de validação motivacional e serão analisadas com critérios visuais simples, adequados à compatibilidade do aparelho ou do ambiente. A análise identifica a plausibilidade da evidência apresentada.

Considerar a função mecânica e os modelos equivalentes de fabricantes distintos. No Peck Deck e no crucifixo inverso, aceitar máquinas dedicadas ou de dupla função, com pegadores ou apoios de antebraços, independentemente do tipo de resistência. Quando a função não puder ser discriminada visualmente, o resultado esperado é inconclusivo. Supino na máquina e crossover possuem critérios distintos.

### RF-08 — Validação automática das fotografias

- Utilizar a API da OpenAI por meio do backend para analisar cada foto.
- Verificar se o aparelho fotografado é compatível com o exercício ou com seu critério mínimo aprovado, e se a fotografia geral apresenta um ambiente de academia.
- Permitir que o resultado da análise seja classificado como **aprovado**, **inconclusivo** ou **reprovado**.
- Após resultado reprovado ou inconclusivo, permitir ao administrador prosseguir antecipadamente com o resultado obtido ou registrar aprovação manual. Cada intervenção possui motivo opcional, instante, alvo e autoria. O resultado original da IA é preservado. O histórico identifica as ações e o servidor valida as permissões atuais ao receber a sessão.
- Realizar a análise imediatamente quando houver conexão e o serviço estiver disponível.
- Permitir a captura de uma nova foto quando a validação online for reprovada ou inconclusiva, com até cinco capturas por comprovação.
- Contabilizar as fotografias confirmadas. Permitir continuar a execução enquanto a análise é realizada. Se o resultado estiver disponível e a foto for reprovada ou inconclusiva, solicitar outra captura até a aprovação ou a quinta tentativa.
- Permitir finalizar o treino após esgotar as tentativas, preservando o resultado da validação.
- Limitar a 50 chamadas de análise para a OpenAI por usuário em um período móvel de 24 horas, reutilizando resultados de capturas já processadas.
- Limitar a 200 chamadas de análise no conjunto das contas do ambiente em um período móvel de 24 horas, com valor configurável no backend. Quando o limite for atingido, a análise permanece pendente até a liberação de chamadas.
- Utilizar imagens JPEG comprimidas, com lado maior de até 1280 pixels e tamanho de até 2 MB.
- Manter a validação pendente durante a indisponibilidade de conexão, enviando a foto posteriormente para análise.
- Registrar o treino no histórico com o estado de validação correspondente, inclusive quando uma foto capturada offline for posteriormente reprovada ou inconclusiva.
- Descartar as fotografias temporárias após a confirmação do processamento e preservar somente os resultados da validação e os dados necessários ao registro do treino.

Utilizar inicialmente o GPT-6 Luna, configurável no backend. Priorizar a resposta rápida quando houver conectividade estável. O status geral permanecerá pendente se alguma comprovação estiver pendente; após o processamento de todas, será reprovado se houver reprovação, inconclusivo se houver resultado inconclusivo sem reprovação, ou aprovado se todas forem aprovadas.

A meta inicial de latência da validação online é de até cinco segundos em condições favoráveis. A rodada inicial de validação integrada, limitada a 15 chamadas reais, foi concluída com fotografias representativas de ambientes, equipamentos, pesos livres e imagens incompatíveis ou de baixa qualidade. A aferição em condições reais de uso será complementada na etapa Android de validação fotográfica.

### RF-09 — Execução offline e sincronização

- Manter no dispositivo uma cópia somente da ficha ativa anteriormente obtida, disponível para leitura e execução offline.
- Disponibilizar uma cópia assinada do planejamento emitida pelo backend para armazenamento local, cuja integridade e vínculo com a conta serão verificados ao sincronizar a sessão.
- Permitir iniciar e completar um treino dessa ficha sem internet, inclusive registrar séries, utilizar cronômetros e capturar fotos.
- Exigir conexão para criar, editar, excluir ou trocar fichas e para executar as demais operações fora do registro da sessão de treino.
- Salvar localmente os dados do treino durante toda a execução, inclusive quando a conexão estiver estável.
- Ao finalizar a sessão com conexão disponível, sincronizar seus dados e as validações fotográficas pendentes com o backend.
- Se o usuário estiver offline ou o envio falhar, manter os dados e as fotos ainda pendentes até que a conexão e os serviços necessários estejam disponíveis.
- Tentar a sincronização automaticamente quando a conexão retornar, evitando duplicar uma sessão ou seus registros por causa de tentativas repetidas.
- Sincronizar automaticamente ao finalizar a sessão e ao restabelecer a autenticação, utilizando Wi-Fi ou dados móveis. Mostrar na tela Início a situação dos treinos, incluindo falhas, e permitir uma nova tentativa manual.
- Identificar as sessões com UUIDs gerados pelo dispositivo, permitindo reconhecer reenvios idênticos. Uma sessão diferente apresentada para um dia de treino já concluído deve ser recusada, sem limpeza automática dos dados locais ainda não confirmados.
- Limpar os dados temporários de uma sessão após a confirmação de sua sincronização bem-sucedida, preservando a ficha ativa e os dados de outras sessões ainda pendentes.

### RF-10 — Histórico e evolução

- Consultar as sessões anteriores, os exercícios realizados, as séries, as repetições, as cargas e os resultados das validações.
- Preservar os dados efetivamente registrados e o planejamento utilizado na sessão, independentemente de alterações posteriores na ficha.
- Acompanhar o desempenho por exercício e a evolução do peso corporal ao longo do tempo.
- Permitir registrar e consultar peso corporal e altura.
- Organizar a aba Histórico em Treinos, Exercícios e Evolução corporal. Exibir sessões em ordem cronológica com filtros por período e detalhe individual, incluindo os treinos finalizados que aguardam sincronização no dispositivo, sem duplicar registros ao recebê-los do servidor.
- Apresentar gráficos de carga máxima, séries e repetições por exercício de musculação, e gráficos independentes de peso e altura. Disponibilizar o histórico dos valores exibidos nos gráficos.
- Exibir a modalidade da carga em cada série e apresentar a carga máxima em gráficos separados para carga total, carga por lado e modalidade desconhecida, preservando os totais de séries e de repetições registrados.
- Oferecer no Perfil o registro de peso e/ou altura, com a data atual por padrão e possibilidade de selecionar datas anteriores. Manter a mesma identificação do registro em caso de reenvio após falha.

O histórico de sessões utiliza a data do treino no ciclo diário das 03:00, preservando o estado da comprovação fotográfica. A evolução da musculação apresenta, por sessão e exercício do catálogo, a carga máxima, o número de séries efetivamente registradas e a soma das repetições, incluindo as séries extras. O cardio permanece identificável pelos registros de duração e distância da sessão.

Os registros corporais utilizam peso em quilogramas e altura em centímetros, com até duas casas decimais. O usuário pode registrar uma ou ambas as medidas em cada ocasião e consultar os registros anteriores e os valores mais recentes de cada medida de forma independente.

## 4. Requisitos não funcionais

- **Confiabilidade:** utilizar armazenamento local persistente para evitar perda de um treino em execução ou aguardando sincronização em caso de interrupções.
- **Consistência:** operações de sincronização devem ser idempotentes. Os estados pendente, concluído e validado precisam refletir o resultado efetivo de cada etapa.
- **Usabilidade:** manter as confirmações fotográficas e os registros de séries simples, com uma única foto por exercício, após sua última série.
- **Segurança:** autenticar e autorizar operações no backend, proteger senhas, tokens e credenciais e preservar o isolamento entre contas.
- **Privacidade:** limitar o uso de fotos à finalidade de validação, manter seu armazenamento temporário sob controle do aplicativo e informar os usuários sobre o processamento pelo provedor de IA e suas condições de retenção.
- **Manutenibilidade:** priorizar soluções simples, código legível, testável e documentado, com alterações estruturais do banco versionadas.
- **Compatibilidade Android:** suportar Android 10 (API 29) ou superior, respeitando as permissões e restrições de rede, notificações, câmera, vibração e execução em segundo plano do sistema.
- **Navegação e apresentação:** utilizar as abas Início, Fichas, Histórico e Perfil em uma interface otimizada para smartphones, com temas claro e escuro conforme a configuração do dispositivo. A área administrativa será acessível pelo perfil autorizado.
- **Idioma:** interface e documentação do projeto em português brasileiro.

## 5. Backlog e decisões em aberto

### Funcionalidades adiadas

- RPE, RIR, duração individual da série e observações de exercícios e treinos.
- Medidas corporais adicionais e fotos de evolução corporal.
- Critérios de comprovação mais práticos para pesos livres e exercícios sem aparelhos, incluindo atividades ao ar livre.
- Exigência de justificativa para exercícios não realizados em um treino parcialmente concluído (por exemplo, falta de tempo ou mal-estar).
- Revisão do conteúdo inicial do catálogo de exercícios e das fichas padrão após os testes de uso.
- Versionamento das fichas e do seu planejamento para eventual gerenciamento de alterações concorrentes entre dispositivos.
- Complementar e refinar as ilustrações anatômicas após o uso inicial, especialmente os exercícios que ainda possuem apenas o mapa muscular.
- Integração de envio de e-mails via SMTP, recuperação de senha por e-mail e eventual verificação de endereço de e-mail.
- Novas funcionalidades que o usuário identificar posteriormente.

### Detalhes a definir

- Reavaliação dos limites iniciais de requisições de autenticação conforme o uso e detalhes do fluxo de recuperação de senha quando a integração SMTP for implementada.
- Ajustes dos critérios de validação e do nível de detalhe do modelo conforme testes adicionais com fotografias capturadas pelo aplicativo Android.
- Versão 1.1, etapa 1: continuar aferindo a precisão do reconhecimento de aparelhos equivalentes durante o uso real, incluindo as confusões com supino identificadas na comparação do critério refinado. Pesquisa, resultados e decisões implementadas em [FIRST_USE_FEEDBACK.md](FIRST_USE_FEEDBACK.md).
- Aferir a recuperação transparente da renovação em condições reais de conectividade durante treinos prolongados, conforme a investigação da versão 1.1.
- Correção administrativa de registros de treinos finalizados, registros de treinos retroativos e gerenciamento de contas e permissões de terceiros, adiados pelo usuário na etapa 2 da versão 1.1.
- Política de privacidade e termos de uso antes da disponibilização do aplicativo a outros usuários.
