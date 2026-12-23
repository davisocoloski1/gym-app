package com.davi.gymapp

import android.Manifest
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NavigationTest {
    @get:Rule(order = 0)
    val permissionRule =
        GrantPermissionRule.grant(
            *if (Build.VERSION.SDK_INT >= 37) arrayOf(Manifest.permission.ACCESS_LOCAL_NETWORK) else emptyArray(),
        )

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun userCanNavigateBetweenTheFourMainSections() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("authIntegration") == "true")
        composeRule.waitUntil(45_000) {
            composeRule.onAllNodesWithText("Entre na sua conta").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Perfil").fetchSemanticsNodes().isNotEmpty() ||
                composeRule
                    .onAllNodesWithText(
                        "Sua sessão expirou. Você pode continuar este treino e entrar novamente depois.",
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
        }
        if (composeRule
                .onAllNodesWithText(
                    "Sua sessão expirou. Você pode continuar este treino e entrar novamente depois.",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        ) {
            composeRule.onNodeWithText("Entrar").performClick()
            waitForText("Entre na sua conta")
        }
        if (composeRule.onAllNodesWithText("Perfil").fetchSemanticsNodes().isNotEmpty()) logout()
        val email = "android-${UUID.randomUUID()}@example.com"
        val password = "Test-password123!"
        composeRule.onNodeWithText("Criar conta").performClick()
        composeRule.onNodeWithText("Nome").performTextInput("Usuário de teste")
        composeRule.onNodeWithText("E-mail").performTextInput(email)
        composeRule.onNodeWithText("Senha").performTextInput(password)
        composeRule.onNodeWithText("Confirmar senha").performTextInput(password)
        composeRule.onNodeWithText("Cadastrar").performClick()
        waitForText("Hoje")
        composeRule.onNodeWithText("Hoje").assertIsDisplayed()
        composeRule.onNodeWithText("Perfil").performClick()
        waitForText("Seu perfil")
        verifySettings()
        composeRule.onNodeWithText("Início").performClick()
        waitForText("Hoje")
        composeRule.onNodeWithText("Ver fichas").performClick()
        composeRule.onNodeWithText("Suas fichas").assertIsDisplayed()
        composeRule.onNodeWithText("Nova ficha").performClick()
        composeRule.onNodeWithText("Nome da ficha").performTextInput("Ficha Android")
        composeRule.onNodeWithText("Adicionar treino").performScrollTo().performClick()
        waitForText("Editar treino")
        val trainingIntegration = InstrumentationRegistry.getArguments().getString("trainingIntegration") == "true"
        if (trainingIntegration) {
            chooseExercise("Adicionar exercício", "Android teste força")
            composeRule.onNodeWithText("Séries").performScrollTo().performTextInput("3")
            composeRule.onNodeWithText("Séries").assertTextContains("3")
            chooseExercise("Selecionar cardio", "Android teste cardio")
            composeRule.onNodeWithText("Duração (segundos)").performScrollTo().performTextInput("600")
            composeRule.onNodeWithText("Distância (metros)").performScrollTo().performTextInput("1000")
            composeRule.onNodeWithText("Duração (segundos)").assertTextContains("600")
            composeRule.onNodeWithText("Distância (metros)").assertTextContains("1000")
        }
        composeRule.onNodeWithText("Concluir edição do treino").performScrollTo().performClick()
        composeRule.onNodeWithText("Salvar ficha").performScrollTo().performClick()
        waitForText("Ficha Android")
        waitForText("Ficha ativa")
        if (trainingIntegration) composeRule.onNodeWithText("Android teste força").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Voltar às fichas").performClick()
        composeRule.onNodeWithText("Catálogo de exercícios").performScrollTo().performClick()
        waitForText("Catálogo de exercícios")
        composeRule.onNodeWithText("Fichas").performClick()
        waitForText("Suas fichas")
        composeRule.onNodeWithText("Histórico").performClick()
        composeRule.waitUntil(30_000) { composeRule.onNodeWithText("Treinos").isDisplayed() }
        composeRule.onNodeWithText("Perfil").performClick()
        composeRule.onNodeWithText("Seu perfil").assertIsDisplayed()
        composeRule.onNodeWithText("Usuário de teste").assertIsDisplayed()
        composeRule.onNodeWithText(email).assertIsDisplayed()
        composeRule.onNodeWithText("Início").performClick()
        composeRule.onNodeWithText("Hoje").assertIsDisplayed()
        waitForText("Ficha Android")
        if (!trainingIntegration) {
            composeRule.activityRule.scenario.recreate()
            waitForText("Hoje")
            logout()
            composeRule.onNodeWithText("E-mail").performTextInput(email)
            composeRule.onNodeWithText("Senha").performTextInput(password)
            composeRule.onNodeWithText("Entrar").performClick()
            waitForText("Hoje")
        }
        logout()
        if (trainingIntegration) {
            val arguments = InstrumentationRegistry.getArguments()
            composeRule.onNodeWithText("E-mail").performTextInput(checkNotNull(arguments.getString("adminEmail")))
            composeRule.onNodeWithText("Senha").performTextInput(checkNotNull(arguments.getString("adminPassword")))
            composeRule.onNodeWithText("Entrar").performClick()
            waitForText("Hoje")
            composeRule.onNodeWithText("Perfil").performClick()
            composeRule.onNodeWithText("Gerenciar catálogo").performClick()
            waitForText("Gerenciar catálogo")
            composeRule.onNodeWithText("Grupos musculares").performClick()
            composeRule.onNodeWithText("Novo grupo muscular").performScrollTo().performClick()
            val groupName = "Grupo UI ${UUID.randomUUID()}"
            composeRule.onNodeWithText("Nome").performTextInput(groupName)
            composeRule.onNodeWithText("Salvar").performClick()
            composeRule.waitUntil(45_000) { composeRule.onAllNodesWithText("Salvar").fetchSemanticsNodes().isEmpty() }
            waitForCatalog()
            composeRule.onNodeWithTag("exercise-catalog").performScrollToNode(hasText(groupName))
            composeRule.onNodeWithText("Perfil").performClick()
            composeRule.onNodeWithText("Gerenciar fichas padrão").performClick()
            waitForText("Nova ficha padrão")
            logout()
        }
    }

    private fun chooseExercise(
        action: String,
        name: String,
    ) {
        composeRule.onNodeWithText(action).performScrollTo().performClick()
        waitForText("Selecionar exercício")
        composeRule.onNodeWithText("Buscar exercício").performTextInput(name)
        composeRule.onNodeWithText("Buscar").performScrollTo().performClick()
        waitForCatalog()
        val result = hasText(name) and !hasSetTextAction()
        composeRule.onNodeWithTag("exercise-catalog").performScrollToNode(result)
        composeRule.onNode(result).performClick()
        composeRule.onNodeWithText("Adicionar ao treino").performClick()
    }

    private fun verifySettings() {
        composeRule.onNodeWithText("Configurações").performScrollTo().performClick()
        composeRule.onNodeWithText("Escuro").performClick()
        composeRule.activityRule.scenario.onActivity {
            assertEquals("Dark", it.getSharedPreferences("appearance", 0).getString("theme", null))
        }
        composeRule.onNodeWithText("Sistema").performClick()
        composeRule.onNodeWithText("Lembrete de treino").performScrollTo().performClick()
        waitForText("Diariamente às 03:00")
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("Mensagens motivacionais personalizadas").performScrollTo().performClick()

        fun addMessage(
            text: String,
            count: Int,
        ) {
            composeRule.waitUntil(30_000) {
                composeRule.onAllNodes(hasText("Adicionar mensagem") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Adicionar mensagem").performClick()
            composeRule.onNodeWithText("Mensagem").performTextInput(text)
            composeRule.onNodeWithText("Salvar").performClick()
            waitForText("$count/15 mensagens")
            waitForText(text)
        }
        addMessage("Primeira mensagem", 1)
        addMessage("Segunda mensagem", 2)
        val handles = composeRule.onAllNodesWithContentDescription("Segure e arraste para reordenar")
        val distance =
            handles[0]
                .fetchSemanticsNode()
                .boundsInRoot.center.y -
                handles[1]
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y
        handles[1].performTouchInput {
            down(center)
            advanceEventTime(700)
            moveBy(Offset(0f, distance))
            up()
        }
        composeRule.waitUntil(30_000) {
            val first =
                composeRule
                    .onNodeWithText("Primeira mensagem")
                    .fetchSemanticsNode()
                    .boundsInRoot.top
            val second =
                composeRule
                    .onNodeWithText("Segunda mensagem")
                    .fetchSemanticsNode()
                    .boundsInRoot.top
            second < first
        }
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("Mensagens motivacionais personalizadas").performScrollTo().performClick()
        waitForText("Segunda mensagem")
        assertTrue(
            composeRule
                .onNodeWithText("Segunda mensagem")
                .fetchSemanticsNode()
                .boundsInRoot.top <
                composeRule
                    .onNodeWithText("Primeira mensagem")
                    .fetchSemanticsNode()
                    .boundsInRoot.top,
        )
    }

    private fun waitForCatalog() {
        composeRule.waitUntil(45_000) {
            val catalog = composeRule.onAllNodesWithTag("exercise-catalog").fetchSemanticsNodes().singleOrNull()
            catalog != null && catalog.config[SemanticsProperties.CollectionInfo].rowCount > 2
        }
    }

    private fun logout() {
        composeRule.onNodeWithText("Perfil").performClick()
        composeRule.onNodeWithText("Configurações").performScrollTo().performClick()
        waitForText("Sair da conta")
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodes(hasText("Sair da conta") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Sair da conta").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirmar saída").performClick()
        waitForText("Entre na sua conta")
    }

    private fun waitForText(text: String) {
        try {
            composeRule.waitUntil(30_000) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Throwable) {
            throw AssertionError("Expected '$text'. UI: ${composeRule.onRoot().printToString(maxDepth = 6)}", error)
        }
    }
}
