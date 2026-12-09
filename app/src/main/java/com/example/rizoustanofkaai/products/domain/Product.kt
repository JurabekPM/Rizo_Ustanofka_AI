package com.example.rizoustanofkaai.products.domain

internal data class Product(val id: String, val name: String) {
    companion object {
        const val MaxNameLength = 500

        fun nameForSaving(input: String): String? =
            input.trim().takeIf { it.isNotEmpty() && it.length <= MaxNameLength }
    }
}
