# Backend

Backend FastAPI do aplicativo de gerenciamento de treinos, utilizando Python 3.13, uv, SQLAlchemy síncrono, PostgreSQL e Alembic.

## Desenvolvimento local

Os comandos abaixo são executados a partir de `backend/`, com Python 3.13 e uv disponíveis.

Para utilizar o uv e o Python instalados localmente durante a etapa 1, execute a partir da raiz do projeto:

```powershell
$projectRoot = (Get-Location).Path
$env:PATH = "$(Join-Path $projectRoot '.tools/uv');$env:PATH"
$env:UV_CACHE_DIR = Join-Path $projectRoot '.tools/cache'
$env:UV_PYTHON_INSTALL_DIR = Join-Path $projectRoot '.tools/python'
$env:UV_PYTHON_BIN_DIR = Join-Path $projectRoot '.tools/bin'
Set-Location backend
```

```powershell
uv sync --locked
uv run uvicorn app.main:app --reload
```

A API estará disponível em `http://127.0.0.1:8000`. A documentação interativa estará em `/docs`.

- `GET /api/v1/health` verifica se a API está respondendo.
- `GET /api/v1/health/db` verifica a conexão com o PostgreSQL.

## Configuração do banco

Utilize `.env` para a branch `development` e `.env.test` para a branch isolada `testing`. A raiz do repositório contém os arquivos de configuração do Neon. É possível preencher os arquivos locais a partir da raiz com os comandos:

```powershell
neon env pull --branch development --file backend/.env -e DATABASE_URL,DATABASE_URL_UNPOOLED,NEON_BRANCH
neon env pull --branch testing --file backend/.env.test -e DATABASE_URL,DATABASE_URL_UNPOOLED,NEON_BRANCH
```

As credenciais não devem ser versionadas. Existe um exemplo em `.env.example`. A aplicação usa `DATABASE_URL` e o Alembic usa `DATABASE_URL_UNPOOLED`.

Configure uma chave aleatória exclusiva `AUTH_JWT_SECRET` (pelo menos 32 bytes) em cada ambiente. Essa configuração é necessária para os endpoints de autenticação. Os arquivos locais de desenvolvimento e teste da etapa 2 já possuem chaves independentes.

## Migrations

```powershell
uv run alembic current
uv run alembic heads
uv run alembic check
```

Para aplicar migrations previamente revisadas na branch de desenvolvimento, execute `uv run alembic upgrade head`. Para aplicar primeiro na branch de testes, utilize `uv run --env-file .env.test alembic upgrade head`. A migration `0001` cria as tabelas de autenticação, a `0002` adiciona os perfis de acesso e o catálogo, a `0003` adiciona as fichas e a sessão única, a `0004` adiciona cardio, aquecimento e sessões de treino, a `0005` adiciona os registros de validação fotográfica e controle de chamadas à IA, a `0006` adiciona os registros corporais, a `0007` cria o índice temporal do controle global de chamadas, a `0008` acrescenta a modalidade de carga anulável às séries registradas, a `0009` acrescenta as intervenções administrativas e as restrições da conclusão parcial e a `0010` cria as mensagens motivacionais ordenadas por conta. Operações destrutivas requerem autorização explícita.

## Produção no Render

O backend utiliza o Web Service Python `gym-app-api` do Render, com o diretório raiz do serviço em `backend/`, o banco PostgreSQL existente na branch `production` do Neon e as configurações privadas do serviço. A URL base da API é `https://gym-app-api-h28c.onrender.com/api/v1/`. Consulte a [saúde do serviço](https://gym-app-api-h28c.onrender.com/api/v1/health). O GitHub contém somente o código e as configurações sem credenciais.

| Configuração do serviço | Valor |
| --- | --- |
| Branch do GitHub | `main` |
| Plano inicial | Free |
| Região | Virginia |
| Comando de build | `uv sync --locked --no-dev` |
| Comando de início | `uv run --no-sync uvicorn app.main:app --host 0.0.0.0 --port $PORT` |
| Verificação de saúde | `/api/v1/health` |

No ambiente do Render, configure `PYTHON_VERSION` (3.13.18), `UV_VERSION` (0.14.0), `DATABASE_URL`, `DATABASE_URL_UNPOOLED`, `AUTH_JWT_SECRET` (exclusivo de produção), `OPENAI_API_KEY`, `OPENAI_VISION_MODEL` e `OPENAI_GLOBAL_DAILY_LIMIT` (200). Use HTTPS no endereço fornecido pelo Render. O plano gratuito pode suspender o serviço durante períodos de inatividade, com latência maior na próxima requisição. O controle de tentativas de autenticação no Render utiliza o IP informado pelo cabeçalho `CF-Connecting-IP` da entrada pública; a premissa dessa configuração é que o serviço não tenha consumidores pela rede privada. Cabeçalhos ausentes ou inválidos compartilham uma chave de limite. Em desenvolvimento e testes, é utilizado o endereço da conexão.

Para aplicar futuras migrations revisadas e repetir o seed de produção, use exclusivamente a configuração privada `backend/.env.production`, com os endereços verificados da branch `production`. Os comandos abaixo são executados em `backend/`. O arquivo fica fora do Git.

```powershell
uv run --env-file .env.production alembic upgrade head
uv run --env-file .env.production alembic check
uv run --env-file .env.production python -m app.seed_initial_data
```

Para criar o administrador, utilize a seed descrita na seção de catálogo com as credenciais fornecidas de forma privada. Essas credenciais são exclusivas da criação da conta e não integram as variáveis permanentes do serviço.

## Autenticação

Acesse a documentação interativa em `/docs` para testar cadastro, login, refresh, logout e consulta do usuário autenticado. Consulte o [contrato da API](../docs/ARCHITECTURE.md#implementação-de-autenticação) para detalhes da política de tokens.

O cadastro utiliza nome, e-mail e senha. O login retorna um access token de 15 minutos e um refresh token rotativo, com sessão de até 90 dias. Um novo login revoga a sessão anterior da mesma conta. Utilize o botão de autorização da documentação interativa para as operações que exigem o access token. O envio de e-mails e a recuperação de senha permanecem no backlog.

## Catálogo de exercícios

Após aplicar a migration `0002`, configure `ADMIN_NAME`, `ADMIN_EMAIL` e `ADMIN_PASSWORD` no arquivo privado `.env` de desenvolvimento ou nas variáveis de ambiente do processo. Execute expressamente a seed:

```powershell
uv run python -m app.users.seed_admin
```

Escolha um e-mail ainda não associado a uma conta comum e uma senha que satisfaça a política aprovada. A seed pode ser repetida para o mesmo administrador sem recriar a conta ou redefinir a senha. O cadastro público não atribui privilégios administrativos. Remova as variáveis temporárias de credenciais da seed após utilizá-las, mantendo o segredo de autenticação do backend.

Na documentação interativa em `/docs`, um administrador pode cadastrar grupos musculares e exercícios, editar e desativar registros. Um usuário comum pode pesquisar e consultar somente os exercícios e grupos disponibilizados. A API e seus parâmetros estão descritos na [arquitetura do catálogo](../docs/ARCHITECTURE.md#catálogo-de-exercícios).

### Seed do catálogo e das fichas padrão

Com a migration `0007` aplicada, confira o ambiente de destino e execute:

```powershell
uv run python -m app.seed_initial_data
```

O comando insere os 14 grupos musculares, 87 exercícios (81 de musculação e seis de cardio) e cinco fichas padrão com 13 treinos, conforme os dados de `app/exercises/initial_catalog.py` e `app/workouts/initial_plans.py`. A inclusão é transacional e idempotente. Os registros existentes são preservados, inclusive os editados ou arquivados após a execução. A seed também preserva as fichas pessoais e as contas existentes.

O primeiro exercício de cada ficha possui quatro séries e os demais possuem três. As repetições e os descansos utilizam os padrões de 8 a 12 repetições, 60 segundos entre séries e 120 segundos entre exercícios. O último treino de cada ficha possui cardio final na esteira, com metas de 20 minutos e 2 km. A composição, os equipamentos e as classificações poderão ser revistos após o uso inicial. Os 87 exercícios possuem referências às [ilustrações licenciadas](../docs/EXERCISE_IMAGES.md) incluídas no aplicativo Android.

A criação da conta administrativa é feita expressamente pela seed `app.users.seed_admin` descrita acima, com as credenciais do administrador do ambiente de destino. O conteúdo compartilhado pode ser inicializado antes da criação dessa conta.

## Fichas e treinos

As rotas `/api/v1/workout-plans` permitem criar, copiar, consultar, atualizar, ativar e arquivar fichas, com treinos e exercícios aninhados. A ordem das listas define a sequência. O indicador `is_complete` informa se o planejamento está completo. Consulte o [contrato da API](../docs/ARCHITECTURE.md#fichas-e-treinos) para os detalhes das operações e da política de acesso.

O planejamento utiliza os padrões de 8 a 12 repetições, 60 segundos de descanso entre séries e 120 segundos entre exercícios. A ficha precisa possuir cardio planejado em pelo menos um treino. A categoria `cardio` do catálogo é utilizada para o cardio final e para o aquecimento opcional de até 10 minutos.

## Sessões e sincronização

Consulte `GET /api/v1/workout-plans/active` para obter a ficha e seu campo `signed_plan`, destinado à persistência local. Consulte o limite diário por `GET /api/v1/sessions/today?timezone=America/Sao_Paulo`. Envie uma sessão finalizada com `POST /api/v1/sessions/sync` e seu UUID de dispositivo, preservando o conteúdo para reenvio em caso de falha.

O backend verifica a assinatura, o limite diário, a conclusão mínima de 75% da musculação, o cumprimento das metas do cardio planejado e as referências das fotos obrigatórias. Consulte o [contrato da sessão](../docs/ARCHITECTURE.md#contrato-da-sessão) e a documentação interativa em `/docs`. O campo `sync_complete` confirma a persistência da sessão e o processamento de todas as comprovações.

## Validação fotográfica

Configure `OPENAI_API_KEY` no arquivo privado `.env` do backend ou nas variáveis de ambiente do servidor para habilitar a análise real. `OPENAI_VISION_MODEL` utiliza `gpt-6-luna` por padrão. Sem a chave, as análises permanecem pendentes para reenvio posterior. Os testes automatizados simulam o provedor e dispensam a credencial e o consumo de créditos.

Envie as comprovações em `POST /api/v1/validation/photos` com `multipart/form-data`, usando `metadata` para os metadados JSON e `photo` para a fotografia JPEG de até 2 MiB e 1280 pixels no maior lado. A análise pode acontecer durante a execução ou após a sincronização da sessão. Consulte os resultados em `GET /api/v1/validation/photos/{photo_id}`. Uma captura processada pode ser consultada e reenviada com o mesmo UUID, sem nova chamada à OpenAI. São permitidas cinco capturas por comprovação, 50 chamadas por conta e 200 chamadas globais por ambiente a cada janela móvel de 24 horas. `OPENAI_GLOBAL_DAILY_LIMIT` configura o limite global.

Para detalhes dos estados, campos e códigos de resposta, consulte o [contrato da validação](../docs/ARCHITECTURE.md#contrato-da-validação-fotográfica) e a documentação interativa em `/docs`.

## Histórico e evolução

Use `GET /api/v1/sessions` para consultar o histórico, com filtros opcionais `date_from` e `date_to`, e `GET /api/v1/sessions/{session_id}` para consultar os detalhes de uma sessão. `GET /api/v1/sessions/exercise-history/{exercise_id}` retorna a carga máxima, o total de repetições e o número de séries realizadas em cada sessão do exercício de musculação indicado.

Registre peso em quilogramas e altura em centímetros por `POST /api/v1/users/me/body-measurements`, informando `id` (UUID gerado pelo dispositivo), `measured_at` (data e hora com fuso) e pelo menos um dos campos `weight_kg` e `height_cm`. O mesmo registro pode ser reenviado com seu UUID original sem duplicidade. Consulte o histórico com `GET /api/v1/users/me/body-measurements` e os últimos valores de cada medida com `GET /api/v1/users/me/body-measurements/latest`.

As listagens utilizam `limit` e `offset` para paginação. Consulte a [arquitetura do histórico](../docs/ARCHITECTURE.md#10-histórico-de-sessões-e-evolução-corporal) para detalhes.

## Testes e qualidade

```powershell
uv run pytest
uv run ruff check .
uv run ruff format --check .
```

O teste de integração requer `.env.test` apontando para a branch `testing`. Se o arquivo estiver ausente, o teste de integração será ignorado. É possível executar somente os testes unitários com `uv run pytest -m "not integration"`.

O servidor temporário `uv run python -m tests.android_auth_server` executa o FastAPI com a branch `testing`, transação de teste e provedor de IA desabilitado, para validar a autenticação, o catálogo e as fichas no Android sem deixar registros temporários. Opcionalmente, utiliza `GYM_TEST_ADMIN_EMAIL` e `GYM_TEST_ADMIN_PASSWORD` para preparar um administrador e exercícios de exemplo na transação. O procedimento completo está no [README Android](../android/README.md#integração-de-autenticação).

Para um teste real autorizado da API da OpenAI, `tests/test_live_photo_validation.py` utiliza o marcador `live_openai` e exige a variável de ambiente `GYM_LIVE_PHOTO_DIR`, apontando para uma pasta temporária com `gym.jpg`, `machine.jpg`, `dumbbells.jpg`, `cardio.jpg` e `invalid.jpg`. A execução utiliza até seis chamadas reais por rodada na branch `testing`, incluindo uma versão degradada da fotografia da academia. Os demais testes usam um provedor simulado. Consulte os resultados e as atribuições das fotografias no [roteiro de implementação](../docs/IMPLEMENTATION_PLAN.md#etapa-8--validação-integrada).

O contrato HTTP para integração com o Android é disponibilizado em `/openapi.json`, com documentação interativa em `/docs`.

A comparação de critérios fotográficos da versão 1.1 está em `tests/test_live_equipment_comparison.py` e utiliza `GYM_EQUIPMENT_COMPARISON_DIR` com três JPEGs temporários (`pec-deck.jpg`, `atx.jpg`, `chest-press.jpg`). A rodada comparativa utiliza 24 chamadas reais e, com `GYM_EQUIPMENT_COMPARISON_REFINEMENT=1`, a rodada de refinamento utiliza seis. Cada nova rodada exige autorização explícita de orçamento. Os resultados e fontes das fotos estão em [FIRST_USE_FEEDBACK.md](../docs/FIRST_USE_FEEDBACK.md#resultado-da-comparação-fotográfica-da-etapa-1).
