import Foundation
import CoreMotion
import Observation
#if canImport(UIKit)
import UIKit
#endif

/// 60Hz CoreMotion sensor bridge exposing a smooth, orientation-aware, normalized 360°
/// 2D screen-space gravity unit vector `(gravityX, gravityY)` plus deadzoned linear slosh
/// acceleration `(userAccelX, userAccelY)`.
///
/// Coordinate convention (SwiftUI screen space, `+X` right, `+Y` down):
/// - Upright:      `(0, +1)` (down toward feet)
/// - Tilted right: `(+1, 0)` (pools on right side)
/// - Tilted left:  `(-1, 0)` (pools on left side)
/// - Upside down:  `(0, -1)` (pours up into head/shoulders)
@MainActor
@Observable
final class MotionTiltManager {
    private let motionManager = CMMotionManager()

    /// Legacy scalar tilt angle in radians (used by calm wave fallback).
    var tiltAngle: Double = 0.0

    /// Full 360° normalized 2D screen-space gravity unit vector.
    var gravityX: Double = 0.0
    var gravityY: Double = 1.0

    /// Filtered & deadzoned inertial slosh acceleration in screen space.
    var userAccelX: Double = 0.0
    var userAccelY: Double = 0.0

    /// Transient splash impulse (0...1) triggered when logging a drink.
    var splashEnergy: Double = 0.0

    private var decayTask: Task<Void, Never>?

    func start(enabled: Bool) {
        guard enabled, motionManager.isDeviceMotionAvailable else {
            resetToUpright()
            return
        }
        guard !motionManager.isDeviceMotionActive else { return }
        motionManager.deviceMotionUpdateInterval = 1.0 / 60.0
        motionManager.startDeviceMotionUpdates(to: .main) { [weak self] motion, _ in
            guard let motion else { return }
            MainActor.assumeIsolated {
                self?.processMotion(motion)
            }
        }
    }

    private func processMotion(_ motion: CMDeviceMotion) {
        // 1. Transform CoreMotion hardware axes into active screen orientation (+X right, +Y down)
        let (screenGx, screenGy) = mapToScreenSpace(
            hwX: motion.gravity.x,
            hwY: motion.gravity.y
        )
        let (screenAx, screenAy) = mapToScreenSpace(
            hwX: motion.userAcceleration.x,
            hwY: motion.userAcceleration.y
        )

        // 2. Project gravity onto the 2D screen plane and normalize so holding the phone
        //    at a natural 30°-60° viewing angle still provides full-strength 360° tilt!
        let planarMag = hypot(screenGx, screenGy)
        if planarMag >= 0.14 {
            let unitGx = screenGx / planarMag
            let unitGy = screenGy / planarMag

            // Smooth low-pass filter on unit vector, then re-normalize to stay strictly on the unit circle
            let blend = 0.24
            let fx = gravityX * (1.0 - blend) + unitGx * blend
            let fy = gravityY * (1.0 - blend) + unitGy * blend
            let fMag = hypot(fx, fy)
            if fMag > 0.001 {
                gravityX = fx / fMag
                gravityY = fy / fMag
            } else {
                // Exact 180° flip across origin: nudge perpendicular to take a clean arc
                gravityX = unitGx
                gravityY = unitGy
            }
        } else if planarMag < 0.05 {
            // Laid completely flat on a surface: gently relax toward upright without noisy spinning
            let fx = gravityX * 0.96
            let fy = gravityY * 0.96 + 0.04
            let fMag = hypot(fx, fy)
            if fMag > 0.001 {
                gravityX = fx / fMag
                gravityY = fy / fMag
            }
        }

        // 3. Inertial slosh acceleration (opposite to device acceleration) with noise deadzone
        //    so natural hand micro-tremors never vibrate the water surface.
        let rawInertialX = -screenAx
        let rawInertialY = -screenAy
        let accelMag = hypot(rawInertialX, rawInertialY)
        let deadzone = 0.08
        let targetAx: Double
        let targetAy: Double
        if accelMag > deadzone {
            let scaled = min(1.6, accelMag - deadzone) / accelMag
            targetAx = rawInertialX * scaled
            targetAy = rawInertialY * scaled
        } else {
            targetAx = 0.0
            targetAy = 0.0
        }
        userAccelX = userAccelX * 0.70 + targetAx * 0.30
        userAccelY = userAccelY * 0.70 + targetAy * 0.30

        // 4. Legacy scalar tilt angle
        let rawAngle = atan2(gravityX, max(0.2, gravityY))
        tiltAngle = tiltAngle * 0.82 + max(-0.85, min(0.85, rawAngle)) * 0.18
    }

    private func mapToScreenSpace(hwX: Double, hwY: Double) -> (Double, Double) {
        #if os(iOS)
        let orientation = activeInterfaceOrientation()
        switch orientation {
        case .portraitUpsideDown:
            return (-hwX, hwY)
        case .landscapeLeft:
            // Home indicator on left, hardware top on right
            return (hwY, hwX)
        case .landscapeRight:
            // Home indicator on right, hardware top on left
            return (-hwY, -hwX)
        default:
            // Standard portrait: hardware +X is screen right, hardware -Y is screen down
            return (hwX, -hwY)
        }
        #else
        return (hwX, -hwY)
        #endif
    }

    #if os(iOS)
    private func activeInterfaceOrientation() -> UIInterfaceOrientation {
        for scene in UIApplication.shared.connectedScenes {
            if let windowScene = scene as? UIWindowScene,
               windowScene.activationState == .foregroundActive {
                return windowScene.effectiveGeometry.interfaceOrientation
            }
        }
        if let windowScene = UIApplication.shared.connectedScenes.first as? UIWindowScene {
            return windowScene.effectiveGeometry.interfaceOrientation
        }
        return .portrait
    }
    #endif

    func stop() {
        if motionManager.isDeviceMotionActive {
            motionManager.stopDeviceMotionUpdates()
        }
        decayTask?.cancel()
        resetToUpright()
    }

    func triggerSplash() {
        splashEnergy = 1.0
        decayTask?.cancel()
        decayTask = Task { @MainActor [weak self] in
            while let self, !Task.isCancelled, self.splashEnergy >= 0.02 {
                try? await Task.sleep(for: .milliseconds(33))
                self.splashEnergy *= 0.90
            }
            self?.splashEnergy = 0.0
        }
    }

    private func resetToUpright() {
        tiltAngle = 0.0
        gravityX = 0.0
        gravityY = 1.0
        userAccelX = 0.0
        userAccelY = 0.0
    }
}
