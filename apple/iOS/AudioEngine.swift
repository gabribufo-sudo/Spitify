//
// AudioEngine.swift — Core Audio & DSP Engine for Spitify iOS/iPadOS
//

import Foundation

class NativeAudioEngine: ObservableObject {
    static let shared = NativeAudioEngine()

    @Published var isPlaying = false
    @Published var currentBpm: Double = 120.0
    @Published var isMetronomeRunning = false
    @Published var eqBands: [Double] = Array(repeating: 0.0, count: 15)

    func setBpm(_ bpm: Double) {
        self.currentBpm = min(max(bpm, 20.0), 800.0)
    }

    func setBandGain(bandIndex: Int, gainDb: Double) {
        guard bandIndex >= 0 && bandIndex < 15 else { return }
        eqBands[bandIndex] = gainDb
    }
}
