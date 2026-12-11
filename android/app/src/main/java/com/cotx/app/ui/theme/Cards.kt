package com.cotx.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * Standart içerik kartı: açık gri sayfa üstünde beyaz (koyu temada koyu yüzey) zemin ve ince kenar.
 * Gölge yok; kartları kenar ayırır. Durum bildiren kartlar (onay, uyarı) kendi renkli zeminini kullanır.
 */
@Composable
fun appCardColors(): CardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)

@Composable
fun appCardBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
