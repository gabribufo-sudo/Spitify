//
// SpitifyApp.swift — Spitify iOS & iPadOS (3D Ultra-Liquid Glass)
//

import SwiftUI

@main
struct SpitifyApp: App {
    @StateObject private var remoteControl = RemoteControlManager.shared
    @StateObject private var audioEngine = NativeAudioEngine.shared

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(remoteControl)
                .environmentObject(audioEngine)
                .preferredColorScheme(.dark)
        }
    }
}
