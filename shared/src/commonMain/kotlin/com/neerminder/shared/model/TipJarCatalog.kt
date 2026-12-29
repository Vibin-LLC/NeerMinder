package com.neerminder.shared.model

import kotlinx.serialization.Serializable

@Serializable
data class TipTier(
    val productId: String,
    val title: String,
    val fallbackPriceDisplay: String,
    val fallbackPriceUsd: Double,
    val isSubscription: Boolean,
    val iconKey: String
)

@Serializable
data class TipAllocationSlice(
    val id: String,
    val title: String,
    val subtitle: String,
    val percent: Int,
    val colorHex: Long
)

@Serializable
data class OpenSourceLicense(
    val name: String,
    val license: String,
    val url: String,
    val note: String
)

/**
 * Shared AFOSS Tip Jar catalog, transparent fund allocation breakdown, and open-source attributions.
 * Used identically across iOS (StoreKit 2) and Android (Google Play Billing).
 */
object TipJarCatalog {
    const val SUBSCRIPTION_PRODUCT_ID = "llc.vibin.neerminder.tip.monthly"

    const val AFOSS_PROMISE =
        "NeerMinder is 100% AFOSS (Agentic FOSS) — free, open-source, and ad-free for everyone, forever. " +
            "Every feature is unlocked with zero paywalls; tips are completely optional and help fund AI development ❤️"

    val openSourceLicenses: List<OpenSourceLicense> = listOf(
        OpenSourceLicense(
            name = "NeerMinder",
            license = "GNU GPLv3",
            url = "https://www.gnu.org/licenses/gpl-3.0.en.html",
            note = "100% free & open-source hydration tracker by Vibin LLC."
        ),
        OpenSourceLicense(
            name = "Kotlin & Kotlin Multiplatform",
            license = "Apache License 2.0",
            url = "https://github.com/JetBrains/kotlin",
            note = "Shared hydration engine, analytics, reminders & Swift Export."
        ),
        OpenSourceLicense(
            name = "kotlinx.serialization & kotlinx.datetime",
            license = "Apache License 2.0",
            url = "https://github.com/Kotlin/kotlinx.serialization",
            note = "Cross-platform JSON persistence and calendar calculations."
        ),
        OpenSourceLicense(
            name = "Jetpack Compose, Material 3, Glance & Wear OS",
            license = "Apache License 2.0",
            url = "https://developer.android.com/jetpack/compose",
            note = "Native Android UI, Home Screen widgets & Wear OS complications."
        ),
        OpenSourceLicense(
            name = "Righteous Typeface (Astigmatic)",
            license = "SIL Open Font License 1.1",
            url = "https://fonts.google.com/specimen/Righteous",
            note = "Display font used in the Vibin LLC wordmark."
        ),
        OpenSourceLicense(
            name = "LobeHub Icons Static SVG",
            license = "MIT License",
            url = "https://github.com/lobehub/lobe-icons",
            note = "Official SVG brand marks for Gemini, Claude, and OpenAI."
        )
    )

    val tiers: List<TipTier> = listOf(
        TipTier(
            productId = SUBSCRIPTION_PRODUCT_ID,
            title = "Tip Jar Subscription",
            fallbackPriceDisplay = "$0.99/m",
            fallbackPriceUsd = 0.99,
            isSubscription = true,
            iconKey = "hearts"
        ),
        TipTier(
            productId = "llc.vibin.neerminder.tip.small",
            title = "Small Tip",
            fallbackPriceDisplay = "$1.99",
            fallbackPriceUsd = 1.99,
            isSubscription = false,
            iconKey = "cool"
        ),
        TipTier(
            productId = "llc.vibin.neerminder.tip.medium",
            title = "Medium Tip",
            fallbackPriceDisplay = "$4.99",
            fallbackPriceUsd = 4.99,
            isSubscription = false,
            iconKey = "smile"
        ),
        TipTier(
            productId = "llc.vibin.neerminder.tip.large",
            title = "Large Tip",
            fallbackPriceDisplay = "$9.99",
            fallbackPriceUsd = 9.99,
            isSubscription = false,
            iconKey = "grin"
        ),
        TipTier(
            productId = "llc.vibin.neerminder.tip.generous",
            title = "Generous Tip",
            fallbackPriceDisplay = "$19.99",
            fallbackPriceUsd = 19.99,
            isSubscription = false,
            iconKey = "heart_eyes"
        ),
        TipTier(
            productId = "llc.vibin.neerminder.tip.enormous",
            title = "Enormous Tip",
            fallbackPriceDisplay = "$49.99",
            fallbackPriceUsd = 49.99,
            isSubscription = false,
            iconKey = "amazed"
        )
    )

    val allocationSlices: List<TipAllocationSlice> = listOf(
        TipAllocationSlice(
            id = "ai_tokens",
            title = "AI Tokens & Subscriptions",
            subtitle = "Fuels Gemini, Claude & OpenAI agents building features & fixes",
            percent = 60,
            colorHex = 0xFF2B8CEE
        ),
        TipAllocationSlice(
            id = "business",
            title = "Business Expenses",
            subtitle = "Legal filings, domains, developer accounts & taxes",
            percent = 25,
            colorHex = 0xFF14B8A6
        ),
        TipAllocationSlice(
            id = "platform_fees",
            title = "Platform & Store Fees",
            subtitle = "Standard digital store processing fees",
            percent = 15,
            colorHex = 0xFFF59E0B
        )
    )
}
