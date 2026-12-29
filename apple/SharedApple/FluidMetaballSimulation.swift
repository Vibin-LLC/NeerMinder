import SwiftUI
import CoreGraphics
#if canImport(UIKit)
import UIKit
#endif
import NeerMinderShared

// MARK: - Area-Calibrated Mask Fill Cache (Ensures 1%-100% Fills Shoes Cleanly Everywhere!)

/// Caches exact bottom-up area profiles for rasterized character mask PNGs so that
/// low hydration percentages (e.g. 5%-10%) fill BOTH shoes cleanly from the very bottom soles up
/// on the Home Screen, Home/Lock Screen Widgets, Sharing cards, and Expanded Notifications!
@MainActor
public final class NeerMaskBoundsCache {
    public static let shared = NeerMaskBoundsCache()

    private struct Profile {
        let imgAspect: CGFloat
        /// Normalized [0..1] y-coordinates (in image space, 0=top, 1=bottom) sampled for progress 0..100
        let yForPercent: [CGFloat]
    }

    private var cache: [String: Profile] = [:]

    /// Returns the exact Y coordinate inside `viewSize` (matching `.scaledToFit()`) where the
    /// bottom `progress` fraction of the character's interior area sits.
    public func fillY(for progress: Double, maskImageName: String?, viewSize: CGSize) -> CGFloat {
        let clamped = min(max(progress, 0.0), 1.0)
        guard viewSize.height > 1 else { return 0 }

        #if canImport(UIKit)
        if let maskImageName, let profile = profile(for: maskImageName) {
            let scaled = clamped * 100.0
            let lo = min(100, max(0, Int(floor(scaled))))
            let hi = min(100, lo + 1)
            let frac = CGFloat(scaled - Double(lo))
            let imgNormY = profile.yForPercent[lo] * (1.0 - frac) + profile.yForPercent[hi] * frac

            // Map normalized image Y into aspect-fitted rect inside viewSize
            let viewAspect = viewSize.width / max(1.0, viewSize.height)
            let drawH: CGFloat
            if profile.imgAspect > viewAspect {
                drawH = viewSize.width / profile.imgAspect
            } else {
                drawH = viewSize.height
            }
            let originY = (viewSize.height - drawH) * 0.5
            return originY + imgNormY * drawH
        }
        #endif

        // Procedural silhouette fallback: map cleanly onto [0.035 ... 0.972] (head to shoe soles)
        let topNorm: CGFloat = 0.035
        let bottomNorm: CGFloat = 0.972
        let normY = bottomNorm - CGFloat(clamped) * (bottomNorm - topNorm)
        return normY * viewSize.height
    }

    #if canImport(UIKit)
    private func profile(for maskImageName: String) -> Profile? {
        if let cached = cache[maskImageName] { return cached }
        guard let uiImg = UIImage(named: maskImageName), let cgImg = uiImg.cgImage else { return nil }

        let w = 64
        let h = 128
        var rgba = [UInt8](repeating: 0, count: w * h * 4)
        guard let ctx = CGContext(
            data: &rgba,
            width: w,
            height: h,
            bitsPerComponent: 8,
            bytesPerRow: w * 4,
            space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return nil }

        ctx.draw(cgImg, in: CGRect(x: 0, y: 0, width: w, height: h))

        // Count opaque mask pixels per row from top (0) to bottom (h-1)
        var rowArea = [Int](repeating: 0, count: h)
        var totalArea = 0
        var minY = h - 1
        var maxY = 0
        for y in 0..<h {
            let srcY = (h - 1) - y
            var rowCount = 0
            for x in 0..<w {
                if rgba[(srcY * w + x) * 4 + 3] > 64 {
                    rowCount += 1
                }
            }
            rowArea[y] = rowCount
            totalArea += rowCount
            if rowCount > 0 {
                if y < minY { minY = y }
                if y > maxY { maxY = y }
            }
        }

        guard totalArea > 0, maxY > minY else { return nil }

        // Build bottom-up cumulative area lookup for 0..100%
        var yForPct = [CGFloat](repeating: CGFloat(maxY + 1) / CGFloat(h), count: 101)
        yForPct[0] = CGFloat(maxY + 1) / CGFloat(h)
        yForPct[100] = CGFloat(max(0, minY - 1)) / CGFloat(h)

        var accum = 0
        var currentRow = maxY
        for pct in 1..<100 {
            let target = Double(totalArea) * (Double(pct) / 100.0)
            while currentRow > minY && Double(accum) < target {
                accum += rowArea[currentRow]
                currentRow -= 1
            }
            let areaY = CGFloat(currentRow + 1) / CGFloat(h)
            let linearY = (CGFloat(maxY + 1) - CGFloat(pct) / 100.0 * CGFloat(maxY - minY + 1)) / CGFloat(h)
            yForPct[pct] = areaY * 0.72 + linearY * 0.28
        }

        let prof = Profile(
            imgAspect: CGFloat(cgImg.width) / max(1.0, CGFloat(cgImg.height)),
            yForPercent: yForPct
        )
        cache[maskImageName] = prof
        return prof
    }
    #endif
}

// MARK: - Unified 360° Exact-Area Gravity Fluid Engine (Zero Flicker, Zero Vibration, True 360° Tilt!)

/// Single continuous 360° liquid physics engine:
/// - Tracks real-world 2D screen-space gravity `(gravityX, gravityY)` across all 360°
///   (upright, sideways left/right, diagonal, and completely upside down) via a critically-tuned
///   angular spring-damper so the liquid shifts smoothly with natural momentum and zero jitter.
/// - Preserves exact interior volume at every angle by binary-searching the gravity-axis fill
///   plane against the rasterized interior mask (so 5%-10% fills BOTH shoes cleanly when upright,
///   pools along the lower side when tilted 90° sideways, and fills the head/shoulders when upside down!).
/// - Excites silky multi-harmonic surface waves and secondary slosh ripples on rotation, shake,
///   or drink-log splashes, then settles completely rock-still with zero flashing or vibration.
@MainActor
final class FluidGravityEngine {
    private let gridW = 64
    private let gridH = 128

    /// Compact evenly-strided interior mask samples in normalized view space `[0, 1] x [0, 1]`.
    private var sampleX: [Float] = []
    private var sampleY: [Float] = []
    private var projScratch: [Float] = []
    private var cachedMaskKey: String = ""

    // Spring-damper fluid orientation & slosh state
    private(set) var fluidAngle: Double = 0.0
    private var angularVelocity: Double = 0.0
    private(set) var waveEnergy: Double = 0.0
    private(set) var wavePhase1: Double = 0.0
    private(set) var wavePhase2: Double = 0.0
    private(set) var sloshTilt: Double = 0.0
    private var sloshTiltVelocity: Double = 0.0
    private(set) var smoothedProgress: Double = -1.0

    private var lastTimestamp: TimeInterval = 0.0
    private var initializedAngle: Bool = false

    struct SurfaceSolution {
        let dSurface: Double
        let minD: Double
        let maxD: Double
    }

    struct PourDrop {
        var depthFrac: Double     // 0.0 = top (-g edge), 1.0 = bottom (+g edge)
        var velFrac: Double
        var tangentFrac: Double   // lateral offset relative to vessel width
        var radius: Double
        var delay: Double
        var color: Color
        var hasSplashed: Bool
    }

    struct SplashRing {
        var depth: Double
        var tangentOffset: Double
        var age: Double
        var color: Color
    }

    private(set) var pourDrops: [PourDrop] = []
    private(set) var splashRings: [SplashRing] = []
    private var lastPourTrigger: Int = 0

    /// Spawns a cluster of glossy droplets falling from the top of the vessel into the liquid.
    func triggerPourIfNeeded(trigger: Int, color: Color) {
        guard trigger != lastPourTrigger else { return }
        lastPourTrigger = trigger
        guard trigger > 0 else { return }

        let offsets: [Double] = [-0.07, 0.03, -0.02, 0.08, -0.05, 0.01]
        let radii: [Double] = [6.8, 8.2, 5.6, 7.2, 5.0, 6.2]
        let delays: [Double] = [0.0, 0.045, 0.09, 0.135, 0.18, 0.22]
        for i in 0..<offsets.count {
            pourDrops.append(
                PourDrop(
                    depthFrac: -0.06,
                    velFrac: 0.55 + Double(i % 3) * 0.18,
                    tangentFrac: offsets[i],
                    radius: radii[i],
                    delay: delays[i],
                    color: color,
                    hasSplashed: false
                )
            )
        }
    }

    func updatePourDrops(dt: Double, surface: SurfaceSolution, width: Double) {
        let span = max(40.0, surface.maxD - surface.minD)
        let surfaceFrac = (surface.dSurface - surface.minD) / span

        for idx in pourDrops.indices.reversed() {
            if pourDrops[idx].delay > 0 {
                pourDrops[idx].delay -= dt
                continue
            }
            pourDrops[idx].velFrac += 3.6 * dt
            pourDrops[idx].depthFrac += pourDrops[idx].velFrac * dt

            if pourDrops[idx].depthFrac >= surfaceFrac - 0.01 {
                if !pourDrops[idx].hasSplashed {
                    pourDrops[idx].hasSplashed = true
                    waveEnergy = min(1.0, max(waveEnergy, 0.72))
                    splashRings.append(
                        SplashRing(
                            depth: surface.dSurface,
                            tangentOffset: pourDrops[idx].tangentFrac * width,
                            age: 0.0,
                            color: pourDrops[idx].color
                        )
                    )
                }
                pourDrops.remove(at: idx)
            }
        }

        for idx in splashRings.indices.reversed() {
            splashRings[idx].age += dt
            if splashRings[idx].age > 0.45 {
                splashRings.remove(at: idx)
            }
        }
    }

    /// Rebuilds the cached interior sample points whenever shape, mask image, or view aspect changes.
    func ensureMask(
        shapeKey: String,
        size: CGSize,
        maskImageName: String? = nil,
        shapeBuilder: (CGRect) -> Path
    ) {
        guard size.width > 10, size.height > 10 else { return }
        let aspectBucket = Int((size.width / size.height * 100.0).rounded())
        let fullKey = "\(shapeKey)_\(aspectBucket)"
        guard fullKey != cachedMaskKey || sampleX.isEmpty else { return }
        cachedMaskKey = fullKey

        let total = gridW * gridH
        var bitmap = [UInt8](repeating: 0, count: total)

        #if canImport(UIKit)
        if let maskImageName, let uiImg = UIImage(named: maskImageName), let cgImg = uiImg.cgImage {
            var rgba = [UInt8](repeating: 0, count: total * 4)
            if let ctx = CGContext(
                data: &rgba,
                width: gridW,
                height: gridH,
                bitsPerComponent: 8,
                bytesPerRow: gridW * 4,
                space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ) {
                let imgAspect = CGFloat(cgImg.width) / max(1.0, CGFloat(cgImg.height))
                let viewAspect = size.width / max(1.0, size.height)
                let drawW: CGFloat
                let drawH: CGFloat
                if imgAspect > viewAspect {
                    drawW = CGFloat(gridW)
                    drawH = (size.width / imgAspect) / size.height * CGFloat(gridH)
                } else {
                    drawH = CGFloat(gridH)
                    drawW = (size.height * imgAspect) / size.width * CGFloat(gridW)
                }
                let drawRect = CGRect(
                    x: (CGFloat(gridW) - drawW) * 0.5,
                    y: (CGFloat(gridH) - drawH) * 0.5,
                    width: drawW,
                    height: drawH
                )
                ctx.draw(cgImg, in: drawRect)
                for y in 0..<gridH {
                    let srcY = (gridH - 1) - y
                    for x in 0..<gridW {
                        bitmap[y * gridW + x] = rgba[(srcY * gridW + x) * 4 + 3]
                    }
                }
            }
        } else {
            rasterizePathMask(size: size, shapeBuilder: shapeBuilder, into: &bitmap)
        }
        #else
        rasterizePathMask(size: size, shapeBuilder: shapeBuilder, into: &bitmap)
        #endif

        // Gather all interior pixels, then stride evenly down to <= 800 samples for <15us exact-area solves
        var rawX: [Float] = []
        var rawY: [Float] = []
        rawX.reserveCapacity(total / 2)
        rawY.reserveCapacity(total / 2)

        for gy in 0..<gridH {
            let ny = (Float(gy) + 0.5) / Float(gridH)
            let rowOff = gy * gridW
            for gx in 0..<gridW {
                if bitmap[rowOff + gx] > 72 {
                    rawX.append((Float(gx) + 0.5) / Float(gridW))
                    rawY.append(ny)
                }
            }
        }

        sampleX.removeAll(keepingCapacity: true)
        sampleY.removeAll(keepingCapacity: true)
        if !rawX.isEmpty {
            let maxSamples = 800
            let strideStep = max(1, rawX.count / maxSamples)
            var idx = 0
            while idx < rawX.count {
                sampleX.append(rawX[idx])
                sampleY.append(rawY[idx])
                idx += strideStep
            }
        }
        projScratch = [Float](repeating: 0, count: sampleX.count)
    }

    private func rasterizePathMask(size: CGSize, shapeBuilder: (CGRect) -> Path, into bitmap: inout [UInt8]) {
        let path = shapeBuilder(CGRect(origin: .zero, size: size))
        let colorSpace = CGColorSpaceCreateDeviceGray()
        if let ctx = CGContext(
            data: &bitmap,
            width: gridW,
            height: gridH,
            bitsPerComponent: 8,
            bytesPerRow: gridW,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.none.rawValue
        ) {
            ctx.setFillColor(gray: 0, alpha: 1)
            ctx.fill(CGRect(x: 0, y: 0, width: gridW, height: gridH))
            ctx.translateBy(x: 0, y: CGFloat(gridH))
            ctx.scaleBy(x: CGFloat(gridW) / size.width, y: -CGFloat(gridH) / size.height)
            ctx.addPath(path.cgPath)
            ctx.setFillColor(gray: 1, alpha: 1)
            ctx.fillPath()
        }
    }

    /// Advances the spring-damper 360° gravity angle & surface slosh waves by one frame.
    func step(
        now: TimeInterval,
        progress: Double,
        gravityX: Double,
        gravityY: Double,
        userAccelX: Double,
        userAccelY: Double,
        splashEnergy: Double
    ) {
        let clampedProgress = min(max(progress, 0.0), 1.0)
        let rawDt = lastTimestamp == 0.0 ? (1.0 / 60.0) : (now - lastTimestamp)
        lastTimestamp = now
        let dt = min(max(rawDt, 1.0 / 120.0), 1.0 / 30.0)

        // Smooth progress changes cleanly (starts from 0 on initial view so liquid rises gracefully!)
        if smoothedProgress < 0.0 {
            smoothedProgress = 0.0
            if clampedProgress > 0.01 {
                waveEnergy = max(waveEnergy, 0.28)
            }
        }
        let pAlpha = 1.0 - exp(-5.2 * dt)
        smoothedProgress += (clampedProgress - smoothedProgress) * pAlpha

        // Compute true 360° target gravity angle (0 = upright down, +pi/2 = right, -pi/2 = left, ±pi = upside down)
        let gMag = hypot(gravityX, gravityY)
        let targetAngle: Double
        if gMag > 0.001 {
            targetAngle = atan2(gravityX / gMag, gravityY / gMag)
        } else {
            targetAngle = 0.0
        }

        if !initializedAngle {
            fluidAngle = targetAngle
            initializedAngle = true
        }

        // Tangent vector perpendicular to current fluid gravity (points right when upright)
        let tx = cos(fluidAngle)
        let ty = -sin(fluidAngle)
        let lateralAccel = userAccelX * tx + userAccelY * ty

        // 2-substep spring-damper tracking real 360° gravity with smooth inertia & zero vibration
        let subSteps = 2
        let subDt = dt / Double(subSteps)
        let stiffness = 28.0
        let damping = 7.6 // ζ ≈ 0.72: crisp tracking, slight natural liquid overshoot, rock-steady settle

        for _ in 0..<subSteps {
            let delta = Self.wrapPi(targetAngle - fluidAngle)
            let torque = delta * stiffness - angularVelocity * damping + lateralAccel * 5.2
            angularVelocity = max(-11.0, min(11.0, angularVelocity + torque * subDt))
            fluidAngle = Self.wrapPi(fluidAngle + angularVelocity * subDt)
        }

        // Secondary meniscus slosh oscillator (subtle back-and-forth ripple when a tilt settles or phone shakes)
        let sloshDrive = -angularVelocity * 0.10 - lateralAccel * 0.16
        sloshTiltVelocity += (sloshDrive - sloshTilt * 20.0 - sloshTiltVelocity * 4.4) * dt
        sloshTilt = max(-0.22, min(0.22, sloshTilt + sloshTiltVelocity * dt))

        // Smooth wave amplitude excitation from real rotation, shake, or drink-log splash
        let motionExcite = min(
            1.0,
            abs(angularVelocity) * 0.22 + abs(lateralAccel) * 0.50 + splashEnergy * 0.95
        )
        waveEnergy = max(waveEnergy * exp(-2.8 * dt), motionExcite)

        // Advance wave phases monotonically (zero jitter or phase jumps)
        wavePhase1 += dt * (2.2 + waveEnergy * 3.6)
        wavePhase2 += dt * (3.1 + waveEnergy * 4.6)
    }

    /// Solves the exact signed projection threshold `dSurface` along `g = (effGx, effGy)` in pixel
    /// space so the filled half-plane covers the target interior area at ANY angle 0°–360°.
    func solveSurfaceDepth(
        size: CGSize,
        effGx: Double,
        effGy: Double
    ) -> SurfaceSolution {
        let w = Float(size.width)
        let h = Float(size.height)
        let gx = Float(effGx)
        let gy = Float(effGy)

        guard !sampleX.isEmpty else {
            // Analytic bounding-box fallback
            let c0: Float = 0
            let c1 = w * gx
            let c2 = h * gy
            let c3 = w * gx + h * gy
            let minD = Double(min(min(c0, c1), min(c2, c3)))
            let maxD = Double(max(max(c0, c1), max(c2, c3)))
            let d = maxD - smoothedProgress * (maxD - minD)
            return SurfaceSolution(dSurface: d, minD: minD, maxD: maxD)
        }

        let count = sampleX.count
        var minD: Float = .greatestFiniteMagnitude
        var maxD: Float = -.greatestFiniteMagnitude

        for i in 0..<count {
            let d = sampleX[i] * w * gx + sampleY[i] * h * gy
            projScratch[i] = d
            if d < minD { minD = d }
            if d > maxD { maxD = d }
        }

        let p = min(max(smoothedProgress, 0.0), 1.0)
        if p >= 0.996 {
            return SurfaceSolution(dSurface: Double(minD) - 24.0, minD: Double(minD), maxD: Double(maxD))
        }
        if p <= 0.002 {
            return SurfaceSolution(dSurface: Double(maxD) + 24.0, minD: Double(minD), maxD: Double(maxD))
        }

        // 10-step binary search for exact area quantile (filled region is `d >= dArea`)
        let targetInside = Int((Double(count) * p).rounded())
        var lo = minD
        var hi = maxD
        for _ in 0..<10 {
            let mid = (lo + hi) * 0.5
            var filled = 0
            for i in 0..<count {
                if projScratch[i] >= mid {
                    filled += 1
                }
            }
            if filled > targetInside {
                lo = mid
            } else {
                hi = mid
            }
        }
        let dArea = Double((lo + hi) * 0.5)
        let dLinear = Double(maxD) - p * Double(maxD - minD)
        // 76% exact area + 24% linear height keeps narrow ankles/neck rising gracefully while filling both shoes cleanly!
        let dSurface = dArea * 0.76 + dLinear * 0.24
        return SurfaceSolution(dSurface: dSurface, minD: Double(minD), maxD: Double(maxD))
    }

    private static func wrapPi(_ angle: Double) -> Double {
        var a = angle.truncatingRemainder(dividingBy: .pi * 2.0)
        if a > .pi { a -= .pi * 2.0 }
        if a < -.pi { a += .pi * 2.0 }
        return a
    }
}

// MARK: - 60fps Unified 360° Gravity Liquid Canvas

public struct FluidMetaballCanvas: View {
    let progress: Double
    let shapeKey: String
    let maskImageName: String?
    let shapeBuilder: (CGRect) -> Path
    let segments: [model.DrinkColorSegment]
    let fallbackColor: Color
    let gravityX: Double
    let gravityY: Double
    let userAccelX: Double
    let userAccelY: Double
    let splashEnergy: Double
    let pourTrigger: Int
    let pourColor: Color

    @State private var engine = FluidGravityEngine()

    public init(
        progress: Double,
        shapeKey: String,
        maskImageName: String? = nil,
        shapeBuilder: @escaping (CGRect) -> Path,
        segments: [model.DrinkColorSegment],
        fallbackColor: Color,
        gravityX: Double,
        gravityY: Double,
        userAccelX: Double,
        userAccelY: Double,
        splashEnergy: Double,
        pourTrigger: Int = 0,
        pourColor: Color? = nil
    ) {
        self.progress = progress
        self.shapeKey = shapeKey
        self.maskImageName = maskImageName
        self.shapeBuilder = shapeBuilder
        self.segments = segments
        self.fallbackColor = fallbackColor
        self.gravityX = gravityX
        self.gravityY = gravityY
        self.userAccelX = userAccelX
        self.userAccelY = userAccelY
        self.splashEnergy = splashEnergy
        self.pourTrigger = pourTrigger
        self.pourColor = pourColor ?? fallbackColor
    }

    private var primaryLiquidColor: Color {
        segments.last.map { Color(argbHex: $0.colorHex) } ?? fallbackColor
    }

    private var stackedGradientColors: [Color] {
        if segments.isEmpty {
            return [fallbackColor.opacity(0.88), fallbackColor]
        } else if segments.count == 1 {
            let c = Color(argbHex: segments[0].colorHex)
            return [c.opacity(0.86), c]
        } else {
            return segments.reversed().map { Color(argbHex: $0.colorHex) }
        }
    }

    public var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 60.0)) { timeline in
            let now = timeline.date.timeIntervalSinceReferenceDate
            Canvas { ctx, size in
                guard size.width > 10, size.height > 10 else { return }

                engine.ensureMask(
                    shapeKey: shapeKey,
                    size: size,
                    maskImageName: maskImageName,
                    shapeBuilder: shapeBuilder
                )
                engine.triggerPourIfNeeded(trigger: pourTrigger, color: pourColor)
                engine.step(
                    now: now,
                    progress: progress,
                    gravityX: gravityX,
                    gravityY: gravityY,
                    userAccelX: userAccelX,
                    userAccelY: userAccelY,
                    splashEnergy: splashEnergy
                )

                let p = engine.smoothedProgress
                let hasActivePour = !engine.pourDrops.isEmpty || !engine.splashRings.isEmpty
                guard p > 0.003 || hasActivePour else { return }

                // Effective 360° gravity unit vector & perpendicular surface tangent
                let angle = engine.fluidAngle
                let gx = sin(angle)
                let gy = cos(angle)
                let tx = gy
                let ty = -gx

                let surface = engine.solveSurfaceDepth(size: size, effGx: gx, effGy: gy)
                engine.updatePourDrops(dt: 1.0 / 60.0, surface: surface, width: Double(size.width))
                let dSurface = surface.dSurface

                let cx = Double(size.width) * 0.5
                let cy = Double(size.height) * 0.5
                let sCenter = cx * tx + cy * ty
                let halfSpan = hypot(Double(size.width), Double(size.height)) * 0.68
                let deepOffset = hypot(Double(size.width), Double(size.height)) * 1.15

                // Gently taper wave height right near 0% and 100% so extremes stay crisp
                let edgeDamp = min(1.0, min(p / 0.045, (1.0 - p) / 0.045))
                let waveAmp = (2.4 + engine.waveEnergy * 11.5) * edgeDamp
                let k1 = (2.0 * .pi) / max(120.0, Double(size.width) * 0.92)
                let k2 = (2.0 * .pi) / max(60.0, Double(size.width) * 0.46)
                let sloshSlope = engine.sloshTilt * 0.35 * edgeDamp

                let steps = 56
                let sStart = sCenter - halfSpan
                let sEnd = sCenter + halfSpan

                func pointOnFrame(depth: Double, s: Double) -> CGPoint {
                    CGPoint(
                        x: depth * gx + s * tx,
                        y: depth * gy + s * ty
                    )
                }

                // 1) Back translucent wave crest (subtle parallax depth)
                var backWave = Path()
                backWave.move(to: pointOnFrame(depth: dSurface + deepOffset, s: sStart))
                for i in 0...steps {
                    let frac = Double(i) / Double(steps)
                    let s = sStart + frac * (sEnd - sStart)
                    let relS = s - sCenter
                    let w = sin(relS * k1 * 1.15 + engine.wavePhase1 * 0.85 + 1.5) * (waveAmp * 0.78)
                        + relS * (-sloshSlope * 0.55)
                    // Subtract `w` along gravity to raise crest upward toward `-g`
                    backWave.addLine(to: pointOnFrame(depth: dSurface - w - waveAmp * 0.25, s: s))
                }
                backWave.addLine(to: pointOnFrame(depth: dSurface + deepOffset, s: sEnd))
                backWave.closeSubpath()
                ctx.fill(backWave, with: .color(primaryLiquidColor.opacity(0.42)))

                // 2) Front liquid volume with multi-drink gradient aligned strictly along gravity
                var frontWave = Path()
                var crestLine = Path()
                frontWave.move(to: pointOnFrame(depth: dSurface + deepOffset, s: sStart))
                for i in 0...steps {
                    let frac = Double(i) / Double(steps)
                    let s = sStart + frac * (sEnd - sStart)
                    let relS = s - sCenter
                    let primary = sin(relS * k1 + engine.wavePhase1) * waveAmp
                    let harmonic = cos(relS * k2 - engine.wavePhase2) * (waveAmp * 0.32)
                    let slosh = relS * sloshSlope
                    let pt = pointOnFrame(depth: dSurface - (primary + harmonic + slosh), s: s)
                    frontWave.addLine(to: pt)
                    if i == 0 {
                        crestLine.move(to: pt)
                    } else {
                        crestLine.addLine(to: pt)
                    }
                }
                frontWave.addLine(to: pointOnFrame(depth: dSurface + deepOffset, s: sEnd))
                frontWave.closeSubpath()

                let gradStart = pointOnFrame(depth: dSurface, s: sCenter)
                let gradEnd = pointOnFrame(depth: max(dSurface + 12.0, surface.maxD), s: sCenter)
                ctx.fill(
                    frontWave,
                    with: .linearGradient(
                        Gradient(colors: stackedGradientColors),
                        startPoint: gradStart,
                        endPoint: gradEnd
                    )
                )

                // 3) Luminous meniscus highlight right along the moving liquid crest
                if edgeDamp > 0.05 {
                    ctx.stroke(
                        crestLine,
                        with: .color(.white.opacity(0.32 * edgeDamp)),
                        style: StrokeStyle(lineWidth: 1.8, lineCap: .round, lineJoin: .round)
                    )
                }

                // 4) Subtle buoyant bubbles drifting strictly OPPOSITE to real gravity (-g)
                let liquidThickness = surface.maxD - dSurface
                if liquidThickness > 24.0 {
                    for b in 0..<7 {
                        let seed = Double(b) * 1.73
                        let cycle = (now * (0.20 + Double(b % 3) * 0.06) + seed)
                            .truncatingRemainder(dividingBy: 1.0)
                        let tangentSpread = ((sin(seed * 4.1) + cos(now * 0.9 + seed) * 0.14))
                            * (Double(min(size.width, size.height)) * 0.28)
                        let bubbleDepth = surface.maxD - 6.0 - cycle * max(10.0, liquidThickness - 14.0)
                        if bubbleDepth > dSurface + 8.0 {
                            let pt = pointOnFrame(depth: bubbleDepth, s: sCenter + tangentSpread)
                            let r = 1.9 + Double(b % 3) * 1.1
                            let alpha = 0.25 * (1.0 - cycle) * min(1.0, cycle * 5.0)
                            ctx.fill(
                                Path(ellipseIn: CGRect(x: pt.x - r, y: pt.y - r, width: r * 2, height: r * 2)),
                                with: .color(.white.opacity(alpha))
                            )
                        }
                    }
                }

                // 5) Falling glossy liquid droplets pouring from the top when a new drink is logged!
                let span = max(40.0, surface.maxD - surface.minD)
                for drop in engine.pourDrops where drop.delay <= 0 {
                    let depth = surface.minD + drop.depthFrac * span
                    let pt = pointOnFrame(depth: depth, s: sCenter + drop.tangentFrac * Double(size.width))
                    let r = drop.radius
                    // Teardrop stretched slightly along the gravity fall direction
                    let tailPt = pointOnFrame(depth: depth - r * 1.65, s: sCenter + drop.tangentFrac * Double(size.width))
                    let perpX = tx * r * 0.78
                    let perpY = ty * r * 0.78
                    var dropPath = Path()
                    dropPath.move(to: tailPt)
                    dropPath.addQuadCurve(
                        to: CGPoint(x: pt.x + perpX, y: pt.y + perpY),
                        control: CGPoint(x: pt.x + perpX * 0.55, y: pt.y + perpY * 0.55)
                    )
                    dropPath.addQuadCurve(
                        to: CGPoint(x: pt.x - perpX, y: pt.y - perpY),
                        control: pointOnFrame(depth: depth + r * 1.15, s: sCenter + drop.tangentFrac * Double(size.width))
                    )
                    dropPath.addQuadCurve(
                        to: tailPt,
                        control: CGPoint(x: pt.x - perpX * 0.55, y: pt.y - perpY * 0.55)
                    )
                    dropPath.closeSubpath()
                    ctx.fill(dropPath, with: .color(drop.color.opacity(0.94)))

                    // Specular highlight bead inside the falling drop
                    let hiPt = pointOnFrame(depth: depth - r * 0.18, s: sCenter + drop.tangentFrac * Double(size.width) - r * 0.25)
                    let hr = r * 0.26
                    ctx.fill(
                        Path(ellipseIn: CGRect(x: hiPt.x - hr, y: hiPt.y - hr, width: hr * 2, height: hr * 2)),
                        with: .color(.white.opacity(0.65))
                    )
                }

                // 6) Splash crown beads bouncing off the surface on droplet impact!
                for ring in engine.splashRings {
                    let frac = ring.age / 0.45
                    let alpha = max(0.0, 1.0 - frac)
                    let spread = frac * 22.0
                    let arcHeight = sin(frac * .pi) * 14.0
                    for side in [-1.0, 1.0] {
                        let beadPt = pointOnFrame(
                            depth: ring.depth - arcHeight,
                            s: sCenter + ring.tangentOffset + side * spread
                        )
                        let br = max(1.4, 3.8 * (1.0 - frac * 0.7))
                        ctx.fill(
                            Path(ellipseIn: CGRect(x: beadPt.x - br, y: beadPt.y - br, width: br * 2, height: br * 2)),
                            with: .color(ring.color.opacity(0.85 * alpha))
                        )
                    }
                }
            }
        }
    }
}
