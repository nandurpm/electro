package com.electrokit.app.domain

/** Offline worked inputs; values use the calculator's base units or explicit engineering suffixes. */
internal val calculatorExamples =
    mapOf(
        4 to mapOf("v" to "5", "r" to "1k"),
        7 to mapOf("vin" to "12", "r1" to "10k", "r2" to "10k", "load" to "10k"),
        19 to mapOf("length" to "2", "area" to "0.25", "i" to "1", "v" to "5", "temp" to "20"),
    )

/** Create a fresh mode-zero input snapshot with no stale unit-selector exponents. */
internal fun workedExampleInputs(id: Int): Map<String, String>? =
    calculatorExamples[id]?.let { example ->
        Calculators.spec(id).fields.associate { it.key to (example[it.key] ?: it.initial) }
    }
