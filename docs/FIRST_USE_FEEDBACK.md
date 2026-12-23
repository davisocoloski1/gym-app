# Feedback após o primeiro uso — atualização 1.1

Pesquisa realizada em 22/12/2026 após os primeiros treinos do usuário com o APK do MVP (0.1.0). O usuário definiu duas etapas para a próxima atualização, identificada neste roteiro como versão 1.1. Em 22/12/2026, aprovou a etapa 1 e suas decisões de carga e de orçamento de testes reais, e posteriormente as permissões administrativas da etapa 2 e a investigação da autenticação.

## Roteiro da próxima atualização

| Etapa | Escopo | Situação |
| --- | --- | --- |
| 1 | Tópicos 1, 2, 3 e 6: fabricantes e equipamentos, reconhecimento fotográfico, marcador de carga por lado e nova regra de conclusão do cardio. | Código implementado, comparação fotográfica realizada e validações registradas em PROGRESS.md. |
| 2 | Tópicos 4 e 5: investigar e corrigir pedidos inesperados de novo login, ampliar permissões administrativas. | Escopo aprovado, correções e permissões implementadas em desenvolvimento. |

Ordem definida pelo usuário: executar a etapa 1 antes da etapa 2. Retomar a partir de [PROGRESS.md](PROGRESS.md), observar as regras vigentes em [REQUIREMENTS.md](REQUIREMENTS.md) e [ARCHITECTURE.md](ARCHITECTURE.md) e atualizar esses documentos conforme as decisões aprovadas forem implementadas. A próxima distribuição deverá identificar a versão 1.1 e usar um código de versão superior ao do APK atual.

## 1. Fabricantes e marcas presentes nas academias brasileiras

O usuário relatou reprovações pela IA ao fotografar aparelhos de Peck Deck diferentes dos que esperava encontrar. O levantamento prioriza redes populares, incluindo as citadas pelo usuário, para subsidiar a revisão da validação fotográfica.

As fontes identificam marcas em redes, parcerias comerciais e instalações específicas. O parque de máquinas pode variar conforme a unidade, a data de instalação, a região e as substituições de equipamentos. Não há dados públicos suficientes para calcular a participação de mercado de cada marca ou assegurar a presença em todas as unidades de uma rede.

### Redes pesquisadas

| Academia | Marcas identificadas | Evidência e alcance |
| --- | --- | --- |
| Smart Fit | Movement, Matrix, Life Fitness, Technogym, Hammer Strength | A Movement codesenvolveu a linha NEXT com a Smart Fit. A Matrix anunciou uma parceria para equipar 200 unidades em 2020. A Life Fitness anunciou um acordo para 450 academias na América Latina em 2019. A Technogym registrou fornecimento a 30 centros em seu relatório de 2015. Hammer Strength aparece em uma unidade documentada pelo franqueado em 2025. [Movement](https://www.movement.com.br/linha-next/), [Matrix](https://in.matrixfitness.com/eng/about-us/press-releases/matrix-fitness-smart-fit-announce-partnership), [Life Fitness](https://www.prnewswire.com/news-releases/life-fitness-and-smart-fit-celebrate-partnership-to-equip-450-gyms-in-three-years-300852924.html), [Technogym](https://corporate.technogym.com/~/media/Files/T/Technogym-Corporate/reports-and-presentation/2015/annual_report_2015.pdf#page=18), [franqueado New LMF](https://www.youtube.com/watch?v=czb4f9nHSYw). |
| Bluefit | Life Fitness, Matrix, Cybex, Core, Total Health, Speedo Fitness | O prospecto da empresa de 2021 identifica os cinco primeiros nomes entre os fornecedores. A Matrix também identifica a rede como cliente. A Casa do Fitness documenta instalações recentes em SP e MG, incluindo esteiras Speedo TR9. Core aparece no prospecto como fornecedor, sem especificação da marca ou linha instalada. [Prospecto, item 7.3](https://www.geralinvestimentos.com.br/wp-content/uploads/2021/09/bluefit-academias-de-ginastica-e-participacoes-sa-prospecto-pre.pdf#page=660), [Matrix](https://lp.matrixfitnessgroup.com/loja-salvador), [Casa do Fitness](https://blog.casadofitness.com.br/como-as-grandes-redes-escolhem-equipamentos-para-academia/). |
| Greenlife | Panatta, Hammer Strength, Technogym, Shua, Boost Equipment, Life Fitness, Nautilus, Powerfit, Supreme | Reportagem de 2026 em colaboração comercial com a Greenlife identifica essas marcas. A informação descreve a estrutura apresentada pela rede, sem inventário individual das unidades. [Tá Saudável](https://www.tasaudavel.com.br/fitness/greenlife-como-e-academia-wellness/), [Greenlife](https://greenlifeacademias.com.br/sobre/). |
| Ironberg | Life Fitness, Hammer Strength, Cybex, Panatta, Nautilus, Hoist, Matrix | Estudo de caso da Life Fitness detalha a utilização de linhas da própria marca, Hammer Strength e Cybex. A apresentação da Ironberg de Fortaleza cita também Panatta, Nautilus, Hoist e Matrix. A parceria para a expansão futura da rede reforça a relevância de Life Fitness e Hammer Strength. [Estudo de caso](https://www.lifefitness.com/en-hk/customer-support/education-hub/success-stories/health-club/ironberg), [visita à unidade Fortaleza](https://www.youtube.com/watch?v=OLMPJ7EB1Pk), [Exame](https://exame.com/negocios/maior-academia-do-mundo-fica-no-brasil-e-fecha-parceria-com-gigante-americana-para-ter-200-unidades/). |
| Malhasete (Malha Sete) | Total Health (indício local) | A Casa do Fitness confirma fornecimento à unidade Urbanova, em São José dos Campos, em 2026, sem discriminar todas as marcas instaladas. Uma avaliação pública da unidade Juquehy menciona Total Health. Essa indicação ainda necessita de confirmação direta. [Fornecedor](https://pt.linkedin.com/posts/casa-do-fitness_a-chegada-da-malha-sete-a-s%C3%A3o-jos%C3%A9-dos-campos-activity-7470576770224758785-tpRZ), [avaliação da unidade](https://localtreino.com/personal-trainers/sao-sebastiao/malhasete-sao-sebastiao/). |
| Selfit | Nautilus, Matrix, Life Fitness | Reportagem com a direção da Selfit em 2026 identifica as três marcas. A unidade Belo Jardim (PE) identifica Matrix em reportagem de inauguração de 2024. [Exame](https://exame.com/negocios/esta-rede-de-academias-fatura-r-448-milhoes-indo-para-cidades-que-as-gigantes-ignoram/), [BJ1](https://www.bj1.com.br/rede-de-academia-selfit-inaugura-unidade-em-belo-jardim-nesta-segunda-feira-18/). |
| Panobianco | Movement, Speedo Fitness, Starke/Tauka | O catálogo da Movement apresenta a instalação de suas linhas em Campos dos Goytacazes (RJ). O fornecedor Casa do Fitness documenta Pindamonhangaba com Speedo Fitness e Panobianco CT Vila Nilo com Starke/Tauka Iron PL. [Movement](https://www.movement.com.br/wp-content/uploads/2026/08/Catalogo_PT_2026.pdf#page=33), [Casa do Fitness](https://blog.casadofitness.com.br/como-as-grandes-redes-escolhem-equipamentos-para-academia/). |
| Gaviões | Real Leader (Realleader), Le Forzz, Speedo Fitness, Tauka | O site da unidade Pinheiros identifica Real Leader. O fornecedor apresenta Le Forzz, Speedo e Tauka na unidade Vila Carrão, em São Paulo. [Gaviões Pinheiros](https://gavioespinheiros.com.br/sobre/), [Casa do Fitness](https://www.youtube.com/watch?v=lzSHv8v_FEU). |
| SkyFit | Speedo Fitness, Starke/Tauka | O fornecedor documenta a instalação em Itaim Bibi (SP) e equipamentos de cardio em outras unidades. [Casa do Fitness](https://blog.casadofitness.com.br/como-as-grandes-redes-escolhem-equipamentos-para-academia/). |
| XPrime | Speedo Fitness, Uniq, Starke, WaterRower | O fornecedor detalha as marcas na unidade Indaiatuba (SP). [Casa do Fitness](https://blog.casadofitness.com.br/como-as-grandes-redes-escolhem-equipamentos-para-academia/). |
| Sesc (academias) | Righetto, Life Fitness, Movement | Documentos públicos de aquisição e inventário identificam Righetto e Life Fitness no Pará e Movement no Piauí. [Sesc-PA](https://sesc-pa.com.br/arquivos-site-sesc/Licitacao/24_0048/Licitacao_638683215002599870.pdf#page=33), [Sesc-PI](https://www.sescpiaui.com.br/wp-content/uploads/2025/06/Edital-25.000008-CC-Academia-marca-homologada.pdf#page=34). |

### Marcas prioritárias para avaliar a variedade de aparelhos

- **Primeiro grupo:** Life Fitness, Hammer Strength, Matrix, Movement, Technogym, Nautilus, Panatta, Cybex e Total Health, pela recorrência nas redes pesquisadas e pela diversidade de máquinas de musculação.
- **Segundo grupo:** Supreme, Shua, Hoist, Boost Equipment, Powerfit, Realleader, Speedo Fitness, Starke/Tauka, Le Forzz, Uniq e Righetto, pela presença identificada em redes e unidades específicas. WaterRower é uma referência adicional para aparelhos de remo.
- **Referências nacionais complementares:** [Lion Fitness](https://lionfitness.com.br/sobre-nos), [Physicus](https://www.physicus.com.br/quem-somos), [Kikos](https://kikos.com.br/casa/quem-somos) e [Profitness](https://profitness.com.br/). São marcas úteis para ampliar a variedade pesquisada e sua presença nas redes acima ainda precisa ser verificada.

## 2. Peck Deck e variações de aparelho para a validação fotográfica

Catálogos reais para comparar equipamentos utilizados na adução horizontal do ombro (voador ou crucifixo na máquina), incluindo modelos duplos que também permitem executar o crucifixo inverso.

| Marca | Referência | Variação a considerar |
| --- | --- | --- |
| Movement | [NEXT Pec Fly/Rear Delt](https://www.movement.com.br/wp-content/uploads/2025/03/Apresentacao-Next-Selectorized-compactado_1.pdf#page=17) | Braços articulados ajustáveis, pegadores e torre de pesos. |
| Matrix | [Aura G3-S22 Rear Delt/Fly](https://us.matrixfitness.com/eng/strength/single-station/us-g3-s22-rear-delt-fly) | Dois exercícios no mesmo aparelho, com ajuste dos braços. |
| Life Fitness | [Insignia Pec Fly/Rear Deltoid](https://www.lifefitness.com/en-us/catalog/strength-training/selectorized/insignia-series-pectoral-fly-rear-deltoid) | Estrutura, pegadores e ajustes específicos da linha Insignia. |
| Hammer Strength | [Select Pectoral Fly](https://www.lifefitness.com/en-us/catalog/strength-training/selectorized/hammer-strength-select-pectoral-fly) | Modelo dedicado ao peitoral, com desenho próprio. |
| Technogym | [Selection 700 Dual Pectoral/Reverse Fly](https://www.technogym.com/pt-BR/product/selection-700-dual-pectoral-reverse-fly_MNNC.html) e [Selection 900 Pectoral](https://www.technogym.com/en-INT/product/selection-900-pectoral_MNTP.html) | Aparelhos de função dupla ou dedicada, com geometrias distintas. |
| Panatta | [Fit Evo Pectoral Machine](https://www.panattasport.com/en/fit-evo/pectoral-machine/) e [Monolith Pectoral Machine](https://www.panattasport.com/en/monolith/pectoral-machine-2) | Linhas de estrutura e acabamento diferentes. |
| Total Health | [Crucifixo Articulado RRX](https://totalhealth.com.br/manual/405RRX.pdf#page=10) e [catálogo Fly Machine](https://www.totalhealth.com.br/catalogo/catalogo_totalhealth.pdf#page=36) | Modelos articulados com anilhas e modelos com torre de pesos. |
| Nautilus | [Impact Deltoid Fly](https://shop.corehandf.com/cdn/shop/files/Deltoid_Fly_9NA-S4304_Nautilus_Impact_Product_Sheet.pdf?v=3606221230434949725#page=1) | Modelo de função dupla com regulagens. |
| Le Forzz | [Peitoral Dorsal Dual Digital LFK-C35](https://www.leforzz.com/peitoral-dorsal-dual-digital-touchscreen-le-forzz-lfk-c35/p) | Modelo de resistência digital com aparência diferente das torres convencionais. |

### Propostas para futura discussão

- Identificar a função do equipamento pelos elementos mecânicos e pela configuração compatível com o exercício, considerando modelos de diferentes marcas, gerações, cores e acabamentos. A identificação precisa do fabricante seria informação complementar.
- Considerar variantes com pegadores, apoios de antebraço/cotovelo, braços articulados, torres de peso, anilhas e resistência digital. A ausência de um logotipo legível, isoladamente, não caracteriza incompatibilidade.
- Avaliar o contexto das máquinas de dupla função, como Peck Deck e crucifixo inverso. Uma foto do aparelho demonstra a disponibilidade de equipamento compatível. A captura estática tem alcance limitado para comprovar o movimento efetivamente realizado.
- Preservar a diferenciação de equipamentos de função distinta, como Chest Press, e discutir separadamente eventuais equivalências com exercícios de cabo e variações angulares já cadastradas no catálogo.
- Manter a classificação de aprovação, inconclusão e reprovação segundo a evidência disponível, considerando as limitações da fotografia e as regras aprovadas em [RF-08](REQUIREMENTS.md).

Os catálogos servem como referências para uma futura revisão do critério ou para casos de teste representativos. A investigação não inclui diagnóstico da foto específica que falhou ou novas consultas à API de análise de imagens.

### Diretriz aprovada para a etapa 1

O usuário confirmou que deseja aumentar a precisão do reconhecimento fotográfico com impacto limitado no tempo de resposta e no custo da análise. A abordagem inicial será aproveitar o modelo visual existente e aprimorar suas instruções e critérios, usando os catálogos pesquisados como referências. Não se planeja treinamento específico ou fine-tuning do modelo nesta etapa.

- A implementação atual envia uma imagem por análise com `detail="low"` e critérios derivados do nome do exercício e do equipamento esperado, em [provider.py](../backend/app/validation/provider.py) e [service.py](../backend/app/validation/service.py). Usar essa configuração como referência inicial.
- Elaborar critérios concisos de compatibilidade visual por exercício ou tipo de equipamento quando necessário, começando pelo Peck Deck e suas variantes. Evitar depender exclusivamente de uma marca ou acrescentar informações irrelevantes a cada chamada.
- Comparar os critérios atuais e os propostos com um conjunto representativo de imagens compatíveis, incompatíveis e inconclusivas. Avaliar o número de classificações corretas, falsas reprovações e falsas aprovações.
- Comparar, quando necessário, o detalhamento baixo com um nível superior suportado pelo modelo. Avaliar o aumento seletivo do detalhamento para imagens ou equipamentos que exijam maior precisão antes de adotar uma mudança global. Considerar também o custo e a latência de eventuais análises adicionais.
- Medir o tempo de análise e o uso de tokens/custo por foto com o mesmo conjunto de casos, seguindo a meta inicial de até cinco segundos em condições favoráveis. Escolher a configuração que apresente melhora mensurável de precisão com aumento limitado de custo e latência. O usuário não estabeleceu um limite numérico adicional para o aumento.
- Manter os limites existentes de chamadas e o descarte das fotos temporárias. Preparar testes locais com provedor simulado e, para a comparação real dos resultados da IA, obter autorização explícita para o orçamento de chamadas antes da execução, conforme o AGENTS.md. Nenhuma chamada real foi executada durante este planejamento.

## 3. Registro de carga por lado ou carga total

Solicitação do usuário: acrescentar uma caixa de seleção em cada cartão de registro de série para informar quando a carga digitada representa o peso de cada lado/halter, permitindo também registrar a carga total de equipamentos como a barra.

Exemplo do usuário: no supino com halteres de 30 kg em cada mão, digitar **30 kg** e marcar a caixa. Sugestão de rótulo para avaliação: **Carga por lado**.

| Exercício | Valor digitado | Caixa | Significado |
| --- | ---: | --- | --- |
| Supino com halteres | 30 kg | Marcada | 30 kg em cada halter. |
| Supino com barra | 60 kg | Desmarcada | 60 kg de carga total, conforme a convenção escolhida para registrar o peso da barra. |

O termo unilateral usado pelo usuário refere-se ao modo de registrar a carga por unidade ou lado. O movimento em si pode ser bilateral, como no supino com dois halteres.

### Decisões aprovadas para a versão 1.1

- Marcador **Carga por lado**, desmarcado inicialmente, reaproveitando a modalidade da última série registrada no exercício.
- Carga por lado representa o peso de cada lado ou halter. Carga total inclui o peso da barra e anilhas quando aplicável. O peso corporal do usuário fica fora do registro de carga.
- Nos exercícios unilaterais, registrar repetições por lado. Distinguir as modalidades no detalhe do histórico e nos gráficos de carga máxima sem conversão automática de valores. O cálculo de volume fica para avaliação futura.
- Preservar o valor digitado e a modalidade em correções e sincronização offline. Registros anteriores mantêm modalidade desconhecida até eventual definição explícita durante a execução.

## 4. Novo login solicitado durante o treino

Relato do usuário: o aplicativo solicitou novo login duas vezes durante o uso pessoal, uma durante a musculação e outra após o cardio. Investigar a causa antes de alterar o fluxo de autenticação. O horário exato e a mensagem exibida em cada ocorrência ainda não foram informados.

### Comportamento identificado na implementação atual

- O access token dura 15 minutos e sua renovação deveria ser transparente, mantendo a mesma sessão autenticada de até 90 dias. Consultas do aplicativo, envio de fotos e sincronização usam esse mesmo mecanismo de autenticação.
- Se o backend rejeitar a renovação com HTTP 401, ou a requisição protegida continuar retornando 401 após uma renovação, o Android invalida a sessão local. Novo login em outra instância, revogação e reutilização de um refresh token consumido também podem invalidar a sessão no backend.
- O Android registra o início da renovação antes da chamada ao servidor. Se houver perda de resposta depois que o envio pode ter começado, falha de processamento da resposta ou encerramento do processo nesse intervalo, a próxima renovação confirma a conectividade e pede novo login por precaução, pois o token anterior pode já ter sido consumido no backend. Uma falha de conexão antes do envio preserva a possibilidade de retentativa.
- Uma falha no armazenamento seguro dos tokens também pode exigir novo login.
- O treinamento em andamento e os registros pendentes são persistidos localmente por conta para permitir recuperação após a reautenticação.

Um cenário plausível é o token vencer no decorrer do treino e a renovação falhar ou receber uma resposta incerta por causa da conectividade da academia ou da latência do servidor no plano gratuito do Render. Essa hipótese ainda precisa ser confirmada. Não há regra específica que exija login ao registrar musculação ou ao terminar o cardio.

### Investigação a retomar

- Identificar a mensagem exibida, o horário aproximado, a conectividade e a operação imediatamente anterior a cada ocorrência. As mensagens atuais distinguem sessão expirada/encerrada, renovação incerta e falha no armazenamento seguro.
- Correlacionar, se os registros estiverem disponíveis, as chamadas de renovação, erros HTTP e estado da sessão no backend com os horários relatados. Evitar registrar credenciais, tokens ou fotografias.
- Reproduzir uma sessão com duração superior a 15 minutos, incluindo envio de fotos, cardio, retomada após pausa do aplicativo e transições entre Wi-Fi, dados móveis e indisponibilidade temporária. Verificar também a perda de resposta após o servidor consumir o refresh token.
- Avaliar mecanismos de recuperação segura e transparente da renovação, incluindo opções de confirmação ou recuperação idempotente da operação. Avaliar os limites de tempo do cliente diante da latência do Render. Preservar a rotação, detecção de reutilização e revogação de sessões.
- Verificar a preservação das séries, do cardio, das fotografias pendentes e da posição do treino após uma falha e um novo login. Objetivo: evitar pedidos de senha indevidos durante uma sessão válida e permitir a retomada quando a reautenticação for necessária.

Referências internas: [RF-01](REQUIREMENTS.md#rf-01--contas-e-autenticação), [autenticação no Android](ARCHITECTURE.md#autenticação-no-android), [AuthRepository](../android/app/src/main/java/com/davi/gymapp/auth/data/AuthRepository.kt), [NetworkModule](../android/app/src/main/java/com/davi/gymapp/core/network/NetworkModule.kt) e [serviço de autenticação](../backend/app/auth/service.py).

### Resultado da investigação da etapa 2

O usuário recordou mensagens semelhantes a “Não foi possível renovar” ou “é necessário refazer o login”, sem horários exatos. Com autorização, foram consultados os registros do Render e a produção do Neon em modo de leitura. O Render retornou cinco registros de renovação HTTP 200 e nenhum erro de renovação nos registros encontrados. O Neon confirmou dois novos logins administrativos às 20:02 de 22/12 e 21:24 de 22/12 (horário de Brasília), com revogação das sessões anteriores no instante de cada login. As sessões anteriores tiveram três e duas rotações consumidas. A evidência é compatível com falha de entrega ou confirmação do resultado após uma renovação, sem comprovação conclusiva da causa no aparelho.

O Android 1.1 persiste uma chave aleatória de recuperação da rotação no armazenamento criptografado e a reapresenta junto do mesmo refresh token após falha de comunicação, resposta inválida ou interrupção do processo. O backend recupera somente o sucessor correspondente à mesma operação, se ainda estiver válido e não consumido, verificando a sessão e preservando os hashes no banco. A reutilização com chave divergente ou sem chave continua revogando a sessão. As regras de validade absoluta de 90 dias, sessão única e access token de 15 minutos continuam vigentes. A arquitetura e os testes são descritos nos documentos de referência. Referência de segurança para rotação: [RFC 9700, seção 4.14](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14).

## 5. Ampliação das permissões administrativas

Solicitação do usuário: permitir que um administrador finalize um treino sem validação fotográfica e avaliar outras possibilidades de intervenção administrativa.

Hoje, o administrador possui permissões de gerenciamento do catálogo de exercícios, grupos musculares e fichas padrão. A finalização do próprio treino segue as regras gerais: pelo menos 75% da musculação, cardio planejado concluído e comprovações fotográficas obrigatórias. Após cinco capturas de uma comprovação reprovada ou inconclusiva, já é possível finalizar mantendo seu resultado. Uma análise pendente também pode ser sincronizada posteriormente.

### Possibilidades para a finalização

| Proposta | Comportamento | Benefício |
| --- | --- | --- |
| Dispensar a comprovação de um exercício | O administrador pode selecionar a dispensa no exercício, no cardio ou na fotografia geral da academia. | Resolver pontualmente incompatibilidades de máquinas ou dificuldades de captura. |
| Finalizar sem comprovação fotográfica | Ação explícita no encerramento para dispensar todas as comprovações restantes da sessão. | Registrar o treino integralmente sem depender das fotos ou da IA. |
| Modo de treino sem validação | Opção selecionada no início do treino ou preferência da conta administrativa. | Permitir uma sessão planejada sem interrupções para captura de fotos. |
| Encerrar a validação antes da quinta tentativa | Aceitar o último resultado registrado e prosseguir após uma reprovação ou inconclusão. | Evitar retentativas desnecessárias e economizar chamadas à IA. |
| Revisão manual de resultado | Registrar uma decisão administrativa sobre uma comprovação existente, preservando o resultado original da IA. | Tratar casos de erro de reconhecimento. A revisão da imagem dependeria de sua disponibilidade antes do descarte. |
| Finalizar treino fisicamente incompleto | Permitir uma exceção explícita ao mínimo de 75%, às metas de cardio ou a ambos, preservando as séries e atividades realmente registradas. | Registrar um treino interrompido por imprevisto. Esta é uma exceção adicional à regra física e precisa de decisão específica. |

Para uma primeira avaliação, a dispensa pontual e a dispensa das comprovações restantes ao finalizar atendem diretamente ao relato do usuário. Considerar um estado próprio de comprovação dispensada e uma indicação no histórico, com aprovação manual identificável quando houver revisão. A interface poderia usar as ações **Dispensar comprovação** e **Finalizar sem validação**. O percentual físico efetivamente realizado e os resultados já obtidos seriam preservados.

### Outras permissões a avaliar

- Consultar o progresso das sincronizações e o motivo de falha de análises, podendo solicitar nova tentativa dos registros pendentes dentro dos limites existentes.
- Corrigir registros de treino já finalizados, como carga ou repetições, quando necessário, com histórico da alteração.
- Registrar um treino anterior esquecido, definindo data, regras de duplicidade e impacto na sequência da ficha.
- Gerenciar contas e permissões, incluindo revogação de sessões e promoção ou remoção da função administrativa, em uma etapa futura de uso por múltiplas pessoas.
- Investigar os problemas de validação por exercício e equipamento por meio de resultados e estatísticas agregadas, respeitando o descarte das fotografias.

### Decisões aprovadas na etapa 2

- As exceções são exclusivas dos treinos da própria conta administrativa, com isolamento das contas e verificação do perfil vigente no backend na sincronização.
- Implementar dispensa individual de exercício, cardio e academia, modo de treino sem validação selecionável desde o início, dispensa das comprovações restantes no encerramento, aceitação antecipada do último resultado e aprovação manual de resultado reprovado ou inconclusivo.
- O motivo é opcional. Cada ação possui tipo, alvo, instante e autor identificados, com exibição no histórico. O resultado original da IA é preservado.
- Permitir exceções independentes para musculação abaixo de 75% e cardio incompleto, preservando os valores registrados e a conclusão efetiva. O limite de uma sessão diária e o avanço da sequência continuam seguindo as regras gerais.
- As ações estão disponíveis offline e são sincronizadas idempotentemente. Se as permissões tiverem sido removidas antes da sincronização, a API rejeita a intervenção e o dispositivo conserva o treino pendente.
- Ao dispensar uma comprovação, cessam novas chamadas de análise daquele alvo. Eventuais resultados já processados permanecem disponíveis, e fotografias temporárias são descartadas após a confirmação de sincronização. O resultado da IA e a intervenção administrativa são informações distintas.
- Adiar correção de registros finalizados, treinos retroativos e gestão de contas ou permissões de terceiros. Essas funcionalidades permanecem no backlog.

As regras implementadas são descritas em [RF-04](REQUIREMENTS.md#rf-04--execução-e-registro), [RF-07](REQUIREMENTS.md#rf-07--comprovação-fotográfica) e [RF-08](REQUIREMENTS.md#rf-08--validação-automática-das-fotografias).

## 6. Nova regra de conclusão do cardio (etapa 1)

Regra definida pelo usuário após um treino em que a meta planejava 30 minutos e 10.000 metros e o resultado efetivo foi de 26 minutos e 12.000 metros. Atualmente, o aplicativo exige 100% de ambas as metas. A atualização 1.1 deverá considerar concluído o cardio final quando:

1. Ambas as metas (duração e distância) atingirem pelo menos 100%; ou
2. Uma das metas atingir pelo menos 100% e a outra atingir pelo menos 65%.

Isso equivale a aceitar `(tempo >= 100% e distância >= 65%) ou (distância >= 100% e tempo >= 65%)`. O limite de 65% é inclusivo e se aplica nos dois sentidos. Os valores efetivos de duração e distância devem ser registrados integralmente, inclusive quando ultrapassarem as metas.

Exemplos para metas de 30 minutos e 10.000 metros:

| Tempo realizado | Distância realizada | Resultado |
| --- | --- | --- |
| 30 min | 10.000 m | Concluído (ambas as metas) |
| 26 min | 12.000 m | Concluído (86,67% e 120%, exemplo do usuário) |
| 19 min 30 s | 10.000 m | Concluído (65% e 100%) |
| 30 min | 6.500 m | Concluído (100% e 65%) |
| 19 min 29 s | 12.000 m | Incompleto (tempo inferior a 65%) |
| 35 min | 6.499 m | Incompleto (distância inferior a 65%) |
| 29 min | 9.900 m | Incompleto (nenhuma meta atingiu 100%) |

A implementação deverá aplicar a mesma regra no Android (incluindo o fluxo offline, liberação da foto do cardio e finalização do treino) e no backend (validação do registro sincronizado). Usar os valores em segundos e metros para aplicar o limite sem arredondar percentual exibido. Verificar os limites e os dois sentidos de compensação em testes, além do caso em que nenhuma meta é atingida. A regra é específica do cardio final planejado, conforme [RF-04](REQUIREMENTS.md#rf-04--execução-e-registro).

## Resultado da comparação fotográfica da etapa 1

Foram autorizadas e utilizadas 30 chamadas reais ao GPT-6 Luna, com análises individuais pela API do backend em `testing`, sem armazenamento pelo provedor (`store=false`). A amostra compara os critérios anteriores e duas versões de critérios mecânicos para Peck Deck e crucifixo inverso. Cada chamada foi contabilizada pelo mecanismo de quota. Os dados de teste foram revertidos após cada rodada.

| Configuração | Classificação correta | Falsas aprovações | Falsas reprovações | Latência média | Tokens médios entrada/saída | Custo médio estimado por foto |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Original, detalhe baixo | 5/8 | 2 | 0 | 1,52 s | 409/42,25 | US$ 0,000062 |
| Primeira proposta, detalhe baixo | 4/8 | 2 | 0 | 1,33 s | 496/50,25 | US$ 0,000075 |
| Primeira proposta, detalhe alto | 5/8 | 2 | 0 | 1,38 s | 1.546,38/46,63 | US$ 0,000178 |
| Critério refinado, detalhe baixo | 4/6 | 2 | 0 | 1,37 s | 503,33/43,50 | US$ 0,000072 |

As falsas aprovações representam a máquina de supino inclinado, testada contra as duas funções do Peck Deck. As primeiras propostas também produziram resultados inconclusivos para o ATX em algumas chamadas. O refinamento aprovou os três casos compatíveis e classificou corretamente a fotografia parcial na subamostra de seis casos. O critério anterior acertara três desses seis, com a mesma quantidade de falsas aprovações. Para os seis casos coincidentes, a latência média passou de 1,48 s para 1,37 s e o custo médio estimado de US$ 0,000061 para US$ 0,000072 por foto (+18%). A latência máxima observada em todas as chamadas foi de 2,63 s. O custo total estimado foi de US$ 0,00295, usando as tarifas públicas padrão de US$ 0,10/1 milhão de tokens de entrada e US$ 0,50/1 milhão de tokens de saída, sem descontos de cache. [Preços GPT-6 Luna](https://developers.openai.com/api/docs/models/gpt-6-luna).

Adotou-se o critério refinado com detalhe baixo e uma chamada por captura. O alto detalhamento não reduziu as falsas aprovações e aumentou significativamente o consumo. A amostra de três fotografias distintas, com versões recortada e degradada de uma delas, é pequena. A confusão com supino inclinado permanece como limitação a acompanhar no uso real, e a precisão ainda não foi aferida em todos os fabricantes pesquisados. As fotografias adicionais da Wikimedia retornaram HTTP 429 e o catálogo Panatta retornou HTTP 403 durante a preparação. Nenhuma nova chamada será realizada sem orçamento adicional aprovado.

Fotografias utilizadas temporariamente, redimensionadas para até 1280 pixels, comprimidas em JPEG e sem metadados:

- [Pec deck Fly.jpg](https://commons.wikimedia.org/wiki/File:Pec_deck_Fly.jpg), Aliva Sahoo, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Inclui versões recortada e degradada para casos inconclusivos.
- [Lee Priest Sam's Fitness Pec Fly.jpg](https://commons.wikimedia.org/wiki/File:Lee_Priest_Sam%27s_Fitness_Pec_Fly.jpg), Sam's Fitness - Gym Equipment, licença [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) declarada pela Wikimedia Commons, com revisão de licença pendente. Utilizada somente na avaliação privada.
- [Chest Incline.jpg](https://commons.wikimedia.org/wiki/File:Chest_Incline.jpg), Aliva Sahoo, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

A etapa 1 inclui as mudanças de execução, sincronização e histórico para modo de carga e cardio compensado. Após concluir e validar também a etapa 2, a versão 1.1 foi publicada em produção no Render, com migrations `0008` e `0009` aplicadas e APK assinado disponível. Os resultados da publicação estão em [PROGRESS.md](PROGRESS.md).
