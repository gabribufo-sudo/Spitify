//
// RemoteControl.swift — Bidirectional Remote Control Client for iOS/iPadOS ↔ Mac & Windows
//

import Foundation

class RemoteControlManager: ObservableObject {
    static let shared = RemoteControlManager()

    @Published var isConnected = false
    @Published var connectedDeviceName = "MacBook Pro"

    func toggleConnection() {
        isConnected.toggle()
        if isConnected {
            connectedDeviceName = "Spitify Desktop (Mac/Windows)"
        }
    }
}
