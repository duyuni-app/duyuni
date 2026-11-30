package com.duyuni.app.model

enum class AppCurrency(val code: String, val symbolAr: String, val symbolEn: String) {
    DZD("DZD", "دج", "DZD"),
    EUR("EUR", "€", "€"),
    USD("USD", "$", "$");

    companion object {
        fun fromCode(code: String?): AppCurrency = entries.find { it.code == code } ?: DZD
    }
}
