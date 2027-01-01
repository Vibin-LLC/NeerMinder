import Foundation
import HealthKit
import NeerMinderShared

struct HealthKitDiagnostics {
    let isAvailable: Bool
    let needsAuthorizationPrompt: Bool
    let writeWaterStatus: HKAuthorizationStatus
    let writeCaffeineStatus: HKAuthorizationStatus
    let hasReadableWater: Bool
    let todayHealthWaterMl: Double
    let hasReadableCaffeine: Bool
    let todayHealthCaffeineMg: Double
    let latestWeightKg: Double?
    let biologicalSex: model.BiologicalProfile?
    let hasReadableWorkouts: Bool
    let todayWorkoutMinutes: Int
    let hasReadableActiveEnergy: Bool
    let todayActiveCalories: Double

    @MainActor
    static var unavailable: HealthKitDiagnostics {
        HealthKitDiagnostics(
            isAvailable: false,
            needsAuthorizationPrompt: false,
            writeWaterStatus: .notDetermined,
            writeCaffeineStatus: .notDetermined,
            hasReadableWater: false,
            todayHealthWaterMl: 0,
            hasReadableCaffeine: false,
            todayHealthCaffeineMg: 0,
            latestWeightKg: nil,
            biologicalSex: nil,
            hasReadableWorkouts: false,
            todayWorkoutMinutes: 0,
            hasReadableActiveEnergy: false,
            todayActiveCalories: 0
        )
    }
}

@MainActor
final class HealthKitManager {
    static let shared = HealthKitManager()
    private let healthStore = HKHealthStore()
    private let initialBackfillKey = "neerminder_hk_initial_backfill_done_v1"

    var isAvailable: Bool {
        HKHealthStore.isHealthDataAvailable()
    }

    private var waterType: HKQuantityType { HKQuantityType(.dietaryWater) }
    private var caffeineType: HKQuantityType { HKQuantityType(.dietaryCaffeine) }
    private var bodyMassType: HKQuantityType { HKQuantityType(.bodyMass) }
    private var activeEnergyType: HKQuantityType { HKQuantityType(.activeEnergyBurned) }
    private var biologicalSexType: HKCharacteristicType { HKCharacteristicType(.biologicalSex) }

    private var shareTypes: Set<HKSampleType> {
        [waterType, caffeineType]
    }

    private var readTypes: Set<HKObjectType> {
        [
            waterType,
            caffeineType,
            bodyMassType,
            activeEnergyType,
            biologicalSexType,
            HKObjectType.workoutType()
        ]
    }

    func requestAuthorization() async throws {
        guard isAvailable else { return }
        try await healthStore.requestAuthorization(toShare: shareTypes, read: readTypes)
    }

    func authorizationRequestStatus() async -> HKAuthorizationRequestStatus {
        guard isAvailable else { return .unknown }
        return (try? await healthStore.statusForAuthorizationRequest(toShare: shareTypes, read: readTypes)) ?? .unknown
    }

    /// Reads the user's biological sex from Apple Health if authorized (returns nil if denied or unset).
    func readBiologicalSex() -> model.BiologicalProfile? {
        guard isAvailable else { return nil }
        guard let bioSex = try? healthStore.biologicalSex().biologicalSex else { return nil }
        switch bioSex {
        case .male:
            return .MALE
        case .female:
            return .FEMALE
        case .other:
            return .OTHER
        case .notSet:
            return nil
        @unknown default:
            return nil
        }
    }

    /// Reads the user's most recent body weight (kg) from Apple Health if available.
    func readLatestWeightKg() async -> Double? {
        guard isAvailable else { return nil }
        let weightDescriptor = HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: bodyMassType)],
            sortDescriptors: [SortDescriptor(\.startDate, order: .reverse)],
            limit: 1
        )
        guard let latestWeight = try? await weightDescriptor.result(for: healthStore).first else {
            return nil
        }
        let kg = latestWeight.quantity.doubleValue(for: .gramUnit(with: .kilo))
        return (kg >= 30 && kg <= 220) ? kg : nil
    }

    /// Inspects exact Write authorization statuses and probes live Read data across every HealthKit field
    /// so the Apple Health Settings screen can display transparent per-field permission & sync status.
    func inspectDiagnostics() async -> HealthKitDiagnostics {
        guard isAvailable else { return .unavailable }

        let reqStatus = await authorizationRequestStatus()
        let writeWater = healthStore.authorizationStatus(for: waterType)
        let writeCaffeine = healthStore.authorizationStatus(for: caffeineType)

        let now = Date()
        let startOfDay = Calendar.current.startOfDay(for: now)
        let todayPred = HKQuery.predicateForSamples(withStart: startOfDay, end: now, options: .strictStartDate)
        let past90Start = Calendar.current.date(byAdding: .day, value: -90, to: startOfDay) ?? startOfDay
        let recentPred = HKQuery.predicateForSamples(withStart: past90Start, end: now, options: .strictStartDate)

        // Probe Water (today sum + any recent sample in past 90d)
        let todayWaterSum = (try? await HKStatisticsQueryDescriptor(
            predicate: .quantitySample(type: waterType, predicate: todayPred),
            options: .cumulativeSum
        ).result(for: healthStore)?.sumQuantity()?.doubleValue(for: .literUnit(with: .milli))) ?? 0.0
        let anyRecentWater = ((try? await HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: waterType, predicate: recentPred)],
            sortDescriptors: [SortDescriptor(\.startDate, order: .reverse)],
            limit: 1
        ).result(for: healthStore))?.isEmpty == false) || todayWaterSum > 0

        // Probe Caffeine (today sum + any recent sample in past 90d)
        let todayCaffeineSum = (try? await HKStatisticsQueryDescriptor(
            predicate: .quantitySample(type: caffeineType, predicate: todayPred),
            options: .cumulativeSum
        ).result(for: healthStore)?.sumQuantity()?.doubleValue(for: .gramUnit(with: .milli))) ?? 0.0
        let anyRecentCaffeine = ((try? await HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: caffeineType, predicate: recentPred)],
            sortDescriptors: [SortDescriptor(\.startDate, order: .reverse)],
            limit: 1
        ).result(for: healthStore))?.isEmpty == false) || todayCaffeineSum > 0

        // Probe Weight & Biological Sex
        let weightKg = await readLatestWeightKg()
        let bioSex = readBiologicalSex()

        // Probe Workouts (today + any recent workout in past 90d)
        let todayWorkouts = (try? await HKSampleQueryDescriptor(
            predicates: [.workout(todayPred)],
            sortDescriptors: []
        ).result(for: healthStore)) ?? []
        let todayWorkoutMinutes = Int(todayWorkouts.reduce(0.0) { $0 + $1.duration / 60.0 })
        var anyRecentWorkout = !todayWorkouts.isEmpty
        if !anyRecentWorkout {
            let recentWorkouts = try? await HKSampleQueryDescriptor(
                predicates: [.workout(recentPred)],
                sortDescriptors: [SortDescriptor(\.startDate, order: .reverse)],
                limit: 1
            ).result(for: healthStore)
            anyRecentWorkout = (recentWorkouts?.isEmpty == false)
        }

        // Probe Active Energy (today + any recent sample in past 90d)
        let todayActiveKcal = (try? await HKStatisticsQueryDescriptor(
            predicate: .quantitySample(type: activeEnergyType, predicate: todayPred),
            options: .cumulativeSum
        ).result(for: healthStore)?.sumQuantity()?.doubleValue(for: .kilocalorie())) ?? 0.0
        var anyRecentEnergy = todayActiveKcal > 0
        if !anyRecentEnergy {
            let recentEnergy = try? await HKSampleQueryDescriptor(
                predicates: [.quantitySample(type: activeEnergyType, predicate: recentPred)],
                sortDescriptors: [SortDescriptor(\.startDate, order: .reverse)],
                limit: 1
            ).result(for: healthStore)
            anyRecentEnergy = (recentEnergy?.isEmpty == false)
        }

        return HealthKitDiagnostics(
            isAvailable: true,
            needsAuthorizationPrompt: reqStatus == .shouldRequest,
            writeWaterStatus: writeWater,
            writeCaffeineStatus: writeCaffeine,
            hasReadableWater: anyRecentWater,
            todayHealthWaterMl: todayWaterSum,
            hasReadableCaffeine: anyRecentCaffeine,
            todayHealthCaffeineMg: todayCaffeineSum,
            latestWeightKg: weightKg,
            biologicalSex: bioSex,
            hasReadableWorkouts: anyRecentWorkout,
            todayWorkoutMinutes: todayWorkoutMinutes,
            hasReadableActiveEnergy: anyRecentEnergy,
            todayActiveCalories: todayActiveKcal
        )
    }

    /// Imports biological sex & latest weight from Apple Health right after permission is granted.
    /// Also sets the default accent color (Ocean Blue for Male, Blossom Pink for Female) when `applySexDefaultAccent` is true.
    @discardableResult
    func importProfileCharacteristics(
        into appState: NeerMinderAppState,
        applySexDefaultAccent: Bool = true
    ) async -> (sex: model.BiologicalProfile?, weightKg: Double?) {
        let detectedSex = readBiologicalSex()
        let detectedWeight = await readLatestWeightKg()

        if detectedSex != nil || detectedWeight != nil {
            appState.updateProfile { current in
                let nextBio = detectedSex ?? current.biologicalProfile
                let nextAccent: model.AccentPalette?
                if applySexDefaultAccent, let sex = detectedSex {
                    nextAccent = NeerMinderAppState.defaultAccent(for: sex)
                } else {
                    nextAccent = nil
                }
                let resolvedChar = NeerAssetCatalog.resolvedCharacterId(
                    currentCharacterId: current.selectedCharacterId,
                    biologicalProfile: nextBio,
                    activityLevel: current.activityLevel
                )
                return current.updating(
                    weightKg: detectedWeight ?? current.weightKg,
                    biologicalProfile: nextBio,
                    selectedCharacterId: resolvedChar,
                    accentPalette: nextAccent
                )
            }
        }
        return (detectedSex, detectedWeight)
    }

    func writeDrinkEntry(_ entry: model.DrinkEntry) async {
        guard isAvailable else { return }
        let date = Date(timeIntervalSince1970: Double(entry.timestampEpochMs) / 1000.0)
        var samples: [HKSample] = []

        if entry.effectiveHydrationMl > 0, healthStore.authorizationStatus(for: waterType) == .sharingAuthorized {
            let qty = HKQuantity(unit: .literUnit(with: .milli), doubleValue: entry.effectiveHydrationMl)
            samples.append(HKQuantitySample(
                type: waterType,
                quantity: qty,
                start: date,
                end: date,
                metadata: [HKMetadataKeyExternalUUID: entry.id]
            ))
        }
        if entry.caffeineMg > 0, healthStore.authorizationStatus(for: caffeineType) == .sharingAuthorized {
            let qty = HKQuantity(unit: .gramUnit(with: .milli), doubleValue: entry.caffeineMg)
            samples.append(HKQuantitySample(
                type: caffeineType,
                quantity: qty,
                start: date,
                end: date,
                metadata: [HKMetadataKeyExternalUUID: "\(entry.id)_caffeine"]
            ))
        }
        guard !samples.isEmpty else { return }
        try? await healthStore.save(samples)
    }

    /// Backfills previous Apple Health water intake (including everything already logged today
    /// and up to `daysBack` days of history) plus today's workouts, active energy, weight, and biological sex.
    /// Includes previously written NeerMinder samples on a fresh install/reinstall (deduplicated safely in `:shared`).
    @discardableResult
    func importHistoricalHealthData(
        into appState: NeerMinderAppState,
        daysBack: Int = 90
    ) async -> Int {
        guard isAvailable else { return 0 }

        let now = Date()
        let startOfDay = Calendar.current.startOfDay(for: now)
        let historyStart = Calendar.current.date(byAdding: .day, value: -max(1, daysBack), to: startOfDay) ?? startOfDay
        let historyPredicate = HKQuery.predicateForSamples(withStart: historyStart, end: now, options: .strictStartDate)

        // Include own bundle's historical Apple Health samples when store is empty (reinstall recovery!)
        let includeOwnBundleSamples = appState.snapshot.totalEntryCount == 0

        var importedCount = 0
        let waterDescriptor = HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: waterType, predicate: historyPredicate)],
            sortDescriptors: [SortDescriptor(\.startDate, order: .forward)]
        )
        if let samples = try? await waterDescriptor.result(for: healthStore) {
            let waterDrink = model.DefaultCatalog.shared.findDrink(id: "water", customDrinks: [])
            let externalEntries: [model.DrinkEntry] = samples.compactMap { sample in
                if !includeOwnBundleSamples,
                   sample.sourceRevision.source.bundleIdentifier == Bundle.main.bundleIdentifier {
                    return nil
                }
                let ml = sample.quantity.doubleValue(for: .literUnit(with: .milli))
                guard ml > 1.0 else { return nil }
                return engine.HydrationCalculator.shared.createEntry(
                    id: "hk_\(sample.uuid.uuidString)",
                    timestampEpochMs: Int64(sample.startDate.timeIntervalSince1970 * 1000.0),
                    volumeMl: ml,
                    drinkType: waterDrink,
                    note: "Apple Health",
                    source: .HEALTH_SYNC,
                    externalHealthId: sample.uuid.uuidString
                )
            }
            if !externalEntries.isEmpty {
                importedCount = Int(appState.mergeExternalHealthEntries(externalEntries))
            }
        }

        UserDefaults.standard.set(true, forKey: initialBackfillKey)
        await syncDailyContextAndCharacteristics(into: appState)
        return importedCount
    }

    /// Reads today's external Apple Health water intake, latest body weight, biological sex, and workouts into KMP store.
    /// Automatically runs a 90-day historical backfill once on a fresh install so prior hydration data (including today) appears right away.
    @discardableResult
    func syncFromAppleHealth(into appState: NeerMinderAppState) async -> Int {
        guard isAvailable, appState.snapshot.profile.healthSyncEnabled else { return 0 }

        if !UserDefaults.standard.bool(forKey: initialBackfillKey) {
            return await importHistoricalHealthData(into: appState, daysBack: 90)
        }

        let now = Date()
        let startOfDay = Calendar.current.startOfDay(for: now)
        let predicate = HKQuery.predicateForSamples(withStart: startOfDay, end: now, options: .strictStartDate)

        var importedCount = 0
        // 1. Read today's external water samples
        let waterDescriptor = HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: waterType, predicate: predicate)],
            sortDescriptors: [SortDescriptor(\.startDate, order: .forward)]
        )
        if let samples = try? await waterDescriptor.result(for: healthStore) {
            let waterDrink = model.DefaultCatalog.shared.findDrink(id: "water", customDrinks: [])
            let externalEntries: [model.DrinkEntry] = samples.compactMap { sample in
                if sample.sourceRevision.source.bundleIdentifier == Bundle.main.bundleIdentifier {
                    return nil
                }
                let ml = sample.quantity.doubleValue(for: .literUnit(with: .milli))
                guard ml > 1.0 else { return nil }
                return engine.HydrationCalculator.shared.createEntry(
                    id: "hk_\(sample.uuid.uuidString)",
                    timestampEpochMs: Int64(sample.startDate.timeIntervalSince1970 * 1000.0),
                    volumeMl: ml,
                    drinkType: waterDrink,
                    note: "Apple Health",
                    source: .HEALTH_SYNC,
                    externalHealthId: sample.uuid.uuidString
                )
            }
            if !externalEntries.isEmpty {
                importedCount = Int(appState.mergeExternalHealthEntries(externalEntries))
            }
        }

        await syncDailyContextAndCharacteristics(into: appState)
        return importedCount
    }

    private func syncDailyContextAndCharacteristics(into appState: NeerMinderAppState) async {
        let now = Date()
        let startOfDay = Calendar.current.startOfDay(for: now)
        let predicate = HKQuery.predicateForSamples(withStart: startOfDay, end: now, options: .strictStartDate)

        // Read today's workouts & active energy for dynamic goal boost
        let workoutDescriptor = HKSampleQueryDescriptor(
            predicates: [.workout(predicate)],
            sortDescriptors: []
        )
        let workouts = (try? await workoutDescriptor.result(for: healthStore)) ?? []
        let workoutMinutes = Int32(workouts.reduce(0.0) { $0 + $1.duration / 60.0 })

        let energyDescriptor = HKStatisticsQueryDescriptor(
            predicate: .quantitySample(type: activeEnergyType, predicate: predicate),
            options: .cumulativeSum
        )
        let activeKcal = (try? await energyDescriptor.result(for: healthStore)?.sumQuantity()?.doubleValue(for: .kilocalorie())) ?? 0.0

        appState.updateDynamicGoalContext(
            model.DynamicGoalContext(
                temperatureCelsius: nil,
                humidityPercent: nil,
                workoutMinutesToday: workoutMinutes,
                activeCaloriesBurnedToday: activeKcal
            )
        )

        // Auto-fill biologicalSex (if still default .OTHER) and latest weight in a single batched profile update
        let detectedSex: model.BiologicalProfile? =
            (appState.snapshot.profile.biologicalProfile == .OTHER) ? readBiologicalSex() : nil
        let latestWeightKg = await readLatestWeightKg()
        let currentProfile = appState.snapshot.profile
        let weightChanged = latestWeightKg.map { abs($0 - currentProfile.weightKg) > 0.05 } ?? false

        if detectedSex != nil || weightChanged {
            appState.updateProfile { current in
                let nextBio = detectedSex ?? current.biologicalProfile
                let resolvedChar = NeerAssetCatalog.resolvedCharacterId(
                    currentCharacterId: current.selectedCharacterId,
                    biologicalProfile: nextBio,
                    activityLevel: current.activityLevel
                )
                return current.updating(
                    weightKg: weightChanged ? latestWeightKg : nil,
                    biologicalProfile: detectedSex,
                    selectedCharacterId: resolvedChar,
                    accentPalette: detectedSex.map { NeerMinderAppState.defaultAccent(for: $0) }
                )
            }
        }
    }
}
