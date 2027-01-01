package com.biofit.health.ui.navigation

import androidx.annotation.DrawableRes
import com.biofit.health.R

enum class AppDestination(
    val title: String,
    val subtitle: String,
    @DrawableRes val iconRes: Int,
    val isSecondary: Boolean = false,
) {
    PAINEL(
        title = "Painel",
        subtitle = "Resumo da semana e sequência de treinos",
        iconRes = R.drawable.ic_dashboard,
    ),
    TREINO_HOJE(
        title = "Treino de hoje",
        subtitle = "Séries, repetições, cargas e descanso",
        iconRes = R.drawable.ic_workout,
    ),
    EVOLUCAO(
        title = "Evolução",
        subtitle = "Volume mensal por grupo muscular e progresso de carga",
        iconRes = R.drawable.ic_evolution,
    ),
    RECORDES(
        title = "Recordes",
        subtitle = "Melhores marcas por exercício e data",
        iconRes = R.drawable.ic_records,
    ),
    MEDIDAS(
        title = "Medidas corporais",
        subtitle = "Peso, gordura, circunferências, simetria e métricas próprias",
        iconRes = R.drawable.ic_measurements,
    ),
    HISTORICO(
        title = "Histórico completo",
        subtitle = "Toda a linha do tempo de treinos, busca e estatísticas acumuladas",
        iconRes = R.drawable.ic_workout,
    ),
    CRONOMETRO(
        title = "Cronômetro",
        subtitle = "Voltas, contagem regressiva, Tabata e EMOM",
        iconRes = R.drawable.ic_timer,
    ),
    DIETA(
        title = "Dieta",
        subtitle = "Tabela TACO, receitas e planner semanal de refeições",
        iconRes = R.drawable.ic_diet,
    ),
    CORRIDA(
        title = "Corrida",
        subtitle = "GPS offline, passos do dia, histórico e planner semanal",
        iconRes = R.drawable.ic_run,
    ),
    CALENDARIO(
        title = "Calendário",
        subtitle = "Visão de mês e semana, deload, agenda e exportação .ics",
        iconRes = R.drawable.ic_calendar,
    ),
    CONFIGURACOES(
        title = "Configurações",
        subtitle = "Backup, CSV/Hevy, módulos, Painel, bateria e tema",
        iconRes = R.drawable.ic_settings,
        isSecondary = true,
    ),
    AJUDA(
        title = "Ajuda",
        subtitle = "Informações do app, créditos e licenças",
        iconRes = R.drawable.ic_help,
        isSecondary = true,
    ),
    ;

    companion object {
        val primaryDestinations = entries.filterNot { it.isSecondary }
    }
}
