import UIKit
import SwiftUI
import UserNotifications
import UserNotificationsUI

/// Ultra-lightweight (<6 MB RAM) Expanded Long-Hold Notification Extension.
/// Zero Kotlin/Native runtime dependency so iOS SpringBoard NEVER JetSams it blank!
/// Displays either an original comic NeerMoji sticker OR the user's selected character
/// filled live to their up-to-the-second hydration level, plus a crisp progress readout & bar.
@objc(NeerMinderNotificationViewController)
final class NotificationViewController: UIViewController, UNNotificationContentExtension {

    private static let appGroupSuite = "group.llc.vibin.neerminder"
    private static let liveSummaryKey = "neerminder_notif_summary_v1"
    private static let stickersAllowedKey = "neerminder_stickers_in_notifications"

    private static let stickerNames: [String] = [
        "neermoji_01_chug",
        "neermoji_02_think",
        "neermoji_03_desert",
        "neermoji_04_gym",
        "neermoji_05_coffee",
        "neermoji_06_victory",
        "neermoji_08_sparkle",
        "neermoji_10_sahur",
        "neermoji_11_fit_hydrate",
        "neermoji_12_fit_victory"
    ]

    private static let characterAssetPrefixes: [String: String] = [
        "classic_casual": "char_classic_casual",
        "classic_woman": "char_classic_woman",
        "fit_girl": "char_fit_girl",
        "active_man": "char_active_man",
        "flex_man": "char_flex_man",
        "active_pose": "char_active_pose",
        "cute_puppy": "char_cute_puppy",
        "summer_surfer": "char_summer_surfer",
        "winter_hoodie": "char_winter_hoodie",
        "robot_retro": "char_robot_retro",
        "robot_cyber": "char_robot_cyber",
        "meme_sahur": "char_meme_sahur"
    ]

    private struct LiveSummaryPayload: Decodable {
        let progressRatio: Double
        let progressPercent: Int
        let totalFormatted: String
        let remainingFormatted: String
        let goalMet: Bool
        let characterId: String
        let accentHex: Int64
    }

    private var hostingController: UIHostingController<ExpandedReminderCardView>?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        preferredContentSize = CGSize(width: 0, height: 244)
    }

    func didReceive(_ notification: UNNotification) {
        let userInfo = notification.request.content.userInfo
        let defaults = UserDefaults(suiteName: Self.appGroupSuite)

        // 1. Prefer live App Group summary so progress stays accurate even hours after scheduling
        let live: LiveSummaryPayload? = {
            guard let data = defaults?.data(forKey: Self.liveSummaryKey) else { return nil }
            return try? JSONDecoder().decode(LiveSummaryPayload.self, from: data)
        }()

        let progressRatio = min(1.0, max(0.0, live?.progressRatio ?? (userInfo["progressRatio"] as? Double) ?? 0.0))
        let progressPercent = live?.progressPercent ?? (userInfo["progressPercent"] as? Int) ?? Int((progressRatio * 100.0).rounded())
        let totalText = live?.totalFormatted ?? (userInfo["totalFormatted"] as? String) ?? "0 oz"
        let remainingText = live?.remainingFormatted ?? (userInfo["remainingFormatted"] as? String) ?? "64 oz"
        let goalMet = live?.goalMet ?? (userInfo["goalMet"] as? Bool) ?? (progressRatio >= 1.0)
        let characterId = live?.characterId ?? (userInfo["characterId"] as? String) ?? "classic_casual"
        let accentHex = live?.accentHex ?? (userInfo["accentHex"] as? Int64) ?? 0xFF147DF0
        let accentColor = Self.color(argbHex: accentHex)

        // 2. Honor user's "Stickers in Notifications" preference
        let stickersAllowed: Bool = {
            guard let d = defaults, d.object(forKey: Self.stickersAllowedKey) != nil else { return true }
            return d.bool(forKey: Self.stickersAllowedKey)
        }()

        let showCharacter: Bool
        if !stickersAllowed {
            showCharacter = true
        } else if let flag = userInfo["showLiveCharacter"] as? Bool {
            showCharacter = flag
        } else {
            showCharacter = Int.random(in: 0..<3) == 0
        }

        // 3. Load memory-safe downsampled artwork from extension bundle
        let bundle = Bundle(for: Self.self)
        let pickedStickerName: String = {
            if let requested = userInfo["stickerAssetName"] as? String,
               Self.stickerNames.contains(requested) {
                return requested
            }
            return Self.stickerNames.randomElement() ?? "neermoji_01_chug"
        }()

        let stickerImage: UIImage? = showCharacter
            ? nil
            : Self.loadDownsampledImage(named: pickedStickerName, in: bundle, maxDimension: 320)

        let charPrefix = Self.characterAssetPrefixes[characterId] ?? "char_classic_casual"
        let maskImage: UIImage? = showCharacter
            ? Self.loadDownsampledImage(named: "\(charPrefix)_mask", in: bundle, maxDimension: 320)
            : nil
        let lineartImage: UIImage? = showCharacter
            ? Self.loadDownsampledImage(named: "\(charPrefix)_lineart", in: bundle, maxDimension: 320)
            : nil

        let card = ExpandedReminderCardView(
            stickerImage: stickerImage,
            characterMaskImage: maskImage,
            characterLineartImage: lineartImage,
            showLiveCharacter: showCharacter || stickerImage == nil,
            progressRatio: progressRatio,
            progressPercent: progressPercent,
            totalText: totalText,
            remainingText: remainingText,
            goalMet: goalMet,
            accentColor: accentColor
        )

        hostingController?.willMove(toParent: nil)
        hostingController?.view.removeFromSuperview()
        hostingController?.removeFromParent()

        let host = UIHostingController(rootView: card)
        host.view.backgroundColor = .clear
        addChild(host)
        view.addSubview(host.view)
        host.view.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            host.view.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            host.view.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            host.view.topAnchor.constraint(equalTo: view.topAnchor),
            host.view.bottomAnchor.constraint(equalTo: view.bottomAnchor)
        ])
        host.didMove(toParent: self)
        self.hostingController = host

        preferredContentSize = CGSize(width: 0, height: 244)
    }

    private static func loadDownsampledImage(named name: String, in bundle: Bundle, maxDimension: CGFloat) -> UIImage? {
        guard let raw = UIImage(named: name, in: bundle, compatibleWith: nil) else { return nil }
        let size = raw.size
        guard size.width > 0, size.height > 0 else { return raw }
        let maxSide = max(size.width, size.height)
        guard maxSide > maxDimension else { return raw }
        let scale = maxDimension / maxSide
        let targetSize = CGSize(width: floor(size.width * scale), height: floor(size.height * scale))
        return raw.preparingThumbnail(of: targetSize) ?? raw
    }

    private static func color(argbHex: Int64) -> Color {
        let u = UInt64(bitPattern: argbHex)
        let r = Double((u >> 16) & 0xFF) / 255.0
        let g = Double((u >> 8) & 0xFF) / 255.0
        let b = Double(u & 0xFF) / 255.0
        return Color(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
    }
}

private struct ExpandedReminderCardView: View {
    let stickerImage: UIImage?
    let characterMaskImage: UIImage?
    let characterLineartImage: UIImage?
    let showLiveCharacter: Bool
    let progressRatio: Double
    let progressPercent: Int
    let totalText: String
    let remainingText: String
    let goalMet: Bool
    let accentColor: Color

    var body: some View {
        VStack(spacing: 14) {
            Spacer(minLength: 4)

            if !showLiveCharacter, let stickerImage {
                Image(uiImage: stickerImage)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 158, height: 158)
                    .shadow(color: .black.opacity(0.20), radius: 8, y: 4)
            } else if let maskImage = characterMaskImage, let lineartImage = characterLineartImage {
                LightweightCharacterFillView(
                    maskImage: maskImage,
                    lineartImage: lineartImage,
                    progress: progressRatio,
                    accentColor: accentColor
                )
                .frame(width: 112, height: 158)
            } else {
                LightweightDropletFillView(progress: progressRatio, accentColor: accentColor)
                    .frame(width: 112, height: 148)
            }

            VStack(spacing: 8) {
                HStack(alignment: .firstTextBaseline) {
                    Text("\(totalText) • \(progressPercent)%")
                        .font(.headline.weight(.bold).monospacedDigit())
                        .foregroundStyle(.primary)
                    Spacer()
                    Text(goalMet ? "Goal Reached!" : "Remaining: \(remainingText)")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(goalMet ? .green : .secondary)
                }

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(Color.primary.opacity(0.14))
                        Capsule()
                            .fill(accentColor.gradient)
                            .frame(width: max(8, geo.size.width * min(1.0, max(0.0, progressRatio))))
                    }
                }
                .frame(height: 10)
            }
            .padding(.horizontal, 18)
            .padding(.bottom, 12)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct LightweightCharacterFillView: View {
    let maskImage: UIImage
    let lineartImage: UIImage
    let progress: Double
    let accentColor: Color

    var body: some View {
        GeometryReader { geo in
            let clamped = min(1.0, max(0.0, progress))
            ZStack {
                Color.primary.opacity(0.07)
                    .mask(
                        Image(uiImage: maskImage)
                            .resizable()
                            .scaledToFit()
                    )

                VStack(spacing: 0) {
                    Spacer(minLength: 0)
                    LinearGradient(
                        colors: [accentColor.opacity(0.86), accentColor],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                    .frame(height: geo.size.height * clamped)
                }
                .mask(
                    Image(uiImage: maskImage)
                        .resizable()
                        .scaledToFit()
                )

                Image(uiImage: lineartImage)
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .foregroundStyle(.primary.opacity(0.82))
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
    }
}

private struct LightweightDropletFillView: View {
    let progress: Double
    let accentColor: Color

    var body: some View {
        GeometryReader { geo in
            let clamped = min(1.0, max(0.0, progress))
            ZStack {
                NotifDropShape()
                    .fill(Color.primary.opacity(0.08))
                VStack(spacing: 0) {
                    Spacer(minLength: 0)
                    Rectangle()
                        .fill(accentColor.gradient)
                        .frame(height: geo.size.height * clamped)
                }
                .clipShape(NotifDropShape())
                NotifDropShape()
                    .stroke(accentColor.opacity(0.85), lineWidth: 3)
            }
        }
    }
}

private struct NotifDropShape: Shape {
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let cx = rect.midX
        let top = rect.minY + rect.height * 0.06
        let bot = rect.maxY - rect.height * 0.06
        let halfW = rect.width * 0.42
        let midY = rect.minY + rect.height * 0.62
        p.move(to: CGPoint(x: cx, y: top))
        p.addCurve(
            to: CGPoint(x: cx + halfW, y: midY),
            control1: CGPoint(x: cx + halfW * 0.35, y: rect.minY + rect.height * 0.28),
            control2: CGPoint(x: cx + halfW, y: rect.minY + rect.height * 0.44)
        )
        p.addCurve(
            to: CGPoint(x: cx, y: bot),
            control1: CGPoint(x: cx + halfW, y: rect.minY + rect.height * 0.84),
            control2: CGPoint(x: cx + halfW * 0.55, y: bot)
        )
        p.addCurve(
            to: CGPoint(x: cx - halfW, y: midY),
            control1: CGPoint(x: cx - halfW * 0.55, y: bot),
            control2: CGPoint(x: cx - halfW, y: rect.minY + rect.height * 0.84)
        )
        p.addCurve(
            to: CGPoint(x: cx, y: top),
            control1: CGPoint(x: cx - halfW, y: rect.minY + rect.height * 0.44),
            control2: CGPoint(x: cx - halfW * 0.35, y: rect.minY + rect.height * 0.28)
        )
        p.closeSubpath()
        return p
    }
}
