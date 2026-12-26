package com.carangels.app.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.carangels.app.BuildConfig
import com.carangels.app.R
import com.carangels.app.data.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** What to tell the owner about a purchase. */
enum class BillingMessage(@StringRes val text: Int, val isProblem: Boolean) {
    THANKS(R.string.billing_thanks, false),
    PENDING(R.string.billing_pending, false),
    UNAVAILABLE(R.string.billing_unavailable, true),
    FAILED(R.string.billing_failed, true),
}

/**
 * Sells the [Product]s through Google Play. Google takes the payment, pays the developer account and keeps the list of
 * purchases. The app only asks what the account owns, and passes the answer to the [Store].
 */
class PlayBilling(app: Context, private val store: Store) {
    private val client = BillingClient.newBuilder(app)
        .setListener { result, purchases -> onPurchase(result, purchases.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private val _details = MutableStateFlow(emptyMap<Product, ProductDetails>())

    private val _prices = MutableStateFlow(emptyMap<Product, String>())

    /** In the owner's currency, with tax. Empty while Google Play has not answered. */
    val prices: StateFlow<Map<Product, String>> = _prices.asStateFlow()

    private val _message = MutableStateFlow<BillingMessage?>(null)
    val message: StateFlow<BillingMessage?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    /**
     * Asks Google Play what the account owns, and for prices. Called each time the app comes to the front, because a
     * purchase can also be made, paid or given back outside the app.
     */
    fun refresh() {
        if (client.isReady) return query()
        if (client.connectionState == BillingClient.ConnectionState.CONNECTING) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingResponseCode.OK) query() else Log.i(TAG, "No Google Play: ${result.describe()}")
            }

            override fun onBillingServiceDisconnected() = Unit // The library connects again by itself.
        })
    }

    private fun query() {
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { result, purchases ->
            // Without an answer the last known purchases stay valid.
            if (result.responseCode == BillingResponseCode.OK) open(purchases, complete = true) else Log.w(TAG, "No purchases: ${result.describe()}")
        }
        if (_details.value.size == Product.entries.size) return
        val wanted = Product.entries.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it.id).setProductType(BillingClient.ProductType.INAPP).build()
        }
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(wanted).build()) { result, answer ->
            if (result.responseCode != BillingResponseCode.OK) return@queryProductDetailsAsync Unit.also { Log.w(TAG, "No products: ${result.describe()}") }
            val found = answer.productDetailsList.mapNotNull { details -> Product.of(details.productId)?.let { it to details } }.toMap()
            _details.value = found
            _prices.value = found.mapNotNull { (product, details) -> details.offer?.formattedPrice?.let { product to it } }.toMap()
            if (found.size < Product.entries.size) Log.w(TAG, "Not in Play Console yet: ${(Product.entries - found.keys).joinToString { it.id }}")
        }
    }

    private val ProductDetails.offer get() = oneTimePurchaseOfferDetailsList?.firstOrNull()

    /** Opens Google's payment sheet above [activity]. */
    fun buy(activity: Activity, product: Product) {
        clearMessage()
        val details = _details.value[product]
        if (details == null) {
            _message.value = BillingMessage.UNAVAILABLE
            refresh()
            return
        }
        val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
        details.offer?.offerToken?.let(item::setOfferToken)
        val result = client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item.build())).build())
        if (result.responseCode != BillingResponseCode.OK) explain(result)
    }

    private fun onPurchase(result: BillingResult, purchases: List<Purchase>) {
        if (result.responseCode != BillingResponseCode.OK) return explain(result)
        open(purchases, complete = false)
        // Some ways to pay, such as cash in a shop, take days. Nothing is opened before the money arrived.
        _message.value = if (purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }) BillingMessage.PENDING else BillingMessage.THANKS
    }

    private fun explain(result: BillingResult) {
        Log.w(TAG, "No purchase: ${result.describe()}")
        when (result.responseCode) {
            BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
            BillingResponseCode.BILLING_UNAVAILABLE, BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.SERVICE_DISCONNECTED,
            BillingResponseCode.ITEM_UNAVAILABLE, BillingResponseCode.NETWORK_ERROR -> _message.value = BillingMessage.UNAVAILABLE
            else -> _message.value = BillingMessage.FAILED
        }
    }

    /** Opens the paid options and confirms the purchases. Google pays back a purchase that is not confirmed in three days. */
    private fun open(purchases: List<Purchase>, complete: Boolean) {
        val paid = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && isGenuine(it) }
        store.setOwned(paid.flatMap { it.productsList }.mapNotNull { Product.of(it.productId) }.toSet(), complete)
        for (purchase in paid) {
            val scans = purchase.productsList.sumOf { (Product.of(it.productId)?.scans ?: 0) * it.quantity }
            if (scans > 0) {
                store.addBoughtScans(purchase.purchaseToken, scans)
                // Also confirms the purchase, and lets the owner buy the same pack again.
                client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { result, _ -> result.logFailure("use up") }
            } else if (!purchase.isAcknowledged) {
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { it.logFailure("confirm") }
            }
        }
    }

    private fun isGenuine(purchase: Purchase): Boolean =
        PurchaseSignature.isGenuine(BuildConfig.PLAY_LICENSE_KEY, purchase.originalJson, purchase.signature).also { if (!it) Log.w(TAG, "Ignored a purchase that Google did not sign") }

    // Tried again at the next refresh.
    private fun BillingResult.logFailure(what: String) {
        if (responseCode != BillingResponseCode.OK) Log.w(TAG, "Could not $what a purchase: ${describe()}")
    }

    private fun BillingResult.describe() = "$responseCode $debugMessage"

    private companion object {
        const val TAG = "PlayBilling"
    }
}

/** Checks that a purchase comes from Google, with the public key of the app in Play Console. */
object PurchaseSignature {
    /** @param key Base64. Empty while the app is not in Play Console; then nothing can be checked and everything passes. */
    fun isGenuine(key: String, purchase: String, signature: String): Boolean {
        if (key.isEmpty()) return true
        return try {
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key)))
            Signature.getInstance("SHA1withRSA").run {
                initVerify(publicKey)
                update(purchase.toByteArray())
                verify(Base64.getDecoder().decode(signature))
            }
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IllegalArgumentException) { // Not Base64.
            false
        }
    }
}
