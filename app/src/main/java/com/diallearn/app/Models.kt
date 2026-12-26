package com.diallearn.app

data class PhoneCard(
    val id: String,
    val emoji: String,
    val labelTe: String,
    val labelEn: String,
    val number: String,
    val meaningTe: String,
    val meaningEn: String,
    val isEmergency: Boolean = false
) {
    fun displayTitle(): String {
        return if (labelTe.isNotBlank() && labelEn.isNotBlank()) {
            "$labelTe ($labelEn)"
        } else {
            labelTe.ifBlank { labelEn }
        }
    }
}
