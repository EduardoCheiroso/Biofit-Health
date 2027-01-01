package com.biofit.health.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.biofit.health.BuildConfig
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.theme.BiofitSpacing

private data class CreditEntry(
    val name: String,
    val description: String,
    val license: String,
)

private val activeCredits = listOf(
    CreditEntry(
        name = "free-exercise-db (yuhonas/free-exercise-db)",
        description = "Base aberta de exercícios resistidos e de peso corporal importada para uso offline.",
        license = "Unlicense (domínio público)",
    ),
    CreditEntry(
        name = "MoveKit Exercise Database (movekit-dev/exercise-database)",
        description = "Catálogo de referência de exercícios de calistenia e peso corporal adaptado em formato enxuto offline (PT-BR / busca em inglês, sem vídeos).",
        license = "Creative Commons Attribution 4.0 International (CC BY 4.0)",
    ),
    CreditEntry(
        name = "Tabela TACO — 4ª edição (NEPA/Unicamp) via raulfdm/taco-api",
        description = "Tabela Brasileira de Composição de Alimentos (597 alimentos em formato JSON compacto offline com energia, proteína, carboidrato e gordura por 100 g).",
        license = "Dados acadêmicos NEPA/Unicamp; estruturação e CSVs por Raul de Melo (raulfdm/taco-api) sob MIT License",
    ),
    CreditEntry(
        name = "OpenTracks (OpenTracksApp/OpenTracks)",
        description = "Referência para filtragem de pontos GPS offline (precisão, ruído parado e saltos irreais) e cálculo de distância e ritmo sem mapas nem Google Play Services.",
        license = "Apache License 2.0",
    ),
    CreditEntry(
        name = "RunnerUp (jonasoreland/runnerup)",
        description = "Referência arquitetural de código aberto (Jonas Oreland) para treinos estruturados/intervalados (tiros), cálculo de pace alvo, voltas (laps) e alertas de áudio — adaptado em Kotlin puro e offline para Corrida e Natação.",
        license = "GNU General Public License v3.0 (GPL-3.0)",
    ),
    CreditEntry(
        name = "react-body-highlighter (giavinh79/react-body-highlighter)",
        description = "Vetores 2D anatômicos (Frente e Costas) extraídos e convertidos para Kotlin/Canvas nativo no Mapa Muscular 2D (mensal e pós-treino), sem WebView nem dependências JS.",
        license = "MIT License — Copyright (c) 2020 GV79",
    ),
    CreditEntry(
        name = "Fonte Poppins (Indian Type Foundry / Google Fonts)",
        description = "Tipografia principal embutida no aplicativo para uso totalmente offline.",
        license = "SIL Open Font License 1.1 (OFL-1.1)",
    ),
    CreditEntry(
        name = "Material Symbols / Icons (Rounded)",
        description = "Ícones vetoriais arredondados leves embutidos diretamente nos recursos do app.",
        license = "Apache License 2.0",
    ),
    CreditEntry(
        name = "AndroidX, Jetpack Compose, Material 3, Room e WorkManager",
        description = "Base de interface, banco de dados local SQLite (Room), backup agendado (WorkManager) e componentes modernos do Android (Google).",
        license = "Apache License 2.0",
    ),
    CreditEntry(
        name = "Kotlin e Kotlin Coroutines (JetBrains)",
        description = "Linguagem de programação e primitivas de concorrência assíncrona usadas no aplicativo.",
        license = "Apache License 2.0",
    ),
)

@Composable
fun HelpScreen(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.md),
    ) {
        BiofitCard(
            modifier = Modifier.widthIn(max = 720.dp),
            contentPadding = BiofitSpacing.md,
        ) {
            BiofitSectionHeader(
                title = "Sobre o Biofit-Health",
                subtitle = "Versão v${BuildConfig.VERSION_NAME} • Licença GPL-3.0",
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = "Aplicativo pessoal de treino, dieta, corrida e natação projetado com arquitetura 100% offline-first, sem criação de conta, sem anúncios, sem rastreadores e sem limites de histórico ou rotinas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = "Privacidade: todos os seus treinos, medidas corporais, refeições, corridas e preferências ficam salvos exclusivamente no armazenamento local do seu dispositivo. O aplicativo não envia dados pessoais para nenhum servidor. O acesso à internet só ocorre se você clicar manualmente em \"Verificar atualizações\" nas Configurações.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        BiofitCard(
            modifier = Modifier.widthIn(max = 720.dp),
            contentPadding = BiofitSpacing.md,
        ) {
            BiofitSectionHeader(
                title = "Aviso Importante de Saúde",
                subtitle = "Uso informativo e educacional",
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    text = "O Biofit-Health tem caráter exclusivamente informativo, educacional e de registro pessoal. Ele NÃO substitui avaliação, diagnóstico, prescrição ou acompanhamento de médico, nutricionista ou profissional de Educação Física. Antes de iniciar ou alterar treinos intensos ou planos alimentares, procure orientação profissional qualificada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.xs),
                )
            }
        }

        BiofitCard(
            modifier = Modifier.widthIn(max = 720.dp),
            contentPadding = BiofitSpacing.md,
        ) {
            BiofitSectionHeader(
                title = "Créditos e Licenças",
                subtitle = "Bases de dados, referências e bibliotecas utilizadas",
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "Sem esses projetos de código e dados abertos nada disso seria possível. Muito obrigado aos criadores e mantenedores que os disponibilizaram!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.xs),
                )
            }
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))

            activeCredits.forEachIndexed { index, entry ->
                CreditItem(entry = entry)
                if (index < activeCredits.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = BiofitSpacing.sm),
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))
    }
}

@Composable
private fun CreditItem(entry: CreditEntry) {
    Column {
        Text(
            text = entry.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = entry.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = entry.license,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
