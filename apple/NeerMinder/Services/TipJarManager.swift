import Foundation
import StoreKit
import Observation
import NeerMinderShared

/// Native StoreKit 2 Tip Jar Manager — zero third-party SDKs, zero telemetry, 100% AFOSS.
@MainActor
@Observable
final class TipJarManager {
    static let shared = TipJarManager()

    private static let totalTippedKey = "neerminder_total_tipped_usd_v1"
    private static let processedTxIdsKey = "neerminder_processed_tip_tx_ids_v1"

    private(set) var productsById: [String: Product] = [:]
    private(set) var totalTippedUsd: Double = 0.0
    private(set) var isMonthlySupporterActive: Bool = false
    private(set) var isLoadingProducts: Bool = false
    private(set) var purchasingProductId: String? = nil
    var statusAlertTitle: String? = nil
    var statusAlertMessage: String? = nil

    private var updatesTask: Task<Void, Never>?

    private init() {
        totalTippedUsd = NeerMinderAppGroup.defaults.double(forKey: Self.totalTippedKey)
        startTransactionListener()
        Task {
            await loadProducts()
            await refreshEntitlements()
        }
    }

    var formattedTotalTipped: String {
        let formatter = NumberFormatter()
        formatter.numberStyle = .currency
        formatter.locale = Locale(identifier: "en_US")
        return formatter.string(from: NSNumber(value: totalTippedUsd)) ?? String(format: "$%.2f", totalTippedUsd)
    }

    func displayPrice(for tier: model.TipTier) -> String {
        if let product = productsById[tier.productId] {
            return tier.isSubscription ? "\(product.displayPrice)/m" : product.displayPrice
        }
        return tier.fallbackPriceDisplay
    }

    func loadProducts() async {
        guard !isLoadingProducts else { return }
        isLoadingProducts = true
        defer { isLoadingProducts = false }

        let ids = model.TipJarCatalog.shared.tiers.map(\.productId)
        do {
            let loaded = try await Product.products(for: ids)
            var map: [String: Product] = [:]
            for product in loaded {
                map[product.id] = product
            }
            productsById = map
        } catch {
            // Keep fallback catalog prices displayed gracefully when offline or before ASC products propagate.
        }
    }

    func purchase(tier: model.TipTier) async {
        guard purchasingProductId == nil else { return }
        purchasingProductId = tier.productId
        defer { purchasingProductId = nil }

        if productsById[tier.productId] == nil {
            await loadProducts()
        }

        guard let product = productsById[tier.productId] else {
            statusAlertTitle = "Tips Coming Online Soon"
            statusAlertMessage = "This tip option is still being activated with the App Store. Thank you so much for wanting to support NeerMinder!"
            return
        }

        do {
            let result = try await product.purchase()
            switch result {
            case .success(let verification):
                let transaction = try checkVerified(verification)
                recordTip(transaction: transaction, fallbackAmountUsd: tier.fallbackPriceUsd)
                await transaction.finish()
                await refreshEntitlements()
                statusAlertTitle = "Thank You! ❤️"
                statusAlertMessage = tier.isSubscription
                    ? "You're now a monthly NeerMinder AFOSS Supporter! Your kindness directly fuels AI development and keeps NeerMinder free & ad-free forever."
                    : "Thank you for your \(tier.title.lowercased())! Every bit goes straight into building and maintaining NeerMinder for everyone."
            case .userCancelled:
                break
            case .pending:
                statusAlertTitle = "Purchase Pending"
                statusAlertMessage = "Your tip is awaiting approval and will complete automatically once confirmed."
            @unknown default:
                break
            }
        } catch {
            statusAlertTitle = "Could Not Complete Tip"
            statusAlertMessage = error.localizedDescription
        }
    }

    func restorePurchases() async {
        do {
            try await AppStore.sync()
            await refreshEntitlements()
            statusAlertTitle = "Purchases Restored"
            statusAlertMessage = isMonthlySupporterActive
                ? "Your monthly Tip Jar Subscription is active. Thank you for supporting NeerMinder! ❤️"
                : "Your App Store purchases have been synced."
        } catch {
            statusAlertTitle = "Restore Failed"
            statusAlertMessage = error.localizedDescription
        }
    }

    private func startTransactionListener() {
        updatesTask?.cancel()
        updatesTask = Task.detached(priority: .background) { [weak self] in
            for await result in Transaction.updates {
                guard let self else { return }
                await self.handleTransactionUpdate(result)
            }
        }
    }

    private func handleTransactionUpdate(_ result: VerificationResult<Transaction>) async {
        guard let transaction = try? checkVerified(result) else { return }
        let tier = model.TipJarCatalog.shared.tiers.first { $0.productId == transaction.productID }
        recordTip(transaction: transaction, fallbackAmountUsd: tier?.fallbackPriceUsd ?? 0.0)
        await transaction.finish()
        await refreshEntitlements()
    }

    private func refreshEntitlements() async {
        var monthlyActive = false
        for await result in Transaction.currentEntitlements {
            if let tx = try? checkVerified(result),
               tx.productID == model.TipJarCatalog.shared.SUBSCRIPTION_PRODUCT_ID,
               tx.revocationDate == nil {
                monthlyActive = true
            }
        }
        isMonthlySupporterActive = monthlyActive
    }

    private func recordTip(transaction: Transaction, fallbackAmountUsd: Double) {
        let txKey = String(transaction.id)
        var seen = Set(NeerMinderAppGroup.defaults.stringArray(forKey: Self.processedTxIdsKey) ?? [])
        guard !seen.contains(txKey) else { return }
        seen.insert(txKey)
        NeerMinderAppGroup.defaults.set(Array(seen), forKey: Self.processedTxIdsKey)

        let amountUsd: Double
        if let price = productsById[transaction.productID]?.price {
            amountUsd = NSDecimalNumber(decimal: price).doubleValue
        } else {
            amountUsd = fallbackAmountUsd
        }

        totalTippedUsd += max(0.0, amountUsd)
        NeerMinderAppGroup.defaults.set(totalTippedUsd, forKey: Self.totalTippedKey)
    }

    private func checkVerified<T>(_ result: VerificationResult<T>) throws -> T {
        switch result {
        case .verified(let safe):
            return safe
        case .unverified(_, let error):
            throw error
        }
    }
}
