# Gym App — Android

Aplicativo Kotlin e Jetpack Compose, com `minSdk` 29, `targetSdk` 37 e compilação com SDK 37.2. O módulo `app` contém a Activity, as abas principais, o tema Material 3, a integração Hilt e o primeiro cliente da API. O nome inicial é Gym App e o identificador é `com.davi.gymapp`.

## Ambiente de desenvolvimento

Abra a pasta `android` no Android Studio. Neste computador, o Android Studio está disponível em `../.tools/android-studio/bin/studio64.exe`, com o SDK em `../.tools/android-sdk`. O Gradle Wrapper utiliza o Gradle 9.6.1 com checksum verificado, e o Version Catalog fixa as dependências.

Para executar pelo PowerShell a partir da pasta `android`, com as ferramentas locais já instaladas:

```powershell
$env:JAVA_HOME = (Resolve-Path ../.tools/android-studio/jbr).Path
$env:ANDROID_HOME = (Resolve-Path ../.tools/android-sdk).Path
$env:GRADLE_USER_HOME = (Resolve-Path ../.tools/gradle-home).Path
./gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:ktlintCheck :app:lintDebug
```

O arquivo `local.properties` informa ao Gradle o caminho do SDK e fica fora do controle de versão. Em outra máquina, configure o SDK pelo Android Studio ou pelo `ANDROID_HOME` e selecione um JDK compatível com a versão do Gradle.

## Comunicação com o backend

Execute o FastAPI local conforme o [README do backend](../backend/README.md). O emulador Android acessa `http://10.0.2.2:8000/api/v1/` por padrão na build de desenvolvimento. O estado da conexão e a ação de tentar novamente estão na tela Início.

No Android 17 ou superior, permita o acesso à rede local quando o aplicativo solicitar a permissão para conectar ao servidor HTTP de desenvolvimento. A build de produção possui apenas o acesso à internet necessário à API HTTPS.

Para usar uma URL diferente no desenvolvimento, incluindo um aparelho físico conectado por USB com `adb reverse tcp:8000 tcp:8000`, configure a URL no momento da compilação:

```powershell
./gradlew.bat :app:assembleDebug -PGYM_DEBUG_API_URL=http://127.0.0.1:8000/api/v1/
```

A build de produção usa por padrão `https://gym-app-api-h28c.onrender.com/api/v1/`, endereço publicado no Render. `GYM_RELEASE_API_URL` permite substituir esse endereço por outro HTTPS. A configuração de segurança de rede bloqueia tráfego HTTP sem TLS nessa build. A URL padrão de desenvolvimento continua apontando para o backend local.

## APK de distribuição

Execute `./android/sign-release.ps1` a partir da raiz do repositório neste computador. O script usa as ferramentas do SDK local, compila a variante release, alinha e assina o APK e verifica sua assinatura e alinhamento. O arquivo final fica em `android/app/build/outputs/apk/release/Gym-App-<versão>.apk`.

A chave de distribuição é mantida em `.tools/release-signing/gym-app-release.p12`, com a senha aleatória protegida pelo Windows DPAPI em `.tools/release-signing/password.dpapi`. Os dois arquivos ficam fora do Git. Preserve a chave original e sua senha de forma segura para permitir atualizações futuras do aplicativo instalado. O arquivo DPAPI é vinculado à conta Windows na qual foi criado. A chave de assinatura de distribuição é distinta da chave debug.

As [ilustrações licenciadas](../docs/EXERCISE_IMAGES.md) do catálogo são incluídas no APK para exibição sem conexão quando o catálogo já estiver disponível no dispositivo.

Para executar o teste do cliente Retrofit contra o FastAPI local já em execução:

```powershell
$env:GYM_TEST_BACKEND_URL = 'http://127.0.0.1:8000/api/v1/'
./gradlew.bat :app:testDebugUnitTest
```

Os testes unitários incluem resposta saudável, erro HTTP, JSON inválido, cancelamento, recuperação de conexão e os fluxos de autenticação com MockWebServer. A persistência criptografada possui teste instrumentado executável com `./gradlew.bat :app:connectedDebugAndroidTest` quando houver um emulador ou dispositivo conectado.

## Integração de autenticação

O aplicativo inicia nas telas de autenticação quando nenhuma conta está conectada. Cadastro, login, recuperação da conta, renovação e logout utilizam o backend existente. O logout requer conexão. A autenticação mantém as credenciais criptografadas no dispositivo conforme a [arquitetura](../docs/ARCHITECTURE.md#autenticação-no-android).

Para validar os fluxos reais de cadastro, renovação, revogação, logout e navegação, inicie o servidor de teste do backend a partir de `backend/`, com `.env.test` configurado para `testing`:

```powershell
uv run python -m tests.android_auth_server
```

O servidor escuta em `127.0.0.1:8000`, utiliza uma transação isolada para os dados de teste e desabilita o provedor de IA. Ao encerrar com Ctrl+C, os registros da transação são revertidos. Utilize somente esse servidor para os testes Android que criam contas.

Em outro terminal, a partir de `android/`, com o emulador iniciado:

```powershell
$env:GYM_TEST_BACKEND_URL = 'http://127.0.0.1:8000/api/v1/'
$env:GYM_TEST_AUTH_BACKEND_URL = 'http://127.0.0.1:8000/api/v1/'
./gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.authIntegration=true'
```

O teste instrumentado do fluxo completo utiliza a URL padrão de desenvolvimento e cria uma conta temporária, valida login automático, perfil, navegação, restauração da Activity, logout e novo login. Termine com a conta desconectada no emulador. Os testes de integração HTTP são opt-in e podem ser executados novamente com `--rerun-tasks` se o Gradle considerar as tarefas atualizadas.

## Integração do catálogo e das fichas

Para executar também o teste real do catálogo e das fichas, defina `GYM_TEST_ADMIN_EMAIL` e `GYM_TEST_ADMIN_PASSWORD` nos dois terminais antes de iniciar o servidor temporário e o Gradle. Utilize credenciais exclusivas para testes. O servidor cria dentro da transação isolada um administrador e dois exercícios de exemplo (musculação e cardio). Esses registros são revertidos ao encerrar o servidor e não constituem o conteúdo inicial real do catálogo. Com o servidor em execução e as URLs de teste da seção anterior configuradas, execute:

```powershell
./gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.authIntegration=true' '-Pandroid.testInstrumentationRunnerArguments.trainingIntegration=true' "-Pandroid.testInstrumentationRunnerArguments.adminEmail=$env:GYM_TEST_ADMIN_EMAIL" "-Pandroid.testInstrumentationRunnerArguments.adminPassword=$env:GYM_TEST_ADMIN_PASSWORD"
```

O dispositivo virtual local `GymAppApi37` foi preparado no SDK do projeto, com imagem Android 17 AOSP e aceleração WHPX disponível. Para utilizá-lo pelo Android Studio ou pela CLI, use `ANDROID_AVD_HOME` apontando para `../.tools/android-avd` e `ANDROID_USER_HOME` para `../.tools/android-user`.
