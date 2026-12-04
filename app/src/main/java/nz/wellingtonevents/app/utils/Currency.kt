package nz.wellingtonevents.app.utils

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

private val NZD: Currency = Currency.getInstance("NZD")

/** [amount] in New Zealand dollars for [locale], as iOS `formatted(.currency(code: "NZD"))`: "$18.00" in en-NZ. */
fun formatNzd(amount: Double, locale: Locale): String =
    NumberFormat.getCurrencyInstance(locale).apply { currency = NZD }.format(amount)
