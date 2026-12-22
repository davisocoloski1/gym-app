# Instruções para agentes

## Contexto do projeto

Este projeto é um aplicativo Android de gerenciamento de treinos, inicialmente de uso pessoal, com suporte a múltiplas contas independentes.

A documentação de referência está em:

- [Requisitos funcionais e regras de negócio](docs/REQUIREMENTS.md)
- [Arquitetura e convenções técnicas](docs/ARCHITECTURE.md)
- [Roteiro de implementação do MVP](docs/IMPLEMENTATION_PLAN.md)
- [Progresso atual e ponto de retomada](docs/PROGRESS.md)

Consulte esses arquivos antes de planejar ou executar mudanças. Use o PROGRESS.md como ponto de partida para retomar o desenvolvimento. Registre novas decisões alinhadas com o usuário na documentação correspondente.

## Escopo e decisões

- Siga o roteiro aprovado e o ponto de retomada registrado em `docs/PROGRESS.md`. Alinhe o início das etapas posteriores com o usuário.
- Discuta previamente com o usuário decisões arquiteturais relevantes, mudanças de escopo e alterações de regras de negócio.
- Respeite o escopo aprovado do MVP e mantenha as funcionalidades adiadas no backlog.
- Priorize simplicidade, legibilidade, manutenibilidade, segurança e testabilidade.
- Reutilize as soluções existentes quando adequadas. Introduza abstrações somente quando houver uma necessidade concreta.

## Stack aprovada

- Android: Kotlin, Jetpack Compose, Material Design 3, Navigation 3, ViewModel, Coroutines, StateFlow, Repository, Hilt, Room, Retrofit, OkHttp, Kotlinx Serialization, WorkManager e CameraX.
- Backend: Python, FastAPI, Pydantic, SQLAlchemy com sessões síncronas e Alembic.
- Banco: PostgreSQL hospedado no Neon.
- Autenticação: implementada no backend com e-mail, senha, hash Argon2, JWT de 15 minutos e refresh tokens rotativos e revogáveis, em sessão única por conta com duração máxima de 90 dias.
- Validação fotográfica: API da OpenAI, acionada pelo backend, com GPT-6 Luna como modelo inicial configurável.
- Hospedagem futura do backend: Render.
- Aplicativo `Gym App`, identificador `com.davi.gymapp`, Android mínimo 10 (API 29), SDK alvo estável, projeto Gradle com Kotlin DSL, Wrapper, Version Catalog e Compose BOM. Mantenha um único módulo `:app`, organizado por funcionalidades.

## Ferramentas e banco de dados

- Utilize o MCP do Context7 para consultar documentação atualizada de bibliotecas, frameworks e serviços quando necessário.
- Utilize o MCP do Neon para inspeção e validação do banco, verificando o projeto e o ambiente selecionados.
- Versione toda alteração estrutural do banco com migrations do Alembic. Revise as migrations antes da aplicação.
- Preserve o histórico de migrations e mantenha os modelos SQLAlchemy consistentes com o esquema versionado.
- Solicite autorização explícita do usuário antes de qualquer operação destrutiva no banco, incluindo exclusões de dados, remoção de tabelas ou colunas com perda de dados e resets de ambientes com dados.

## Convenções de código e segurança

- Use inglês no código, nos nomes de arquivos técnicos, nas entidades, nos campos e na API. Use português brasileiro na interface e na documentação do projeto.
- Python: PEP 8, type hints e Ruff. Kotlin: convenções oficiais da linguagem e ktlint.
- Use nomes de tabelas no plural e `snake_case` no PostgreSQL, UUIDs para identificadores e a versão `/api/v1` para a API.
- Armazene instantes em UTC e converta-os para o horário local conforme a regra de negócio.
- Isole os dados de cada usuário em todas as operações autenticadas. Valide no backend as regras de negócio e as permissões de acesso.
- Proteja credenciais e tokens com variáveis de ambiente ou mecanismos seguros de armazenamento. Mantenha chaves de serviços externos no backend. Evite registrar segredos, fotografias ou dados pessoais desnecessários em logs.
- Mantenha a configuração da URL da API por ambiente. HTTP sem TLS é permitido apenas nas builds de desenvolvimento, enquanto builds de produção exigem HTTPS.
- As fotografias de comprovação são temporárias e devem ser descartadas após a confirmação do processamento. Preserve os dados de treinos pendentes até a sincronização bem-sucedida.
- Limite as chamadas de análise a 50 por conta e 200 por ambiente em uma janela móvel de 24 horas, com o limite global configurável. Testes reais da OpenAI exigem habilitação explícita e devem respeitar o orçamento de chamadas autorizado.

## Testes e verificação

- Use Pytest no backend e JUnit no Android.
- Cubra as regras críticas de negócio, a autenticação e autorização, o ciclo diário às 03:00, a conclusão mínima de 75% do treino e a sincronização idempotente.
- Verifique as mudanças pelo fluxo normal da funcionalidade, incluindo reenvios, falhas de conexão e recuperação de dados locais.
- Confirme a consistência entre implementação, documentação e migrations antes de considerar uma mudança concluída.
- Após concluir etapas relevantes do desenvolvimento, atualize `docs/PROGRESS.md` com os avanços, funcionalidades parciais e pendentes, decisões técnicas, problemas conhecidos, resultados verificados de testes e migrations e próximo passo. Mantenha o resumo objetivo e referencie os documentos detalhados para evitar duplicação.
