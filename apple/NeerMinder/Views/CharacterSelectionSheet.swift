import SwiftUI
import NeerMinderShared

/// Visual Character Selection modal:
/// Live water-filled hero preview at top, quick-jump horizontal category tabs
/// (`Classic`, `Active`, `Pets`, `Summer`, `Winter`, `Robots`, `Memes`, `Vessels`),
/// and a unified vertically scrollable grid across ALL categories!
struct CharacterSelectionSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    @State private var activeCategory: String = "Classic"

    private var profile: model.UserProfile { appState.snapshot.profile }

    private var currentCharacterId: String {
        switch profile.homeDisplayStyle {
        case .MASCOT_DROP: return "vessel_drop"
        case .BOTTLE: return "vessel_bottle"
        case .LOTUS: return "vessel_lotus"
        default: return profile.selectedCharacterId
        }
    }

    private let columns = [
        GridItem(.flexible(), spacing: 14),
        GridItem(.flexible(), spacing: 14),
        GridItem(.flexible(), spacing: 14)
    ]

    var body: some View {
        ScrollViewReader { verticalProxy in
            VStack(spacing: 12) {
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
                    .frame(width: 142, height: 206)
                    .animation(.spring(response: 0.40, dampingFraction: 0.78), value: currentCharacterId)

                    Text(NeerAssetCatalog.character(for: currentCharacterId).name)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                }

                // Quick-Jump Horizontal Category Bar
                ScrollViewReader { tabProxy in
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(NeerAssetCatalog.categories, id: \.self) { cat in
                                let active = activeCategory == cat
                                Button {
                                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                                    activeCategory = cat
                                    withAnimation(.spring(response: 0.36, dampingFraction: 0.85)) {
                                        verticalProxy.scrollTo(sectionAnchorId(for: cat), anchor: .top)
                                    }
                                } label: {
                                    Text(cat)
                                        .font(.subheadline.weight(active ? .bold : .medium))
                                        .foregroundStyle(active ? .white : .secondary)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 7)
                                        .background(
                                            active ? AnyShapeStyle(appState.accentColor) : AnyShapeStyle(Color(.secondarySystemGroupedBackground)),
                                            in: Capsule()
                                        )
                                }
                                .buttonStyle(.plain)
                                .id(tabAnchorId(for: cat))
                            }
                        }
                        .padding(.horizontal, 18)
                    }
                    .onChange(of: activeCategory) { _, newCat in
                        withAnimation(.easeInOut(duration: 0.22)) {
                            tabProxy.scrollTo(tabAnchorId(for: newCat), anchor: .center)
                        }
                    }
                }

                // Unified Vertically Scrollable List of ALL Categories
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 22) {
                        ForEach(NeerAssetCatalog.categories, id: \.self) { category in
                            let categoryChars = NeerAssetCatalog.characters.filter { $0.category == category }
                            if !categoryChars.isEmpty {
                                VStack(alignment: .leading, spacing: 10) {
                                    Text(category)
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.secondary)
                                        .padding(.horizontal, 4)

                                    LazyVGrid(columns: columns, spacing: 14) {
                                        ForEach(categoryChars) { option in
                                            characterCard(option)
                                        }
                                    }
                                }
                                .id(sectionAnchorId(for: category))
                                .onScrollVisibilityChange(threshold: 0.35) { isVisible in
                                    if isVisible {
                                        activeCategory = category
                                    }
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.top, 4)
                    .padding(.bottom, 32)
                }
            }
            .background(Color.neerCanvasBackground)
            .onAppear {
                let currentCat = NeerAssetCatalog.character(for: currentCharacterId).category
                activeCategory = currentCat
                if currentCat != NeerAssetCatalog.categories.first {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.08) {
                        withAnimation(.easeOut(duration: 0.25)) {
                            verticalProxy.scrollTo(sectionAnchorId(for: currentCat), anchor: .top)
                        }
                    }
                }
            }
        }
    }

    private func sectionAnchorId(for category: String) -> String { "section_\(category)" }
    private func tabAnchorId(for category: String) -> String { "tab_\(category)" }

    private func characterCard(_ option: NeerCharacterOption) -> some View {
        let isSelected = currentCharacterId == option.id
        return Button {
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            activeCategory = option.category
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
