package br.com.movva.feature.checkin.domain

import br.com.movva.core.util.diaAnteriorIso

data class CheckIn(
    val data: String,
    val treinoFeito: Boolean,
    val dietaSeguida: Boolean,
) {
    // dia conta pra streak se treino OU dieta foram registrados
    val temAtividade: Boolean get() = treinoFeito || dietaSeguida
}

/**
 * Calcula quantos dias consecutivos com atividade existem até [hojeIso].
 * Se hoje ainda não teve atividade, começa a contar de ontem para trás (sem quebrar a sequência antes do dia acabar).
 */
fun calcularStreak(
    hojeIso: String,
    checkIns: List<CheckIn>,
    limiteDias: Int = 400,
): Int {
    val porData = checkIns.associateBy { it.data }
    var data = hojeIso
    var checkIn = porData[data]

    if (checkIn?.temAtividade != true) {
        data = diaAnteriorIso(data)
        checkIn = porData[data]
    }

    var dias = 0
    while (checkIn?.temAtividade == true && dias < limiteDias) {
        dias++
        data = diaAnteriorIso(data)
        checkIn = porData[data]
    }
    return dias
}
