import SwiftUI
import NeerMinderShared

/// Visual Character Selection modal matching `character selection.heic`:
/// Live water-filled hero preview at top, horizontal category pills (`Classic`, `Summer`, `Winter`,
/// `Robots`, `Memes` featuring Tung Tung Tung Sahur, `Vessels`), and a 3-column visual preview grid!
struct CharacterSelectionSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    @State private var selectedCategory: String = "Classic"

    private var profile: model.UserProfile { appState.snapshot.profile }

    private var currentCharacterId: String {
        switch profile.homeDisplayStyle {
        case .MASCOT_DROP: return "vessel_drop"
        case .BOTTLE: return "vessel_bottle"
        case .LOTUS: return "vessel_lotus"
        default: return profile.selectedCharacterId
        }
    }

    private var filteredCharacters: [NeerCharacterOption] {
        NeerAssetCatalog.characters.filter { $0.category == selectedCategory }
    }

    var body: some View {
        VStack(spacing: 14) {
            // Top Bar: Liquid Glass × Close + "Characters" Title
            HStack {
                Button { dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 40, height: 40)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)

                Spacer()
                Text("Characters")
                    .font(.headline.weight(.bold))
                Spacer()
                Color.clear.frame(width: 40, height: 40)
            }
            .padding(.horizontal, 18)
            .padding(.top, 14)

            // Large Live Water-Filled Hero Preview of Active Character
            VStack(spacing: 6) {
                TiltLiquidVesselView(
                    progress: max(0.42, appState.snapshot.todaySummary.progressRatio),
                    style: profile.homeDisplayStyle == .RINGS || profile.homeDisplayStyle == .WAVE ? .SILHOUETTE : profile.homeDisplayStyle,
                    silhouette: profile.silhouetteVariant,
                    characterId: profile.selectedCharacterId,
                    segments: appState.snapshot.todaySummary.segments,
                    accentColor: appState.accentColor
                )
                .frame(width: 148, height: 220)
                .animation(.spring(response: 0.40, dampingFraction: 0.78), value: currentCharacterId)

                Text(NeerAssetCatalog.character(for: currentCharacterId).name)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(appState.accentColor)
            }

            // Horizontal Category Tabs (Classic | Summer | Winter | Robots | Memes | Vessels)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 22) {
                    ForEach(NeerAssetCatalog.categories, id: \.self) { cat in
                        let active = selectedCategory == cat
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            withAnimation(.spring(response: 0.30, dampingFraction: 0.80)) {
                                selectedCategory = cat
                            }
                        } label: {
                            Text(cat)
                                .font(.headline.weight(active ? .bold : .medium))
                                .foregroundStyle(active ? appState.accentColor : .secondary)
                                .padding(.vertical, 6)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 22)
            }

            // 3-Column Visual Character Preview Grid (User sees every character BEFORE selecting!)
            ScrollView {
                LazyVGrid(
                    columns: [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)],
                    spacing: 14
                ) {
                    ForEach(filteredCharacters) { option in
                        let isSelected = currentCharacterId == option.id
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            selectCharacter(option)
                        } label: {
                            VStack(spacing: 6) {
                                characterPreviewThumbnail(option)
                                    .frame(height: 112)
                                Text(option.name)
                                    .font(.caption.weight(isSelected ? .bold : .medium))
                                    .foregroundStyle(isSelected ? appState.accentColor : .primary)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.8)
                            }
                            .padding(.vertical, 10)
                            .padding(.horizontal, 6)
                            .frame(maxWidth: .infinity)
                            .background(
                                isSelected ? Color.neerBlueGlassCard : Color(.secondarySystemGroupedBackground),
                                in: RoundedRectangle(cornerRadius: 22, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 22, style: .continuous)
                                    .stroke(isSelected ? appState.accentColor : Color.primary.opacity(0.06), lineWidth: isSelected ? 2.5 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 28)
            }
        }
        .background(Color.neerCanvasBackground)
        .onAppear {
            selectedCategory = NeerAssetCatalog.character(for: currentCharacterId).category
        }
    }

    @ViewBuilder
    private func characterPreviewThumbnail(_ option: NeerCharacterOption) -> some View {
        if let prefix = option.assetPrefix {
            Image("\(prefix)_lineart")
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
                .foregroundStyle(.primary.opacity(0.84))
                .padding(4)
        } else {
            let style: model.HomeDisplayStyle = switch option.fallbackStyle {
            case 1: .MASCOT_DROP
            case 2: .BOTTLE
            case 3: .LOTUS
            default: .SILHOUETTE
            }
            TiltLiquidVesselView(
                progress: 0.35,
                style: style,
                silhouette: profile.silhouetteVariant,
                characterId: option.id,
                segments: [],
                accentColor: appState.accentColor
            )
            .padding(6)
        }
    }

    private func selectCharacter(_ option: NeerCharacterOption) {
        if option.assetPrefix != nil {
            appState.updateProfile {
                $0.updating(homeDisplayStyle: .SILHOUETTE, selectedCharacterId: option.id)
            }
        } else {
            let style: model.HomeDisplayStyle = switch option.fallbackStyle {
            case 1: .MASCOT_DROP
            case 2: .BOTTLE
            case 3: .LOTUS
            default: .SILHOUETTE
            }
            appState.updateProfile {
                $0.updating(homeDisplayStyle: style, selectedCharacterId: option.id)
            }
        }
    }
}
