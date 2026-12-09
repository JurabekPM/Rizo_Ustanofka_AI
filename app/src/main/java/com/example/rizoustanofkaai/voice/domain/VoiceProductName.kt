package com.example.rizoustanofkaai.voice.domain

private val sentencePeriods = Regex("""(?<![\p{L}\p{Nd}])\.|\.(?![\p{L}\p{Nd}])""")
private val nonDecimalCommas = Regex("""(?<!\p{Nd}),|,(?!\p{Nd})""")
private val whitespace = Regex("""\s+""")

internal fun cleanVoiceProductName(text: String): String = text
    .replace(sentencePeriods, " ")
    .replace(nonDecimalCommas, " ")
    .replace(whitespace, " ")
    .trim()
