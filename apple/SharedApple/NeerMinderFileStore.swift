import Foundation
import NeerMinderShared

/// Sharded App Group file persistence (`profile_v2.json` + `entries_YYYY.json`) replacing single-blob `UserDefaults`.
/// Eliminates the iOS 4 MB `UserDefaults` limit, keeps WidgetKit RAM tiny, and performs atomic disk writes off the main thread.
public final class NeerMinderFileStore: @unchecked Sendable {
    public static let shared = NeerMinderFileStore()

    private let ioQueue = DispatchQueue(label: "llc.vibin.neerminder.filestore", qos: .userInitiated)
    private let baseDir: URL

    private init() {
        let fm = FileManager.default
        let root = fm.containerURL(forSecurityApplicationGroupIdentifier: NeerMinderAppGroup.suiteName)
            ?? fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fm.temporaryDirectory
        self.baseDir = root.appendingPathComponent("NeerMinderStoreV2", isDirectory: true)
        try? fm.createDirectory(at: baseDir, withIntermediateDirectories: true)
    }

    private var profileURL: URL { baseDir.appendingPathComponent("profile_v2.json") }

    private func shardURL(for yearKey: String) -> URL {
        baseDir.appendingPathComponent("entries_\(yearKey).json")
    }

    /// Creates a `NeerMinderStore` backed by sharded files in the shared App Group container.
    /// Pass `onlyRecentYears` (e.g. `2`) in WidgetKit extensions to avoid loading decades of historical shards.
    public func createStore(onlyRecentYears: Int? = nil) -> store.NeerMinderStore {
        let allowedYears: Set<String>? = onlyRecentYears.map { count in
            let currentYear = Calendar(identifier: .gregorian).component(.year, from: Date())
            return Set((0..<max(1, count)).map { String(currentYear - $0) })
        }

        return store.NeerMinderStore.Companion.shared.createSharded(
            onLoadProfileMeta: { [weak self] in
                self?.readString(at: self?.profileURL)
            },
            onSaveProfileMeta: { [weak self] serialized in
                guard let self else { return }
                self.writeStringAsync(serialized, to: self.profileURL)
            },
            onListShardKeysCsv: { [weak self] in
                guard let self else { return "" }
                let all = self.listShardKeysSync()
                let filtered = allowedYears.map { allowed in all.filter { allowed.contains($0) } } ?? all
                return filtered.joined(separator: ",")
            },
            onLoadShard: { [weak self] yearKey in
                guard let self else { return nil }
                return self.readString(at: self.shardURL(for: yearKey))
            },
            onSaveShard: { [weak self] yearKey, serialized in
                guard let self else { return }
                self.writeStringAsync(serialized, to: self.shardURL(for: yearKey))
            },
            onDeleteShard: { [weak self] yearKey in
                guard let self else { return }
                self.deleteFileAsync(at: self.shardURL(for: yearKey))
            }
        )
    }

    /// Blocks until any queued background file writes have flushed atomically to disk.
    public func flush() {
        ioQueue.sync {}
    }

    private func readString(at url: URL?) -> String? {
        guard let url else { return nil }
        return ioQueue.sync {
            guard let data = try? Data(contentsOf: url) else { return nil }
            return String(data: data, encoding: .utf8)
        }
    }

    private func listShardKeysSync() -> [String] {
        ioQueue.sync {
            let names = (try? FileManager.default.contentsOfDirectory(atPath: baseDir.path)) ?? []
            return names.compactMap { name -> String? in
                guard name.hasPrefix("entries_"), name.hasSuffix(".json") else { return nil }
                let key = String(name.dropFirst("entries_".count).dropLast(".json".count))
                return (key.count == 4 && key.allSatisfy(\.isNumber)) ? key : nil
            }.sorted()
        }
    }

    private func writeStringAsync(_ text: String, to url: URL) {
        let data = Data(text.utf8)
        ioQueue.async {
            try? FileManager.default.createDirectory(at: self.baseDir, withIntermediateDirectories: true)
            try? data.write(to: url, options: .atomic)
        }
    }

    private func deleteFileAsync(at url: URL) {
        ioQueue.async {
            try? FileManager.default.removeItem(at: url)
        }
    }
}
