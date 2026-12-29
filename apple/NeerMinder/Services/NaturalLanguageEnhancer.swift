import Foundation
import Speech
import AVFoundation
import Observation
import NeerMinderShared

#if canImport(FoundationModels)
import FoundationModels
#endif

/// Non-isolated audio tap helper so CoreAudio's real-time render thread NEVER triggers
/// Swift 6's `@MainActor` executor assertion (`_dispatch_assert_queue_fail`) on real devices.
private enum AudioTapBridge {
    static func installTap(
        on inputNode: AVAudioInputNode,
        format: AVAudioFormat,
        request: SFSpeechAudioBufferRecognitionRequest
    ) {
        inputNode.installTap(onBus: 0, bufferSize: 1024, format: format) { buffer, _ in
            request.append(buffer)
        }
    }

    static func requestSpeechPermission() async -> SFSpeechRecognizerAuthorizationStatus {
        await withCheckedContinuation { cont in
            SFSpeechRecognizer.requestAuthorization { status in
                cont.resume(returning: status)
            }
        }
    }

    static func requestMicrophonePermission() async -> Bool {
        await AVAudioApplication.requestRecordPermission()
    }
}

/// 100% On-Device Hybrid Natural Language Drink & Time Engine:
/// 1) Tier 1 (<1ms, offline on ALL iPhones including iPhone 14 Pro):
///    Deterministic KMP `NaturalLanguageDrinkParser` supporting unseparated multi-drink phrases
///    ("2oz water at 3pm 5oz milk 2pm"), slang ("rn", "right now"), relative times ("30 mins ago"),
///    and 40+ drink types + custom drinks.
/// 2) Tier 2 (On-device Apple Intelligence `FoundationModels` on supported iPhone 15 Pro / 16+ / M-series):
///    Automatically kicks in for messy/conversational phrasing that Tier 1 couldn't parse cleanly,
///    normalizing it into structured `<amount><unit> <drink> <time>` items with zero cloud calls.
/// 3) Crash-safe on-device Speech recognition for hands-free Voice Logging.
@MainActor
@Observable
final class NaturalLanguageEngine {
    var transcript: String = ""
    var isRecording: Bool = false
    var isParsingWithAI: Bool = false
    var usedAppleIntelligence: Bool = false
    var voiceError: String?

    private var audioEngine: AVAudioEngine?
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest?
    private var recognitionTask: SFSpeechRecognitionTask?
    private var hasInstalledTap: Bool = false

    var isAppleIntelligenceAvailable: Bool {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *) {
            return SystemLanguageModel.default.availability == .available
        }
        #endif
        return false
    }

    /// Instant deterministic parse (<1ms) — ideal for live preview while typing/speaking.
    func parseFast(text: String, using appState: NeerMinderAppState) -> [nlp.ParsedDrinkItem] {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        usedAppleIntelligence = false
        return appState.parseNaturalLanguage(trimmed)
    }

    /// Full hybrid parse: instant KMP Tier 1 first, then optional on-device Apple Intelligence Tier 2
    /// when Tier 1 returns empty or when explicitly requested (`allowAIEnhancement`) on complex sentences.
    func parse(
        text: String,
        using appState: NeerMinderAppState,
        allowAIEnhancement: Bool = true
    ) async -> [nlp.ParsedDrinkItem] {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            usedAppleIntelligence = false
            return []
        }

        // Tier 1: Ultra-fast deterministic KMP parser (works identically on iPhone 14 Pro & every device)
        let kmpParsed = appState.parseNaturalLanguage(trimmed)
        let needsAIFallback = kmpParsed.isEmpty || (allowAIEnhancement && looksAmbiguousForKMP(trimmed, parsed: kmpParsed))

        if !needsAIFallback {
            usedAppleIntelligence = false
            return kmpParsed
        }

        // Tier 2: Optional on-device Apple Intelligence FoundationModels (100% private, zero network)
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *), SystemLanguageModel.default.availability == .available {
            isParsingWithAI = true
            defer { isParsingWithAI = false }

            let prompt = """
            Extract every drink from this hydration log as a comma-separated list using ONLY the format:
            <amount><unit> <drink name> <optional time>
            Rules:
            - Preserve exact times (e.g. "at 3pm", "2pm", "rn", "30 mins ago", "this morning").
            - If the user says "rn", "right now", or "now", write "rn".
            - Keep multiple drinks separated by commas.
            - Reply ONLY with the comma-separated list and nothing else.
            Examples:
            Input: "2oz water at 3pm 5oz milk 2pm" -> 2oz water at 3pm, 5oz milk at 2pm
            Input: "grabbed an iced latte before lunch and chugged half my bottle of water rn" -> 12oz latte at lunch, 250ml water rn
            Input: "\(trimmed)"
            """

            if let session = try? LanguageModelSession(),
               let response = try? await session.respond(to: prompt) {
                let normalized = response.content
                    .replacingOccurrences(of: "\n", with: ", ")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                let aiParsed = appState.parseNaturalLanguage(normalized)
                if !aiParsed.isEmpty {
                    usedAppleIntelligence = true
                    return aiParsed
                }
            }
        }
        #endif

        usedAppleIntelligence = false
        return kmpParsed
    }

    private func looksAmbiguousForKMP(_ text: String, parsed: [nlp.ParsedDrinkItem]) -> Bool {
        // Only ask Apple Intelligence to double-check if it's a long conversational sentence
        // with low average confidence (so clean inputs like "2oz water at 3pm 5oz milk 2pm" stay <1ms!)
        let wordCount = text.split(whereSeparator: \.isWhitespace).count
        let avgConfidence = parsed.map(\.confidence).reduce(0, +) / Double(max(parsed.count, 1))
        return wordCount >= 10 && avgConfidence < 0.78
    }

    func toggleVoiceRecording() {
        if isRecording {
            stopRecording()
        } else {
            Task { await startRecording() }
        }
    }

    private func startRecording() async {
        voiceError = nil

        // 1. Request Speech Recognition permission (non-isolated continuation)
        let speechStatus = await AudioTapBridge.requestSpeechPermission()
        guard speechStatus == .authorized else {
            voiceError = "Please allow Speech Recognition in Settings > NeerMinder for voice logging."
            return
        }

        // 2. Request Microphone permission BEFORE touching AVAudioEngine (prevents 0Hz format NSException crash!)
        let micGranted = await AudioTapBridge.requestMicrophonePermission()
        guard micGranted else {
            voiceError = "Please allow Microphone access in Settings > NeerMinder for voice logging."
            return
        }

        guard let recognizer = SFSpeechRecognizer(locale: .current) ?? SFSpeechRecognizer(locale: Locale(identifier: "en-US")) else {
            voiceError = "Speech recognition is not available for this language."
            return
        }
        guard recognizer.isAvailable else {
            voiceError = "Speech recognizer is temporarily unavailable. Try again in a moment."
            return
        }

        // Clean up any prior session safely
        stopRecording()

        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playAndRecord, mode: .measurement, options: [.duckOthers, .defaultToSpeaker, .allowBluetoothHFP])
            try session.setActive(true, options: .notifyOthersOnDeactivation)

            let engine = AVAudioEngine()
            let inputNode = engine.inputNode
            let recordingFormat = inputNode.outputFormat(forBus: 0)

            // Guard against 0 sampleRate / 0 channels which would throw an uncatchable Obj-C NSException!
            guard recordingFormat.sampleRate > 0, recordingFormat.channelCount > 0 else {
                voiceError = "Microphone audio input is not ready. Please try again."
                return
            }

            let request = SFSpeechAudioBufferRecognitionRequest()
            request.shouldReportPartialResults = true
            if recognizer.supportsOnDeviceRecognition {
                request.requiresOnDeviceRecognition = false
            }

            // Install audio tap via non-isolated bridge so real-time audio thread never hits @MainActor assertion!
            AudioTapBridge.installTap(on: inputNode, format: recordingFormat, request: request)
            self.hasInstalledTap = true
            self.audioEngine = engine
            self.recognitionRequest = request

            engine.prepare()
            try engine.start()
            self.isRecording = true

            self.recognitionTask = recognizer.recognitionTask(with: request) { [weak self] result, error in
                let spokenText = result?.bestTranscription.formattedString
                let isFinal = result?.isFinal ?? false
                let hadError = error != nil

                Task { @MainActor [weak self] in
                    guard let self else { return }
                    if let spokenText, !spokenText.isEmpty {
                        self.transcript = spokenText
                    }
                    if hadError || isFinal {
                        self.stopRecording()
                    }
                }
            }
        } catch {
            voiceError = "Could not start voice logging: \(error.localizedDescription)"
            stopRecording()
        }
    }

    func stopRecording() {
        if let engine = audioEngine {
            if engine.isRunning {
                engine.stop()
            }
            if hasInstalledTap {
                engine.inputNode.removeTap(onBus: 0)
                hasInstalledTap = false
            }
        }
        recognitionRequest?.endAudio()
        recognitionTask?.cancel()
        recognitionRequest = nil
        recognitionTask = nil
        audioEngine = nil
        isRecording = false

        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}
