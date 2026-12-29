import SwiftUI
#if canImport(UIKit)
import UIKit
#endif
import NeerMinderShared

// MARK: - Dual-Tone Soulful Icon Badge (Used Across Settings, Drinks & Quick Cups)

public struct DualToneIconBadge: View {
    public let systemName: String
    public let primaryColor: Color
    public var secondaryColor: Color?
    public var size: CGFloat = 30
    public var iconSize: CGFloat = 15

    public init(
        systemName: String,
        primaryColor: Color,
        secondaryColor: Color? = nil,
        size: CGFloat = 30,
        iconSize: CGFloat = 15
    ) {
        self.systemName = systemName
        self.primaryColor = primaryColor
        self.secondaryColor = secondaryColor
        self.size = size
        self.iconSize = iconSize
    }

    public var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.28, style: .continuous)
                .fill(primaryColor.opacity(0.14))
                .frame(width: size, height: size)

            if let secondaryColor {
                Image(systemName: systemName)
                    .font(.system(size: iconSize, weight: .semibold))
                    .symbolRenderingMode(.palette)
                    .foregroundStyle(primaryColor, secondaryColor)
            } else {
                Image(systemName: systemName)
                    .font(.system(size: iconSize, weight: .semibold))
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(primaryColor)
            }
        }
    }
}

// MARK: - 100% Original NeerMinder Character & Vessel Artwork (Proper Proportions + Personality)

/// Well-proportioned original minimalist human character silhouette.
/// Designed on a normalized 160x360 canvas (aspect ratio ~0.44) and fitted cleanly inside any rect.
public struct OriginalSilhouetteShape: Shape {
    private let variantRaw: Int32

    public init(variant: model.SilhouetteVariant = .CLASSIC) {
        self.variantRaw = variant.rawValue
    }

    public func path(in rect: CGRect) -> Path {
        // Fit a natural 160 x 360 figure box centered inside `rect` so it NEVER looks wide or stretched!
        let targetAspect: CGFloat = 160.0 / 360.0
        let boxH = min(rect.height, rect.width / targetAspect)
        let boxW = boxH * targetAspect
        let ox = rect.midX - boxW * 0.5
        let oy = rect.midY - boxH * 0.5

        func pt(_ nx: CGFloat, _ ny: CGFloat) -> CGPoint {
            CGPoint(x: ox + nx * boxW, y: oy + ny * boxH)
        }

        // Subtle proportion variations: 0=CLASSIC, 1=ATHLETIC, 2=RELAXED, 3=CURVY
        let shoulderW: CGFloat = switch variantRaw {
        case 1: 0.255
        case 3: 0.205
        case 2: 0.240
        default: 0.225
        }
        let waistW: CGFloat = switch variantRaw {
        case 1: 0.165
        case 3: 0.135
        case 2: 0.185
        default: 0.162
        }
        let hipW: CGFloat = switch variantRaw {
        case 3: 0.225
        case 1: 0.185
        case 2: 0.205
        default: 0.190
        }

        var path = Path()

        // Smooth single continuous silhouette (head -> neck -> natural shoulders -> slender arms -> torso -> legs -> shoes)
        path.move(to: pt(0.50, 0.032))

        // Right side of head & jawline -> right neck
        path.addCurve(to: pt(0.612, 0.102), control1: pt(0.578, 0.032), control2: pt(0.618, 0.062))
        path.addCurve(to: pt(0.556, 0.170), control1: pt(0.608, 0.142), control2: pt(0.584, 0.164))
        path.addLine(to: pt(0.562, 0.198))

        // Right shoulder & slim natural relaxed arm down to hand
        let rShoulder = 0.50 + shoulderW
        let rArmOuter = rShoulder + 0.088
        path.addCurve(to: pt(rShoulder, 0.222), control1: pt(0.60, 0.204), control2: pt(rShoulder - 0.025, 0.210))
        path.addCurve(to: pt(rArmOuter, 0.365), control1: pt(rShoulder + 0.062, 0.242), control2: pt(rArmOuter + 0.004, 0.305))
        path.addCurve(to: pt(rArmOuter - 0.022, 0.505), control1: pt(rArmOuter - 0.004, 0.425), control2: pt(rArmOuter - 0.010, 0.468))
        // Right rounded hand
        path.addCurve(to: pt(rArmOuter - 0.072, 0.495), control1: pt(rArmOuter - 0.038, 0.530), control2: pt(rArmOuter - 0.070, 0.522))
        // Inner right arm back up to underarm
        path.addCurve(to: pt(0.50 + waistW + 0.020, 0.335), control1: pt(rArmOuter - 0.076, 0.435), control2: pt(0.50 + waistW + 0.048, 0.378))

        // Right torso -> waist -> hip -> thigh -> calf -> right sneaker
        let rWaist = 0.50 + waistW
        let rHip = 0.50 + hipW
        path.addCurve(to: pt(rHip, 0.510), control1: pt(rWaist, 0.422), control2: pt(rHip + 0.004, 0.466))
        path.addCurve(to: pt(0.648, 0.725), control1: pt(rHip - 0.004, 0.585), control2: pt(0.665, 0.655))
        path.addCurve(to: pt(0.638, 0.915), control1: pt(0.636, 0.790), control2: pt(0.628, 0.865))
        // Right shoe
        path.addCurve(to: pt(0.700, 0.962), control1: pt(0.676, 0.928), control2: pt(0.710, 0.946))
        path.addCurve(to: pt(0.556, 0.962), control1: pt(0.680, 0.978), control2: pt(0.578, 0.978))
        path.addCurve(to: pt(0.552, 0.912), control1: pt(0.544, 0.948), control2: pt(0.548, 0.928))

        // Inner right leg up to stance gap -> inner left leg down
        path.addCurve(to: pt(0.522, 0.575), control1: pt(0.554, 0.795), control2: pt(0.540, 0.675))
        path.addQuadCurve(to: pt(0.478, 0.575), control: pt(0.50, 0.562))
        path.addCurve(to: pt(0.448, 0.912), control1: pt(0.460, 0.675), control2: pt(0.446, 0.795))

        // Left shoe
        path.addCurve(to: pt(0.444, 0.962), control1: pt(0.452, 0.928), control2: pt(0.456, 0.948))
        path.addCurve(to: pt(0.300, 0.962), control1: pt(0.422, 0.978), control2: pt(0.320, 0.978))
        path.addCurve(to: pt(0.362, 0.915), control1: pt(0.290, 0.946), control2: pt(0.324, 0.928))

        // Left outer calf -> thigh -> hip -> waist -> underarm
        let lHip = 0.50 - hipW
        let lWaist = 0.50 - waistW
        path.addCurve(to: pt(0.352, 0.725), control1: pt(0.372, 0.865), control2: pt(0.364, 0.790))
        path.addCurve(to: pt(lHip, 0.510), control1: pt(0.335, 0.655), control2: pt(lHip + 0.004, 0.585))
        path.addCurve(to: pt(0.50 - waistW - 0.020, 0.335), control1: pt(lHip - 0.004, 0.466), control2: pt(lWaist, 0.422))

        // Left inner arm -> left hand -> slim outer left arm -> left shoulder
        let lShoulder = 0.50 - shoulderW
        let lArmOuter = lShoulder - 0.088
        path.addCurve(to: pt(lArmOuter + 0.072, 0.495), control1: pt(0.50 - waistW - 0.048, 0.378), control2: pt(lArmOuter + 0.076, 0.435))
        path.addCurve(to: pt(lArmOuter + 0.022, 0.505), control1: pt(lArmOuter + 0.070, 0.522), control2: pt(lArmOuter + 0.038, 0.530))
        path.addCurve(to: pt(lArmOuter, 0.365), control1: pt(lArmOuter + 0.010, 0.468), control2: pt(lArmOuter + 0.004, 0.425))
        path.addCurve(to: pt(lShoulder, 0.222), control1: pt(lArmOuter - 0.004, 0.305), control2: pt(lShoulder - 0.062, 0.242))
        path.addCurve(to: pt(0.438, 0.198), control1: pt(lShoulder + 0.025, 0.210), control2: pt(0.40, 0.204))

        // Left neck -> left jaw & head back to crown
        path.addLine(to: pt(0.444, 0.170))
        path.addCurve(to: pt(0.388, 0.102), control1: pt(0.416, 0.164), control2: pt(0.392, 0.142))
        path.addCurve(to: pt(0.50, 0.032), control1: pt(0.382, 0.062), control2: pt(0.422, 0.032))
        path.closeSubpath()

        return path
    }
}

/// Subtle original illustrated detail overlay (stylized hair crest, crew-neck collar, sleeve hems, shorts hem & sneakers)
/// giving the NeerMinder character warm personality without cluttering the filling water.
public struct CharacterPersonalityOverlay: View {
    public let variant: model.SilhouetteVariant
    public let strokeColor: Color
    public let hairColor: Color

    public init(variant: model.SilhouetteVariant, strokeColor: Color, hairColor: Color) {
        self.variant = variant
        self.strokeColor = strokeColor
        self.hairColor = hairColor
    }

    public var body: some View {
        Canvas { ctx, size in
            let targetAspect: CGFloat = 160.0 / 360.0
            let boxH = min(size.height, size.width / targetAspect)
            let boxW = boxH * targetAspect
            let ox = (size.width - boxW) * 0.5
            let oy = (size.height - boxH) * 0.5

            func pt(_ nx: CGFloat, _ ny: CGFloat) -> CGPoint {
                CGPoint(x: ox + nx * boxW, y: oy + ny * boxH)
            }

            // Stylized modern hair silhouette with playful side-swept tuft
            var hair = Path()
            hair.move(to: pt(0.385, 0.100))
            hair.addCurve(to: pt(0.498, 0.022), control1: pt(0.374, 0.044), control2: pt(0.426, 0.018))
            hair.addCurve(to: pt(0.616, 0.100), control1: pt(0.576, 0.022), control2: pt(0.625, 0.050))
            hair.addCurve(to: pt(0.568, 0.076), control1: pt(0.602, 0.086), control2: pt(0.586, 0.072))
            hair.addQuadCurve(to: pt(0.486, 0.086), control: pt(0.530, 0.094))
            hair.addQuadCurve(to: pt(0.425, 0.074), control: pt(0.456, 0.082))
            hair.addQuadCurve(to: pt(0.385, 0.100), control: pt(0.400, 0.084))
            hair.closeSubpath()
            ctx.fill(hair, with: .color(hairColor))

            let detailStroke = StrokeStyle(lineWidth: 1.4, lineCap: .round, lineJoin: .round)

            // Crew-neck t-shirt collar
            var collar = Path()
            collar.move(to: pt(0.438, 0.204))
            collar.addQuadCurve(to: pt(0.562, 0.204), control: pt(0.50, 0.236))
            ctx.stroke(collar, with: .color(strokeColor), style: detailStroke)

            // Relaxed shirt hem
            var shirtHem = Path()
            shirtHem.move(to: pt(0.334, 0.452))
            shirtHem.addQuadCurve(to: pt(0.666, 0.452), control: pt(0.50, 0.470))
            ctx.stroke(shirtHem, with: .color(strokeColor.opacity(0.62)), style: detailStroke)

            // Left & right sleeve cuffs
            var leftSleeve = Path()
            leftSleeve.move(to: pt(0.195, 0.342))
            leftSleeve.addQuadCurve(to: pt(0.305, 0.345), control: pt(0.250, 0.358))
            ctx.stroke(leftSleeve, with: .color(strokeColor.opacity(0.60)), style: detailStroke)

            var rightSleeve = Path()
            rightSleeve.move(to: pt(0.695, 0.345))
            rightSleeve.addQuadCurve(to: pt(0.805, 0.342), control: pt(0.750, 0.358))
            ctx.stroke(rightSleeve, with: .color(strokeColor.opacity(0.60)), style: detailStroke)

            // Shorts leg hems
            var leftShort = Path()
            leftShort.move(to: pt(0.345, 0.648))
            leftShort.addQuadCurve(to: pt(0.468, 0.648), control: pt(0.406, 0.658))
            ctx.stroke(leftShort, with: .color(strokeColor.opacity(0.52)), style: detailStroke)

            var rightShort = Path()
            rightShort.move(to: pt(0.532, 0.648))
            rightShort.addQuadCurve(to: pt(0.655, 0.648), control: pt(0.594, 0.658))
            ctx.stroke(rightShort, with: .color(strokeColor.opacity(0.52)), style: detailStroke)

            // Sneaker sole lines
            var leftSole = Path()
            leftSole.move(to: pt(0.308, 0.946))
            leftSole.addQuadCurve(to: pt(0.440, 0.946), control: pt(0.374, 0.956))
            ctx.stroke(leftSole, with: .color(strokeColor.opacity(0.62)), style: detailStroke)

            var rightSole = Path()
            rightSole.move(to: pt(0.560, 0.946))
            rightSole.addQuadCurve(to: pt(0.692, 0.946), control: pt(0.626, 0.956))
            ctx.stroke(rightSole, with: .color(strokeColor.opacity(0.62)), style: detailStroke)
        }
        .allowsHitTesting(false)
    }
}

/// Original NeerMinder water droplet mascot vessel.
public struct NeerDropMascotShape: Shape {
    public init() {}

    public func path(in rect: CGRect) -> Path {
        let aspect: CGFloat = 0.74
        let h = min(rect.height, rect.width / aspect)
        let w = h * aspect
        let ox = rect.midX - w * 0.5
        let oy = rect.midY - h * 0.5
        let cx = ox + w * 0.5

        var p = Path()
        p.move(to: CGPoint(x: cx, y: oy + h * 0.04))
        p.addCurve(
            to: CGPoint(x: cx + w * 0.45, y: oy + h * 0.62),
            control1: CGPoint(x: cx + w * 0.16, y: oy + h * 0.24),
            control2: CGPoint(x: cx + w * 0.47, y: oy + h * 0.42)
        )
        p.addCurve(
            to: CGPoint(x: cx, y: oy + h * 0.96),
            control1: CGPoint(x: cx + w * 0.43, y: oy + h * 0.86),
            control2: CGPoint(x: cx + w * 0.24, y: oy + h * 0.96)
        )
        p.addCurve(
            to: CGPoint(x: cx - w * 0.45, y: oy + h * 0.62),
            control1: CGPoint(x: cx - w * 0.24, y: oy + h * 0.96),
            control2: CGPoint(x: cx - w * 0.43, y: oy + h * 0.86)
        )
        p.addCurve(
            to: CGPoint(x: cx, y: oy + h * 0.04),
            control1: CGPoint(x: cx - w * 0.47, y: oy + h * 0.42),
            control2: CGPoint(x: cx - w * 0.16, y: oy + h * 0.24)
        )
        p.closeSubpath()
        return p
    }
}

/// Original insulated hydro bottle silhouette.
public struct HydroBottleShape: Shape {
    public init() {}

    public func path(in rect: CGRect) -> Path {
        let aspect: CGFloat = 0.46
        let h = min(rect.height, rect.width / aspect)
        let w = h * aspect
        let ox = rect.midX - w * 0.5
        let oy = rect.midY - h * 0.5
        let cx = ox + w * 0.5
        let capHalf = w * 0.22
        let bodyHalf = w * 0.42

        var p = Path()
        p.move(to: CGPoint(x: cx - capHalf, y: oy + h * 0.05))
        p.addLine(to: CGPoint(x: cx + capHalf, y: oy + h * 0.05))
        p.addLine(to: CGPoint(x: cx + capHalf, y: oy + h * 0.16))
        p.addQuadCurve(
            to: CGPoint(x: cx + bodyHalf, y: oy + h * 0.26),
            control: CGPoint(x: cx + bodyHalf, y: oy + h * 0.18)
        )
        p.addLine(to: CGPoint(x: cx + bodyHalf, y: oy + h * 0.91))
        p.addQuadCurve(
            to: CGPoint(x: cx + bodyHalf - w * 0.10, y: oy + h * 0.96),
            control: CGPoint(x: cx + bodyHalf, y: oy + h * 0.96)
        )
        p.addLine(to: CGPoint(x: cx - bodyHalf + w * 0.10, y: oy + h * 0.96))
        p.addQuadCurve(
            to: CGPoint(x: cx - bodyHalf, y: oy + h * 0.91),
            control: CGPoint(x: cx - bodyHalf, y: oy + h * 0.96)
        )
        p.addLine(to: CGPoint(x: cx - bodyHalf, y: oy + h * 0.26))
        p.addQuadCurve(
            to: CGPoint(x: cx - capHalf, y: oy + h * 0.16),
            control: CGPoint(x: cx - bodyHalf, y: oy + h * 0.18)
        )
        p.closeSubpath()
        return p
    }
}

/// Original botanical lotus sanctuary vessel (inspired by "Neer" / water lily).
public struct LotusVesselShape: Shape {
    public init() {}

    public func path(in rect: CGRect) -> Path {
        let aspect: CGFloat = 0.85
        let h = min(rect.height, rect.width / aspect)
        let w = h * aspect
        let ox = rect.midX - w * 0.5
        let oy = rect.midY - h * 0.5
        let cx = ox + w * 0.5

        var p = Path()
        p.move(to: CGPoint(x: cx, y: oy + h * 0.08))
        p.addCurve(
            to: CGPoint(x: cx + w * 0.22, y: oy + h * 0.42),
            control1: CGPoint(x: cx + w * 0.18, y: oy + h * 0.18),
            control2: CGPoint(x: cx + w * 0.24, y: oy + h * 0.30)
        )
        p.addCurve(
            to: CGPoint(x: cx + w * 0.45, y: oy + h * 0.48),
            control1: CGPoint(x: cx + w * 0.34, y: oy + h * 0.34),
            control2: CGPoint(x: cx + w * 0.47, y: oy + h * 0.38)
        )
        p.addCurve(
            to: CGPoint(x: cx, y: oy + h * 0.94),
            control1: CGPoint(x: cx + w * 0.43, y: oy + h * 0.80),
            control2: CGPoint(x: cx + w * 0.22, y: oy + h * 0.94)
        )
        p.addCurve(
            to: CGPoint(x: cx - w * 0.45, y: oy + h * 0.48),
            control1: CGPoint(x: cx - w * 0.22, y: oy + h * 0.94),
            control2: CGPoint(x: cx - w * 0.43, y: oy + h * 0.80)
        )
        p.addCurve(
            to: CGPoint(x: cx - w * 0.22, y: oy + h * 0.42),
            control1: CGPoint(x: cx - w * 0.47, y: oy + h * 0.38),
            control2: CGPoint(x: cx - w * 0.34, y: oy + h * 0.34)
        )
        p.addCurve(
            to: CGPoint(x: cx, y: oy + h * 0.08),
            control1: CGPoint(x: cx - w * 0.24, y: oy + h * 0.30),
            control2: CGPoint(x: cx - w * 0.18, y: oy + h * 0.18)
        )
        p.closeSubpath()
        return p
    }
}

public struct AnyVesselShape: Shape {
    private let builder: @Sendable (CGRect) -> Path

    public init(style: model.HomeDisplayStyle, silhouette: model.SilhouetteVariant) {
        switch style {
        case .SILHOUETTE:
            let s = OriginalSilhouetteShape(variant: silhouette)
            builder = { s.path(in: $0) }
        case .MASCOT_DROP:
            let s = NeerDropMascotShape()
            builder = { s.path(in: $0) }
        case .BOTTLE:
            let s = HydroBottleShape()
            builder = { s.path(in: $0) }
        case .LOTUS:
            let s = LotusVesselShape()
            builder = { s.path(in: $0) }
        default:
            let s = NeerDropMascotShape()
            builder = { s.path(in: $0) }
        }
    }

    public func path(in rect: CGRect) -> Path {
        builder(rect)
    }
}

// MARK: - Tilt-Responsive Animated Liquid Renderer

public struct TiltLiquidVesselView: View {
    public let progress: Double
    public let style: model.HomeDisplayStyle
    public let silhouette: model.SilhouetteVariant
    public let characterId: String
    public let segments: [model.DrinkColorSegment]
    public let accentColor: Color
    public let tiltAngle: Double
    public let splashEnergy: Double
    public let enable360Physics: Bool
    public let gravityX: Double
    public let gravityY: Double
    public let userAccelX: Double
    public let userAccelY: Double
    public let pourTrigger: Int
    public let pourColor: Color?

    public init(
        progress: Double,
        style: model.HomeDisplayStyle,
        silhouette: model.SilhouetteVariant,
        characterId: String = "classic_casual",
        segments: [model.DrinkColorSegment],
        accentColor: Color,
        tiltAngle: Double = 0.0,
        splashEnergy: Double = 0.0,
        enable360Physics: Bool = false,
        gravityX: Double = 0.0,
        gravityY: Double = 1.0,
        userAccelX: Double = 0.0,
        userAccelY: Double = 0.0,
        pourTrigger: Int = 0,
        pourColor: Color? = nil
    ) {
        self.progress = progress
        self.style = style
        self.silhouette = silhouette
        self.characterId = characterId
        self.segments = segments
        self.accentColor = accentColor
        self.tiltAngle = tiltAngle
        self.splashEnergy = splashEnergy
        self.enable360Physics = enable360Physics
        self.gravityX = gravityX
        self.gravityY = gravityY
        self.userAccelX = userAccelX
        self.userAccelY = userAccelY
        self.pourTrigger = pourTrigger
        self.pourColor = pourColor
    }

    public var body: some View {
        switch style {
        case .RINGS:
            ringView
        case .WAVE:
            waveTankView
        default:
            shapedVesselView
        }
    }

    private var vesselBackingGradient: LinearGradient {
        #if os(iOS)
        LinearGradient(
            colors: [Color(.systemBackground), Color(.secondarySystemBackground).opacity(0.85)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
        #else
        LinearGradient(
            colors: [Color.white.opacity(0.16), Color.white.opacity(0.06)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
        #endif
    }

    private var resolvedAssetPrefix: String? {
        guard style == .SILHOUETTE else { return nil }
        let option = NeerAssetCatalog.character(for: characterId)
        guard let prefix = option.assetPrefix else { return nil }
        #if canImport(UIKit)
        if UIImage(named: "\(prefix)_mask") != nil, UIImage(named: "\(prefix)_lineart") != nil {
            return prefix
        }
        #endif
        return nil
    }

    private var adaptiveOutlineColor: Color {
        #if os(iOS)
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark
                ? UIColor(red: 0.78, green: 0.85, blue: 0.94, alpha: 0.92)
                : UIColor(red: 0.16, green: 0.24, blue: 0.34, alpha: 0.90)
        })
        #else
        Color.white.opacity(0.88)
        #endif
    }

    @ViewBuilder
    private var shapedVesselView: some View {
        if let prefix = resolvedAssetPrefix {
            illustratedCharacterView(prefix: prefix)
        } else {
            proceduralVesselView
        }
    }

    private func illustratedCharacterView(prefix: String) -> some View {
        let maskName = "\(prefix)_mask"
        let lineName = "\(prefix)_lineart"
        let shape = AnyVesselShape(style: style, silhouette: silhouette)
        return ZStack {
            // Soft sculptural silhouette backing matching the exact character contour
            Image(maskName)
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
                .foregroundStyle(vesselBackingGradient)
                .shadow(color: accentColor.opacity(0.14), radius: 18, y: 8)

            // 360° Metaball Particle Fluid OR Wave Fill masked pixel-perfectly to the character!
            Group {
                if enable360Physics {
                    FluidMetaballCanvas(
                        progress: progress,
                        shapeKey: "img_\(maskName)",
                        maskImageName: maskName,
                        shapeBuilder: { rect in shape.path(in: rect) },
                        segments: segments,
                        fallbackColor: accentColor,
                        gravityX: gravityX,
                        gravityY: gravityY,
                        userAccelX: userAccelX,
                        userAccelY: userAccelY,
                        splashEnergy: splashEnergy,
                        pourTrigger: pourTrigger,
                        pourColor: pourColor
                    )
                } else {
                    LiquidSloshCanvas(
                        progress: progress,
                        segments: segments,
                        fallbackColor: accentColor,
                        tiltAngle: tiltAngle,
                        splashEnergy: splashEnergy,
                        maskImageName: maskName
                    )
                }
            }
            .mask {
                Image(maskName)
                    .resizable()
                    .scaledToFit()
            }

            // Crisp comic-ink line art rendered on top (adapts cleanly to Light & Dark Mode!)
            Image(lineName)
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
                .foregroundStyle(adaptiveOutlineColor)
                .allowsHitTesting(false)
        }
    }

    private var proceduralVesselView: some View {
        let shape = AnyVesselShape(style: style, silhouette: silhouette)
        let outlineColor = Color(red: 0.30, green: 0.39, blue: 0.49)
        let shapeKey = "vessel_\(style.rawValue)_\(silhouette.rawValue)"
        return ZStack {
            // Soft sculptural inner fill
            shape
                .fill(vesselBackingGradient)
                .shadow(color: accentColor.opacity(0.12), radius: 18, y: 8)

            // 360° 2D Metaball Particle Fluid Physics (pours sideways & upside down!) or lightweight wave fallback
            Group {
                if enable360Physics {
                    FluidMetaballCanvas(
                        progress: progress,
                        shapeKey: shapeKey,
                        shapeBuilder: { rect in shape.path(in: rect) },
                        segments: segments,
                        fallbackColor: accentColor,
                        gravityX: gravityX,
                        gravityY: gravityY,
                        userAccelX: userAccelX,
                        userAccelY: userAccelY,
                        splashEnergy: splashEnergy,
                        pourTrigger: pourTrigger,
                        pourColor: pourColor
                    )
                } else {
                    LiquidSloshCanvas(
                        progress: progress,
                        segments: segments,
                        fallbackColor: accentColor,
                        tiltAngle: tiltAngle,
                        splashEnergy: splashEnergy
                    )
                }
            }
            .clipShape(shape)

            // Crisp vector contour outline
            shape
                .stroke(
                    outlineColor.opacity(0.68),
                    style: StrokeStyle(lineWidth: 2.0, lineCap: .round, lineJoin: .round)
                )

            // Character clothing/hair personality contours
            if style == .SILHOUETTE {
                CharacterPersonalityOverlay(
                    variant: silhouette,
                    strokeColor: outlineColor.opacity(0.62),
                    hairColor: outlineColor.opacity(0.85)
                )
            }

            // Expressive face for NeerDrop mascot
            if style == .MASCOT_DROP {
                VStack(spacing: 10) {
                    Spacer().frame(height: 50)
                    HStack(spacing: 32) {
                        Circle().fill(outlineColor.opacity(0.85)).frame(width: 9, height: 9)
                        Circle().fill(outlineColor.opacity(0.85)).frame(width: 9, height: 9)
                    }
                    Capsule()
                        .trim(from: 0.05, to: 0.45)
                        .stroke(outlineColor.opacity(0.85), style: StrokeStyle(lineWidth: 3.0, lineCap: .round))
                        .frame(width: 24, height: 16)
                }
            }
        }
    }

    private var ringView: some View {
        ZStack {
            Circle()
                .stroke(.primary.opacity(0.1), lineWidth: 22)
            Circle()
                .trim(from: 0, to: min(max(progress, 0), 1.0))
                .stroke(
                    AngularGradient(
                        colors: segmentColors.isEmpty ? [accentColor, accentColor.opacity(0.65), accentColor] : segmentColors + [segmentColors.first!],
                        center: .center
                    ),
                    style: StrokeStyle(lineWidth: 22, lineCap: .round)
                )
                .rotationEffect(.degrees(-90))
                .animation(.spring(response: 0.65, dampingFraction: 0.8), value: progress)

            VStack(spacing: 6) {
                Image(systemName: "drop.fill")
                    .font(.system(size: 34))
                    .foregroundStyle(accentColor.gradient)
                Text("\(Int((progress * 100).rounded()))%")
                    .font(.system(size: 44, weight: .bold, design: .rounded))
                    .contentTransition(.numericText())
            }
        }
        .padding(22)
    }

    private var waveTankView: some View {
        let shape = RoundedRectangle(cornerRadius: 40, style: .continuous)
        return ZStack {
            shape.fill(.ultraThinMaterial)
            Group {
                if enable360Physics {
                    FluidMetaballCanvas(
                        progress: progress,
                        shapeKey: "wave_tank",
                        shapeBuilder: { rect in shape.path(in: rect) },
                        segments: segments,
                        fallbackColor: accentColor,
                        gravityX: gravityX,
                        gravityY: gravityY,
                        userAccelX: userAccelX,
                        userAccelY: userAccelY,
                        splashEnergy: splashEnergy,
                        pourTrigger: pourTrigger,
                        pourColor: pourColor
                    )
                } else {
                    LiquidSloshCanvas(
                        progress: progress,
                        segments: segments,
                        fallbackColor: accentColor,
                        tiltAngle: tiltAngle,
                        splashEnergy: splashEnergy
                    )
                }
            }
            .clipShape(shape)
            shape.stroke(.white.opacity(0.45), lineWidth: 1.5)
            Text("\(Int((progress * 100).rounded()))%")
                .font(.system(size: 50, weight: .bold, design: .rounded))
                .foregroundStyle(.primary.opacity(0.85))
                .contentTransition(.numericText())
        }
        .padding(.horizontal, 12)
    }

    private var segmentColors: [Color] {
        segments.map { Color(argbHex: $0.colorHex) }
    }
}

public struct LiquidSloshCanvas: View {
    let progress: Double
    let segments: [model.DrinkColorSegment]
    let fallbackColor: Color
    let tiltAngle: Double
    let splashEnergy: Double
    let maskImageName: String?

    public init(
        progress: Double,
        segments: [model.DrinkColorSegment],
        fallbackColor: Color,
        tiltAngle: Double,
        splashEnergy: Double,
        maskImageName: String? = nil
    ) {
        self.progress = progress
        self.segments = segments
        self.fallbackColor = fallbackColor
        self.tiltAngle = tiltAngle
        self.splashEnergy = splashEnergy
        self.maskImageName = maskImageName
    }

    public var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 60.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            Canvas { ctx, size in
                let clamped = min(max(progress, 0.0), 1.0)
                guard clamped > 0.002 else { return }

                let baseY = NeerMaskBoundsCache.shared.fillY(
                    for: clamped,
                    maskImageName: maskImageName,
                    viewSize: size
                )
                let waveAmp = 4.5 + splashEnergy * 15.0 + abs(tiltAngle) * 9.0
                let tiltSlope = tan(max(-0.55, min(0.55, tiltAngle))) * (size.width * 0.42)

                var backWave = Path()
                backWave.move(to: CGPoint(x: 0, y: size.height))
                let steps = 48
                for i in 0...steps {
                    let frac = Double(i) / Double(steps)
                    let x = frac * size.width
                    let slopeOffset = (frac - 0.5) * tiltSlope
                    let y = baseY + slopeOffset
                        + sin(frac * .pi * 2.4 + t * 2.1 + 1.4) * (waveAmp * 0.8)
                    backWave.addLine(to: CGPoint(x: x, y: y))
                }
                backWave.addLine(to: CGPoint(x: size.width, y: size.height))
                backWave.closeSubpath()

                let topColor = segments.last.map { Color(argbHex: $0.colorHex) } ?? fallbackColor
                ctx.fill(backWave, with: .color(topColor.opacity(0.45)))

                var frontWave = Path()
                frontWave.move(to: CGPoint(x: 0, y: size.height))
                for i in 0...steps {
                    let frac = Double(i) / Double(steps)
                    let x = frac * size.width
                    let slopeOffset = (frac - 0.5) * tiltSlope
                    let primary = sin(frac * .pi * 2.0 + t * 2.8) * waveAmp
                    let harmonic = cos(frac * .pi * 4.2 - t * 3.5) * (waveAmp * 0.35)
                    frontWave.addLine(to: CGPoint(x: x, y: baseY + slopeOffset + primary + harmonic))
                }
                frontWave.addLine(to: CGPoint(x: size.width, y: size.height))
                frontWave.closeSubpath()

                let gradientColors: [Color]
                if segments.isEmpty {
                    gradientColors = [fallbackColor.opacity(0.85), fallbackColor]
                } else if segments.count == 1 {
                    let c = Color(argbHex: segments[0].colorHex)
                    gradientColors = [c.opacity(0.82), c]
                } else {
                    gradientColors = segments.reversed().map { Color(argbHex: $0.colorHex) }
                }

                ctx.fill(
                    frontWave,
                    with: .linearGradient(
                        Gradient(colors: gradientColors),
                        startPoint: CGPoint(x: size.width * 0.5, y: baseY),
                        endPoint: CGPoint(x: size.width * 0.5, y: size.height)
                    )
                )

                for b in 0..<7 {
                    let seed = Double(b) * 1.73
                    let cycle = (t * (0.22 + Double(b % 3) * 0.08) + seed).truncatingRemainder(dividingBy: 1.0)
                    let bx = size.width * (0.25 + 0.5 * ((sin(seed * 4.1) + 1.0) * 0.5))
                    let by = size.height - cycle * (size.height - baseY - 10.0)
                    if by > baseY + 12 {
                        let r = 2.2 + Double(b % 3) * 1.5
                        let bubbleRect = CGRect(x: bx - r, y: by - r, width: r * 2, height: r * 2)
                        ctx.fill(Path(ellipseIn: bubbleRect), with: .color(.white.opacity(0.28 * (1.0 - cycle))))
                    }
                }
            }
        }
    }
}

// MARK: - Static Area-Calibrated Character Fill View (WidgetKit-Safe, Fills Shoes Cleanly!)

/// Static (non-TimelineView) character water fill renderer designed for Home Screen Widgets,
/// Lock Screen Widgets, and Sharing cards. Uses `NeerMaskBoundsCache` so 5%-10% fills BOTH shoes cleanly!
public struct StaticCharacterFillView: View {
    public let progress: Double
    public let characterId: String
    public let style: model.HomeDisplayStyle
    public let silhouette: model.SilhouetteVariant
    public let fillColor: Color
    public let outlineColor: Color
    public let backingColor: Color

    public init(
        progress: Double,
        characterId: String = "classic_casual",
        style: model.HomeDisplayStyle = .SILHOUETTE,
        silhouette: model.SilhouetteVariant = .CLASSIC,
        fillColor: Color = Color(red: 0.18, green: 0.56, blue: 0.96),
        outlineColor: Color = Color.white.opacity(0.75),
        backingColor: Color = Color.white.opacity(0.08)
    ) {
        self.progress = progress
        self.characterId = characterId
        self.style = style
        self.silhouette = silhouette
        self.fillColor = fillColor
        self.outlineColor = outlineColor
        self.backingColor = backingColor
    }

    private var resolvedAssetPrefix: String? {
        guard style == .SILHOUETTE else { return nil }
        let option = NeerAssetCatalog.character(for: characterId)
        guard let prefix = option.assetPrefix else { return nil }
        #if canImport(UIKit)
        if UIImage(named: "\(prefix)_mask") != nil, UIImage(named: "\(prefix)_lineart") != nil {
            return prefix
        }
        #endif
        return nil
    }

    public var body: some View {
        let clamped = min(max(progress, 0.0), 1.0)
        if let prefix = resolvedAssetPrefix {
            let maskName = "\(prefix)_mask"
            let lineName = "\(prefix)_lineart"
            ZStack {
                Image(maskName)
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .foregroundStyle(backingColor)

                GeometryReader { geo in
                    let fillY = NeerMaskBoundsCache.shared.fillY(
                        for: clamped,
                        maskImageName: maskName,
                        viewSize: geo.size
                    )
                    let fillH = clamped > 0.002 ? max(2, geo.size.height - fillY) : 0
                    VStack(spacing: 0) {
                        Spacer(minLength: 0)
                        Rectangle()
                            .fill(fillColor.gradient)
                            .frame(height: fillH)
                    }
                }
                .mask {
                    Image(maskName)
                        .resizable()
                        .scaledToFit()
                }

                Image(lineName)
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .foregroundStyle(outlineColor)
            }
        } else {
            let shape = AnyVesselShape(style: style == .RINGS || style == .WAVE ? .SILHOUETTE : style, silhouette: silhouette)
            ZStack {
                shape.fill(backingColor)
                GeometryReader { geo in
                    let fillY = NeerMaskBoundsCache.shared.fillY(
                        for: clamped,
                        maskImageName: nil,
                        viewSize: geo.size
                    )
                    let fillH = clamped > 0.002 ? max(2, geo.size.height - fillY) : 0
                    VStack(spacing: 0) {
                        Spacer(minLength: 0)
                        Rectangle()
                            .fill(fillColor.gradient)
                            .frame(height: fillH)
                    }
                }
                .clipShape(shape)
                shape.stroke(outlineColor, lineWidth: 1.4)
            }
        }
    }
}
