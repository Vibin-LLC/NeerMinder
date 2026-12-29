import Foundation
import HealthKit
import NeerMinderShared

@MainActor
final class HealthKitManager {
    static let shared = HealthKitManager()
    private let healthStore = HKHealthStore()

    var isAvailable: Bool {
        HKHealthStore.isHealthDataAvailable()
    }

    private var waterType: HKQuantityType { HKQuantityType(.dietaryWater) }
    private var caffeineType: HKQuantityType { HKQuantityType(.dietaryCaffeine) }
    private var bodyMassType: HKQuantityType { HKQuantityType(.bodyMass) }
    private var activeEnergyType: HKQuantityType { HKQuantityType(.activeEnergyBurned) }
    private var biologicalSexType: HKCharacteristicType { HKCharacteristicType(.biologicalSex) }

    func requestAuthorization() async throws {
        guard isAvailable else { return }
        let shareTypes: Set<HKSampleType> = [waterType, caffeineType]
        let readTypes: Set<HKObjectType> = [
            waterType,
            caffeineType,
            bodyMassType,
            activeEnergyType,
            biologicalSexType,
            HKObjectType.workoutType()
        ]
        try await healthStore.requestAuthorization(toShare: shareTypes, read: readTypes)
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
                return current.updating(
                    weightKg: detectedWeight ?? current.weightKg,
                    biologicalProfile: nextBio,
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

        if entry.effectiveHydrationMl > 0 {
            let qty = HKQuantity(unit: .literUnit(with: .milli), doubleValue: entry.effectiveHydrationMl)
            samples.append(HKQuantitySample(
                type: waterType,
                quantity: qty,
                start: date,
                end: date,
                metadata: [HKMetadataKeyExternalUUID: entry.id]
            ))
        }
        if entry.caffeineMg > 0 {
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

    /// Reads today's external Apple Health water intake, latest body weight, biological sex, and workouts into KMP store.
    func syncFromAppleHealth(into appState: NeerMinderAppState) async {
        guard isAvailable, appState.snapshot.profile.healthSyncEnabled else { return }

        let now = Date()
        let startOfDay = Calendar.current.startOfDay(for: now)
        let predicate = HKQuery.predicateForSamples(withStart: startOfDay, end: now, options: .strictStartDate)

        // 1. Read external water samples
        let waterDescriptor = HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: waterType, predicate: predicate)],
            sortDescriptors: [SortDescriptor(\.startDate, order: .forward)]
        )
        if let samples = try? await waterDescriptor.result(for: healthStore) {
            let waterDrink = model.DefaultCatalog.shared.findDrink(id: "water", customDrinks: [])
            let externalEntries: [model.DrinkEntry] = samples.compactMap { sample in
                // Skip samples written by NeerMinder itself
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
            _ = appState.mergeExternalHealthEntries(externalEntries)
        }

        // 2. Read today's workouts & active energy for dynamic goal boost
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

        // 3 & 4. Auto-fill biologicalSex (if still default .OTHER) and latest weight in a single batched profile update
        let detectedSex: model.BiologicalProfile? =
            (appState.snapshot.profile.biologicalProfile == .OTHER) ? readBiologicalSex() : nil
        let latestWeightKg = await readLatestWeightKg()
        let currentProfile = appState.snapshot.profile
        let weightChanged = latestWeightKg.map { abs($0 - currentProfile.weightKg) > 0.05 } ?? false

        if detectedSex != nil || weightChanged {
            appState.updateProfile { current in
                current.updating(
                    weightKg: weightChanged ? latestWeightKg : nil,
                    biologicalProfile: detectedSex,
                    accentPalette: detectedSex.map { NeerMinderAppState.defaultAccent(for: $0) }
                )
            }
        }
    }
}
