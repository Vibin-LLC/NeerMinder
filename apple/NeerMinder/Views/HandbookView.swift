import SwiftUI
import NeerMinderShared

struct HandbookView: View {
    @Environment(NeerMinderAppState.self) private var appState
    private var handbook: analytics.HandbookSnapshot { appState.snapshot.handbook }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    // Streak & Lifetime Hero Card
                    HStack(spacing: 14) {
                        heroMetric(
                            title: "Current Streak",
                            value: "\(handbook.currentStreakDays)d",
                            icon: "flame.fill",
                            color: .orange
                        )
                        heroMetric(
                            title: "Best Streak",
                            value: "\(handbook.bestStreakDays)d",
                            icon: "crown.fill",
                            color: .yellow
                        )
                        heroMetric(
                            title: "Lifetime",
                            value: String(format: "%.1fL", handbook.totalLifetimeLiters),
                            icon: "water.waves",
                            color: appState.accentColor
                        )
                    }

                    // Tip of the Day
                    VStack(alignment: .leading, spacing: 8) {
                        Label("Today's Hydration Tip", systemImage: "lightbulb.fill")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(appState.accentColor)
                        Text(handbook.tipOfTheDay.title)
                            .font(.headline)
                        Text(handbook.tipOfTheDay.body)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(appState.accentColor.opacity(0.10), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                    // Challenges
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Active Challenges")
                            .font(.headline)

                        ForEach(handbook.challenges, id: \.id) { challenge in
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Image(systemName: NeerMinderIconMapper.sfSymbol(for: challenge.iconKey))
                                        .foregroundStyle(appState.accentColor)
                                    Text(challenge.title)
                                        .font(.subheadline.weight(.semibold))
                                    Spacer()
                                    Text("\(challenge.completedDays)/\(challenge.targetDays) days")
                                        .font(.caption.weight(.bold))
                                        .foregroundStyle(appState.accentColor)
                                }
                                Text(challenge.description)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                ProgressView(value: Double(challenge.completedDays), total: Double(max(1, challenge.targetDays)))
                                    .tint(appState.accentColor)
                            }
                            .padding(14)
                            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                        }
                    }

                    // Achievements Grid
                    VStack(alignment: .leading, spacing: 10) {
                        let unlockedCount = handbook.achievements.filter(\.isUnlocked).count
                        HStack {
                            Text("Achievements")
                                .font(.headline)
                            Spacer()
                            Text("\(unlockedCount)/\(handbook.achievements.count) Unlocked")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                        }

                        LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                            ForEach(handbook.achievements, id: \.id) { item in
                                VStack(spacing: 8) {
                                    ZStack {
                                        Circle()
                                            .fill(item.isUnlocked ? appState.accentColor.opacity(0.18) : Color.secondary.opacity(0.12))
                                            .frame(width: 52, height: 52)
                                        Image(systemName: NeerMinderIconMapper.sfSymbol(for: item.iconKey))
                                            .font(.title2)
                                            .foregroundStyle(item.isUnlocked ? appState.accentColor : .secondary)
                                    }
                                    Text(item.title)
                                        .font(.subheadline.weight(.semibold))
                                        .multilineTextAlignment(.center)
                                    Text(item.subtitle)
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                        .multilineTextAlignment(.center)
                                        .lineLimit(2)
                                    ProgressView(value: item.progress)
                                        .tint(item.isUnlocked ? .green : appState.accentColor)
                                }
                                .padding(12)
                                .frame(maxWidth: .infinity)
                                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                                .opacity(item.isUnlocked ? 1.0 : 0.78)
                            }
                        }
                    }

                    // Science Handbook Tips
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Hydration Science Guide")
                            .font(.headline)

                        ForEach(handbook.allTips, id: \.id) { tip in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(tip.category.uppercased())
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(appState.accentColor)
                                Text(tip.title)
                                    .font(.subheadline.weight(.semibold))
                                Text(tip.body)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                    }
                }
                .padding(18)
            }
            .navigationTitle("Handbook")
        }
    }

    private func heroMetric(title: String, value: String, icon: String, color: Color) -> some View {
        VStack(spacing: 6) {
            Image(systemName: icon)
                .font(.title3)
                .foregroundStyle(color)
            Text(value)
                .font(.title3.weight(.bold))
            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 14)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}
