import SwiftUI
import NeerMinderShared

/// Clean Tip Jar screen with 2×3 tip grid + AFOSS forever-free promise
/// and an interactive animated Pie Chart showing exactly where every tip goes (60% AI, 25% Biz, 15% Platform).
struct TipJarView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.openURL) private var openURL
    @State private var manager = TipJarManager.shared
    @State private var selectedSliceId: String? = "ai_tokens"
    @State private var chartReveal: CGFloat = 0.0

    private let columns = [
        GridItem(.flexible(), spacing: 18),
        GridItem(.flexible(), spacing: 18)
    ]

    private var tiers: [model.TipTier] { model.TipJarCatalog.shared.tiers }
    private var slices: [model.TipAllocationSlice] { model.TipJarCatalog.shared.allocationSlices }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                // Header & AFOSS Forever-Free Promise
                VStack(alignment: .leading, spacing: 10) {
                    Text("Support our AFOSS project!")
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.primary)

                    Text(model.TipJarCatalog.shared.AFOSS_PROMISE)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)

                    HStack(spacing: 8) {
                        Text("You have tipped a total of \(manager.formattedTotalTipped)")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.primary)

                        if manager.isMonthlySupporterActive {
                            Text("Monthly Supporter")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(appState.accentColor, in: Capsule())
                        }
                    }
                    .padding(.top, 2)
                }

                // 2×3 Tip Grid with Original Dual-Tone Vector Faces & Hearts
                LazyVGrid(columns: columns, spacing: 26) {
                    ForEach(tiers, id: \.productId) { tier in
                        tipTierCell(tier)
                    }
                }
                .padding(.vertical, 6)

                // Interactive "Where Your Tip Goes" Pie Chart Card
                fundAllocationCard

                // Standard App Store Auto-Renewal Disclosure + Restore + Privacy/Terms
                VStack(spacing: 14) {
                    Text("Payments will be charged to your Apple Account at confirmation of purchase. The optional Tip Jar Subscription automatically renews unless auto-renew is turned off at least 24 hours before the end of the current period. Your account will be charged for renewal within 24 hours prior to the end of the current period. Subscriptions may be managed and auto-renewal turned off in your Apple Account Settings after purchase. NeerMinder remains 100% free and ad-free whether or not you tip.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)

                    Button {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        Task { await manager.restorePurchases() }
                    } label: {
                        Text("Restore Purchases")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(appState.accentColor)
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 4)

                    HStack(spacing: 16) {
                        Button {
                            if let url = URL(string: "https://neerminder.vibin.llc/privacy") {
                                openURL(url)
                            }
                        } label: {
                            Text("Privacy Policy")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(appState.accentColor, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)

                        Button {
                            if let url = URL(string: "https://neerminder.vibin.llc/terms") {
                                openURL(url)
                            }
                        } label: {
                            Text("Terms of Use")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(appState.accentColor, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.top, 2)
                }
                .padding(.top, 4)
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 32)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Tip Jar")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            await manager.loadProducts()
            withAnimation(.spring(response: 0.9, dampingFraction: 0.82)) {
                chartReveal = 1.0
            }
        }
        .alert(
            manager.statusAlertTitle ?? "Tip Jar",
            isPresented: Binding(
                get: { manager.statusAlertTitle != nil },
                set: { if !$0 { manager.statusAlertTitle = nil; manager.statusAlertMessage = nil } }
            )
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(manager.statusAlertMessage ?? "")
        }
    }

    private func tipTierCell(_ tier: model.TipTier) -> some View {
        let isBuying = manager.purchasingProductId == tier.productId
        return VStack(spacing: 10) {
            TipJarArtworkIcon(iconKey: tier.iconKey, accent: appState.accentColor)
                .frame(width: 72, height: 72)

            Button {
                HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                Task { await manager.purchase(tier: tier) }
            } label: {
                ZStack {
                    if isBuying {
                        ProgressView()
                            .tint(.white)
                            .scaleEffect(0.85)
                    } else {
                        Text(manager.displayPrice(for: tier))
                            .font(.subheadline.weight(.bold).monospacedDigit())
                            .foregroundStyle(.white)
                    }
                }
                .frame(width: 122, height: 34)
                .background(appState.accentColor, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
            }
            .buttonStyle(.plain)
            .disabled(manager.purchasingProductId != nil)

            Text(tier.title)
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.primary)
                .multilineTextAlignment(.center)
                .lineLimit(2)
        }
        .frame(maxWidth: .infinity)
    }

    private var fundAllocationCard: some View {
        let activeSlice = slices.first { $0.id == selectedSliceId } ?? slices[0]

        return VStack(alignment: .leading, spacing: 16) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Where Your Tip Goes")
                        .font(.headline.weight(.bold))
                    Text("100% transparent AFOSS breakdown")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Text("AFOSS")
                    .font(.caption2.weight(.heavy))
                    .foregroundStyle(appState.accentColor)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 4)
                    .background(appState.accentColor.opacity(0.14), in: Capsule())
            }

            // Responsive Vertical Layout: Centered Animated Donut Chart + Full-Width Breakdown Rows (Zero Truncation!)
            ZStack {
                ForEach(Array(slices.enumerated()), id: \.element.id) { idx, slice in
                    let startFrac = slices.prefix(idx).reduce(0.0) { $0 + Double($1.percent) / 100.0 }
                    let sliceFrac = Double(slice.percent) / 100.0
                    let isSelected = slice.id == activeSlice.id
                    let color = Color(argbHex: slice.colorHex)

                    Circle()
                        .trim(
                            from: startFrac * chartReveal,
                            to: max(startFrac * chartReveal, (startFrac + sliceFrac) * chartReveal - 0.008)
                        )
                        .stroke(
                            color,
                            style: StrokeStyle(lineWidth: isSelected ? 24 : 18, lineCap: .butt)
                        )
                        .rotationEffect(.degrees(-90))
                        .animation(.spring(response: 0.35, dampingFraction: 0.8), value: selectedSliceId)
                        .onTapGesture {
                            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                            selectedSliceId = slice.id
                        }
                }

                VStack(spacing: 2) {
                    Text("\(activeSlice.percent)%")
                        .font(.title2.weight(.heavy).monospacedDigit())
                        .foregroundStyle(Color(argbHex: activeSlice.colorHex))
                        .contentTransition(.numericText())
                    Text(activeSlice.id == "ai_tokens" ? "AI Tokens" : (activeSlice.id == "business" ? "Business" : "Store Fees"))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                }
            }
            .frame(width: 146, height: 146)
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity)

            // Full-Width Interactive Legend Rows
            VStack(alignment: .leading, spacing: 8) {
                ForEach(slices, id: \.id) { slice in
                    let isSelected = slice.id == activeSlice.id
                    let color = Color(argbHex: slice.colorHex)
                    Button {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        selectedSliceId = slice.id
                    } label: {
                        HStack(alignment: .top, spacing: 10) {
                            Circle()
                                .fill(color)
                                .frame(width: 11, height: 11)
                                .padding(.top, 4)

                            VStack(alignment: .leading, spacing: 2) {
                                HStack(alignment: .firstTextBaseline, spacing: 6) {
                                    Text(slice.title)
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.primary)
                                        .fixedSize(horizontal: false, vertical: true)
                                    Spacer(minLength: 4)
                                    Text("\(slice.percent)%")
                                        .font(.subheadline.weight(.heavy).monospacedDigit())
                                        .foregroundStyle(color)
                                }
                                Text(slice.subtitle)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        }
                        .padding(.vertical, 8)
                        .padding(.horizontal, 10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            isSelected ? color.opacity(0.11) : Color.primary.opacity(0.03),
                            in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }

            Divider()

            // AI Provider Badges (Gemini, Claude, OpenAI)
            VStack(alignment: .leading, spacing: 8) {
                Text("60% powers our AI coding & creative agents")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.secondary)

                HStack(spacing: 8) {
                    AIProviderBadge(provider: .gemini)
                    AIProviderBadge(provider: .claude)
                    AIProviderBadge(provider: .openai)
                }
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(appState.accentColor.opacity(0.14), lineWidth: 1)
        )
    }
}

// MARK: - Official SVG Brand Badges for Gemini, Claude & OpenAI

private enum AIProviderKind {
    case gemini, claude, openai
}

private struct AIProviderBadge: View {
    let provider: AIProviderKind

    var body: some View {
        HStack(spacing: 6) {
            logoImage
                .frame(width: 16, height: 16)
            Text(label)
                .font(.caption.weight(.bold))
                .foregroundStyle(.primary)
                .lineLimit(1)
                .minimumScaleFactor(0.85)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 7)
        .frame(maxWidth: .infinity)
        .background(tintColor.opacity(0.12), in: Capsule())
        .overlay(Capsule().stroke(tintColor.opacity(0.26), lineWidth: 1))
    }

    private var label: String {
        switch provider {
        case .gemini: "Gemini"
        case .claude: "Claude"
        case .openai: "OpenAI"
        }
    }

    private var tintColor: Color {
        switch provider {
        case .gemini: Color(red: 0.26, green: 0.52, blue: 0.96)
        case .claude: Color(red: 0.85, green: 0.47, blue: 0.34)
        case .openai: Color(red: 0.06, green: 0.64, blue: 0.50)
        }
    }

    @ViewBuilder
    private var logoImage: some View {
        switch provider {
        case .gemini:
            Image("logo_gemini")
                .resizable()
                .scaledToFit()
        case .claude:
            Image("logo_claude")
                .resizable()
                .scaledToFit()
        case .openai:
            Image("logo_openai")
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
                .foregroundStyle(.primary)
        }
    }
}

// MARK: - 100% Original Dual-Tone Vector Tip Jar Icons

private struct TipJarArtworkIcon: View {
    let iconKey: String
    let accent: Color

    var body: some View {
        Canvas { ctx, size in
            let w = size.width
            let h = size.height
            let strokeColor = accent.opacity(0.82)
            let softFill = accent.opacity(0.16)
            let midFill = accent.opacity(0.45)

            if iconKey == "hearts" {
                // Overlapping twin hearts (Tip Jar Subscription)
                let backHeart = heartPath(in: CGRect(x: w * 0.08, y: h * 0.14, width: w * 0.58, height: h * 0.54))
                ctx.fill(backHeart, with: .color(midFill))
                ctx.stroke(backHeart, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.2, lineJoin: .round))

                let frontHeart = heartPath(in: CGRect(x: w * 0.34, y: h * 0.32, width: w * 0.54, height: h * 0.50))
                ctx.fill(frontHeart, with: .color(softFill))
                ctx.stroke(frontHeart, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.2, lineJoin: .round))
                return
            }

            // Circular face base
            let circleRect = CGRect(x: w * 0.10, y: h * 0.10, width: w * 0.80, height: h * 0.80)
            let face = Path(ellipseIn: circleRect)
            ctx.fill(face, with: .color(softFill))
            ctx.stroke(face, with: .color(strokeColor), lineWidth: 2.2)

            switch iconKey {
            case "cool":
                // Sunglasses + confident smirk
                let leftLens = Path(roundedRect: CGRect(x: w * 0.19, y: h * 0.35, width: w * 0.26, height: h * 0.16), cornerRadius: 5)
                let rightLens = Path(roundedRect: CGRect(x: w * 0.55, y: h * 0.35, width: w * 0.26, height: h * 0.16), cornerRadius: 5)
                ctx.fill(leftLens, with: .color(midFill))
                ctx.fill(rightLens, with: .color(midFill))
                ctx.stroke(leftLens, with: .color(strokeColor), lineWidth: 2.0)
                ctx.stroke(rightLens, with: .color(strokeColor), lineWidth: 2.0)
                var bridge = Path()
                bridge.move(to: CGPoint(x: w * 0.45, y: h * 0.40))
                bridge.addLine(to: CGPoint(x: w * 0.55, y: h * 0.40))
                ctx.stroke(bridge, with: .color(strokeColor), lineWidth: 2.0)

                var smirk = Path()
                smirk.move(to: CGPoint(x: w * 0.36, y: h * 0.67))
                smirk.addQuadCurve(to: CGPoint(x: w * 0.67, y: h * 0.60), control: CGPoint(x: w * 0.54, y: h * 0.72))
                ctx.stroke(smirk, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.2, lineCap: .round))

            case "smile":
                // Wide friendly eyes + warm smile
                for ex in [w * 0.36, w * 0.64] {
                    let outer = Path(ellipseIn: CGRect(x: ex - 6.5, y: h * 0.35, width: 13, height: 13))
                    let pupil = Path(ellipseIn: CGRect(x: ex - 2.3, y: h * 0.35 + 4.2, width: 4.6, height: 4.6))
                    ctx.stroke(outer, with: .color(strokeColor), lineWidth: 2.0)
                    ctx.fill(pupil, with: .color(strokeColor))
                }
                var smile = Path()
                smile.move(to: CGPoint(x: w * 0.30, y: h * 0.61))
                smile.addQuadCurve(to: CGPoint(x: w * 0.70, y: h * 0.61), control: CGPoint(x: w * 0.50, y: h * 0.78))
                ctx.stroke(smile, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.2, lineCap: .round))

            case "grin":
                // Happy arched eyes + big open smile
                for ex in [w * 0.35, w * 0.65] {
                    var eye = Path()
                    eye.move(to: CGPoint(x: ex - 7, y: h * 0.44))
                    eye.addQuadCurve(to: CGPoint(x: ex + 7, y: h * 0.44), control: CGPoint(x: ex, y: h * 0.33))
                    ctx.stroke(eye, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.2, lineCap: .round))
                }
                var mouth = Path()
                mouth.move(to: CGPoint(x: w * 0.30, y: h * 0.57))
                mouth.addLine(to: CGPoint(x: w * 0.70, y: h * 0.57))
                mouth.addQuadCurve(to: CGPoint(x: w * 0.30, y: h * 0.57), control: CGPoint(x: w * 0.50, y: h * 0.82))
                mouth.closeSubpath()
                ctx.fill(mouth, with: .color(midFill))
                ctx.stroke(mouth, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.0, lineJoin: .round))

            case "heart_eyes":
                // Twin heart eyes + joyful smile
                let lHeart = heartPath(in: CGRect(x: w * 0.25, y: h * 0.34, width: w * 0.20, height: h * 0.18))
                let rHeart = heartPath(in: CGRect(x: w * 0.55, y: h * 0.34, width: w * 0.20, height: h * 0.18))
                ctx.fill(lHeart, with: .color(midFill))
                ctx.fill(rHeart, with: .color(midFill))
                ctx.stroke(lHeart, with: .color(strokeColor), lineWidth: 1.8)
                ctx.stroke(rHeart, with: .color(strokeColor), lineWidth: 1.8)

                var smile = Path()
                smile.move(to: CGPoint(x: w * 0.28, y: h * 0.60))
                smile.addQuadCurve(to: CGPoint(x: w * 0.72, y: h * 0.60), control: CGPoint(x: w * 0.50, y: h * 0.80))
                ctx.stroke(smile, with: .color(strokeColor), style: StrokeStyle(lineWidth: 2.2, lineCap: .round))

            default:
                // Amazed "whoa!" face (Enormous Tip)
                for ex in [w * 0.36, w * 0.64] {
                    let outer = Path(ellipseIn: CGRect(x: ex - 6.5, y: h * 0.34, width: 13, height: 13))
                    let pupil = Path(ellipseIn: CGRect(x: ex - 2.3, y: h * 0.34 + 4.2, width: 4.6, height: 4.6))
                    ctx.stroke(outer, with: .color(strokeColor), lineWidth: 2.0)
                    ctx.fill(pupil, with: .color(strokeColor))
                }
                let wowMouth = Path(roundedRect: CGRect(x: w * 0.39, y: h * 0.58, width: w * 0.22, height: h * 0.16), cornerRadius: 8)
                ctx.fill(wowMouth, with: .color(midFill))
                ctx.stroke(wowMouth, with: .color(strokeColor), lineWidth: 2.0)
            }
        }
    }

    private func heartPath(in rect: CGRect) -> Path {
        var p = Path()
        let w = rect.width
        let h = rect.height
        let x = rect.minX
        let y = rect.minY
        p.move(to: CGPoint(x: x + w * 0.5, y: y + h))
        p.addCurve(
            to: CGPoint(x: x, y: y + h * 0.32),
            control1: CGPoint(x: x + w * 0.14, y: y + h * 0.72),
            control2: CGPoint(x: x, y: y + h * 0.52)
        )
        p.addCurve(
            to: CGPoint(x: x + w * 0.5, y: y + h * 0.24),
            control1: CGPoint(x: x, y: y),
            control2: CGPoint(x: x + w * 0.42, y: y)
        )
        p.addCurve(
            to: CGPoint(x: x + w, y: y + h * 0.32),
            control1: CGPoint(x: x + w * 0.58, y: y),
            control2: CGPoint(x: x + w, y: y)
        )
        p.addCurve(
            to: CGPoint(x: x + w * 0.5, y: y + h),
            control1: CGPoint(x: x + w, y: y + h * 0.52),
            control2: CGPoint(x: x + w * 0.86, y: y + h * 0.72)
        )
        p.closeSubpath()
        return p
    }
}
