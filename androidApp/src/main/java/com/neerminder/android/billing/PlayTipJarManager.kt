package com.neerminder.android.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.neerminder.shared.model.TipJarCatalog
import com.neerminder.shared.model.TipTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.NumberFormat
import java.util.Locale

data class TipJarUiState(
    val totalTippedUsd: Double = 0.0,
    val isMonthlySupporterActive: Boolean = false,
    val localizedPrices: Map<String, String> = emptyMap(),
    val purchasingProductId: String? = null,
    val alertTitle: String? = null,
    val alertMessage: String? = null
) {
    val formattedTotalTipped: String
        get() = NumberFormat.getCurrencyInstance(Locale.US).format(totalTippedUsd)
}

/**
 * Native Google Play Billing v8 Tip Jar Manager — zero third-party SDKs, zero telemetry, 100% AFOSS.
 */
class PlayTipJarManager(context: Context) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("neerminder_tip_jar_v1", Context.MODE_PRIVATE)
    private val productDetailsById = mutableMapOf<String, ProductDetails>()

    private val _state = MutableStateFlow(
        TipJarUiState(
            totalTippedUsd = prefs.getFloat(KEY_TOTAL_USD, 0f).toDouble(),
            isMonthlySupporterActive = prefs.getBoolean(KEY_MONTHLY_ACTIVE, false)
        )
    )
    val state: StateFlow<TipJarUiState> = _state.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun connectAndQuery() {
        if (billingClient.isReady) {
            queryAllProducts()
            queryActivePurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryAllProducts()
                    queryActivePurchases()
                }
            }

            override fun onBillingServiceDisconnected() {
                // Reconnects lazily on next user action.
            }
        })
    }

    fun displayPrice(tier: TipTier): String =
        _state.value.localizedPrices[tier.productId] ?: tier.fallbackPriceDisplay

    fun launchPurchase(activity: Activity?, tier: TipTier) {
        if (activity == null) return
        val details = productDetailsById[tier.productId]
        if (details == null) {
            connectAndQuery()
            _state.update {
                it.copy(
                    alertTitle = "Tips Coming Online Soon",
                    alertMessage = "This tip option is still being activated with Google Play. Thank you so much for wanting to support NeerMinder!"
                )
            }
            return
        }

        _state.update { it.copy(purchasingProductId = tier.productId) }

        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)

        if (tier.isSubscription) {
            val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            if (offerToken != null) {
                productParamsBuilder.setOfferToken(offerToken)
            }
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _state.update {
                it.copy(
                    purchasingProductId = null,
                    alertTitle = "Could Not Launch Checkout",
                    alertMessage = result.debugMessage.ifBlank { "Please try again in a moment." }
                )
            }
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            connectAndQuery()
        }
        queryActivePurchases(showToastOnDone = true)
    }

    fun dismissAlert() {
        _state.update { it.copy(alertTitle = null, alertMessage = null) }
    }

    fun release() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        _state.update { it.copy(purchasingProductId = null) }
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach { handlePurchase(it, fromUserAction = true) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> {
                _state.update {
                    it.copy(
                        alertTitle = "Could Not Complete Tip",
                        alertMessage = result.debugMessage.ifBlank { "Play Billing returned code ${result.responseCode}." }
                    )
                }
            }
        }
    }

    private fun queryAllProducts() {
        val inAppIds = TipJarCatalog.tiers.filterNot { it.isSubscription }.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it.productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        if (inAppIds.isNotEmpty()) {
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(inAppIds).build()
            ) { result, queryResult ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val priceMap = mutableMapOf<String, String>()
                    queryResult.productDetailsList.forEach { d ->
                        productDetailsById[d.productId] = d
                        d.oneTimePurchaseOfferDetails?.formattedPrice?.let { priceMap[d.productId] = it }
                    }
                    _state.update { it.copy(localizedPrices = it.localizedPrices + priceMap) }
                }
            }
        }

        val subIds = TipJarCatalog.tiers.filter { it.isSubscription }.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it.productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        if (subIds.isNotEmpty()) {
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(subIds).build()
            ) { result, queryResult ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val priceMap = mutableMapOf<String, String>()
                    queryResult.productDetailsList.forEach { d ->
                        productDetailsById[d.productId] = d
                        val formatted = d.subscriptionOfferDetails
                            ?.firstOrNull()
                            ?.pricingPhases
                            ?.pricingPhaseList
                            ?.firstOrNull()
                            ?.formattedPrice
                        if (formatted != null) {
                            priceMap[d.productId] = "$formatted/m"
                        }
                    }
                    _state.update { it.copy(localizedPrices = it.localizedPrices + priceMap) }
                }
            }
        }
    }

    private fun queryActivePurchases(showToastOnDone: Boolean = false) {
        if (!billingClient.isReady) {
            if (showToastOnDone) {
                _state.update {
                    it.copy(
                        alertTitle = "Google Play Unavailable",
                        alertMessage = "Could not connect to Google Play Billing right now."
                    )
                }
            }
            return
        }
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val active = purchases.any {
                    it.purchaseState == Purchase.PurchaseState.PURCHASED &&
                        it.products.contains(TipJarCatalog.SUBSCRIPTION_PRODUCT_ID)
                }
                prefs.edit().putBoolean(KEY_MONTHLY_ACTIVE, active).apply()
                _state.update {
                    it.copy(
                        isMonthlySupporterActive = active,
                        alertTitle = if (showToastOnDone) "Purchases Restored" else it.alertTitle,
                        alertMessage = if (showToastOnDone) {
                            if (active) "Your monthly Tip Jar Subscription is active. Thank you for supporting NeerMinder! ❤️"
                            else "Your Google Play purchases have been synced."
                        } else it.alertMessage
                    )
                }
                purchases.forEach { handlePurchase(it, fromUserAction = false) }
            }
        }

        // Also consume any unconsumed consumable tips left pending
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases.forEach { handlePurchase(it, fromUserAction = false) }
            }
        }
    }

    private fun handlePurchase(purchase: Purchase, fromUserAction: Boolean) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val productId = purchase.products.firstOrNull() ?: return
        val tier = TipJarCatalog.tiers.firstOrNull { it.productId == productId } ?: return

        if (tier.isSubscription) {
            if (!purchase.isAcknowledged) {
                billingClient.acknowledgePurchase(
                    AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                ) {}
            }
            prefs.edit().putBoolean(KEY_MONTHLY_ACTIVE, true).apply()
            _state.update { it.copy(isMonthlySupporterActive = true) }
        } else {
            // Consume one-time tip so users can tip again anytime!
            billingClient.consumeAsync(
                ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            ) { _, _ -> }
        }

        val tokenKey = purchase.orderId ?: purchase.purchaseToken
        val seen = prefs.getStringSet(KEY_SEEN_TOKENS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (seen.add(tokenKey)) {
            val updatedTotal = _state.value.totalTippedUsd + tier.fallbackPriceUsd
            prefs.edit()
                .putStringSet(KEY_SEEN_TOKENS, seen)
                .putFloat(KEY_TOTAL_USD, updatedTotal.toFloat())
                .apply()
            _state.update { it.copy(totalTippedUsd = updatedTotal) }
        }

        if (fromUserAction) {
            _state.update {
                it.copy(
                    alertTitle = "Thank You! ❤️",
                    alertMessage = if (tier.isSubscription) {
                        "You're now a monthly NeerMinder AFOSS Supporter! Your kindness directly fuels AI development and keeps NeerMinder free & ad-free forever."
                    } else {
                        "Thank you for your ${tier.title.lowercase()}! Every bit goes straight into building and maintaining NeerMinder for everyone."
                    }
                )
            }
        }
    }

    companion object {
        private const val KEY_TOTAL_USD = "total_tipped_usd"
        private const val KEY_MONTHLY_ACTIVE = "monthly_active"
        private const val KEY_SEEN_TOKENS = "seen_tokens"
    }
}
