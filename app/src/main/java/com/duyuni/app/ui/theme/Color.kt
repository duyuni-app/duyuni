package com.duyuni.app.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Primary Brand Colors — Duyuni Purple & Sky Blue Palette
// ============================================================================

// Light Theme Primary (Deep Purple & Soft Lavender)
val PurplePrimary = Color(0xFF6D28D9)
val PurpleOnPrimary = Color(0xFFFFFFFF)
val PurplePrimaryContainer = Color(0xFFEDE9FE)
val PurpleOnPrimaryContainer = Color(0xFF2E1065)

// Light Theme Secondary (Sky Blue & Soft Sky)
val SkySecondary = Color(0xFF0EA5E9)
val SkyOnSecondary = Color(0xFFFFFFFF)
val SkySecondaryContainer = Color(0xFFE0F2FE)
val SkyOnSecondaryContainer = Color(0xFF0C4A6E)

// Light Theme Tertiary (Violet Accent)
val VioletTertiary = Color(0xFF7C3AED)
val VioletOnTertiary = Color(0xFFFFFFFF)
val VioletTertiaryContainer = Color(0xFFF3E8FF)
val VioletOnTertiaryContainer = Color(0xFF3B0764)

// Light Theme Neutrals
val LightBackground = Color(0xFFFAFAFC)
val LightOnBackground = Color(0xFF1A1826)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF1A1826)
val LightSurfaceVariant = Color(0xFFF4F4F8)
val LightOnSurfaceVariant = Color(0xFF4B4B57)
val LightOutline = Color(0xFF9A9AA6)

// Dark Theme Colors (Warm Dark Purple & Sky Blue Bright)
val DarkPrimary = Color(0xFFA78BFA)
val DarkOnPrimary = Color(0xFF2E1065)
val DarkPrimaryContainer = Color(0xFF4C1D95)
val DarkOnPrimaryContainer = Color(0xFFEDE9FE)

val DarkSecondary = Color(0xFF38BDF8)
val DarkOnSecondary = Color(0xFF0C4A6E)
val DarkSecondaryContainer = Color(0xFF0C4A6E)
val DarkOnSecondaryContainer = Color(0xFFE0F2FE)

val DarkTertiary = Color(0xFFC4B5FD)
val DarkOnTertiary = Color(0xFF3B0764)
val DarkTertiaryContainer = Color(0xFF5B21B6)
val DarkOnTertiaryContainer = Color(0xFFF3E8FF)

val DarkBackground = Color(0xFF14121F)
val DarkOnBackground = Color(0xFFECEAF3)
val DarkSurface = Color(0xFF1A1826)
val DarkOnSurface = Color(0xFFECEAF3)
val DarkSurfaceVariant = Color(0xFF262433)
val DarkOnSurfaceVariant = Color(0xFFB4B2C0)
val DarkOutline = Color(0xFF6E6C7A)

// ============================================================================
// Status & Financial Indicators (SEMANTIC — MUST NOT CHANGE)
// ============================================================================
val DebtOwedToYouColor = Color(0xFF059669) // Lent (Positive / In your favor — لك)
val DebtOwedToYouContainer = Color(0xFFD1FAE5)
val DebtYouOweColor = Color(0xFFDC2626)    // Borrowed (Negative / You owe — عليك)
val DebtYouOweContainer = Color(0xFFFEE2E2)
val DebtOverdueColor = Color(0xFFB91C1C)
val DebtDueSoonColor = Color(0xFFD97706)
val DebtSettledColor = Color(0xFF4B5563)

// ============================================================================
// Net Balance Card — Light Mode Theme (Updated for Purple Identity)
// ============================================================================
val NetBalanceCardBgLight = Color(0xFFF5F3FF)       // Soft lavender surface
val NetBalanceBorderLight = Color(0xFFE5E1F5)       // Subtle lavender border
val NetBalanceTextPrimaryLight = Color(0xFF2E1065)  // Purple ink
val NetBalanceTextSecondaryLight = Color(0xFF6D28D9)// Muted purple
val NetBalanceDividerLight = Color(0xFFE5E1F5)      // Subtle lavender divider
val NetBalancePositiveTealLight = Color(0xFF0E7A5F) // Rich deep brand emerald-teal (SEMANTIC)
val NetBalanceNegativeRedLight = Color(0xFFC62828)  // Calm deep red (SEMANTIC)

// ============================================================================
// Net Balance Card — Dark Mode Theme (Updated for Purple Identity)
// ============================================================================
val NetBalanceCardBgDark = Color(0xFF1F1B2E)        // Dark purple card
val NetBalanceBorderDark = Color(0xFF2E2A3F)        // Dark purple border
val NetBalanceTextPrimaryDark = Color(0xFFF0EEF8)   // Off-white for net amount
val NetBalanceTextSecondaryDark = Color(0xFFA8A4B8) // Muted purple-gray secondary text
val NetBalanceDividerDark = Color(0xFF2E2A3F)       // Dark divider
val NetBalancePositiveTealDark = Color(0xFF34D399)  // Restrained glowing teal (SEMANTIC)
val NetBalanceNegativeRedDark = Color(0xFFF87171)   // Restrained soft red (SEMANTIC)

// Legacy aliases
val NetBalanceTextPrimary = NetBalanceTextPrimaryDark
val NetBalanceTextSecondary = NetBalanceTextSecondaryDark
val NetBalanceDivider = NetBalanceDividerDark
val NetBalancePositiveTeal = NetBalancePositiveTealDark
val NetBalanceNegativeRed = NetBalanceNegativeRedDark
