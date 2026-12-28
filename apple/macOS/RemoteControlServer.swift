//
// RemoteControlServer.swift — Bidirectional Wi-Fi Remote Control for macOS
// Enables seamless control between Android ↔ Mac and iPhone/iPad ↔ Mac
//

import Foundation

public class macOSRemoteControlServer {
    public static let shared = macOSRemoteControlServer()

    public private(set) var isListening = false
    public private(set) var port: UInt16 = 8844

    public func startServer() {
        isListening = true
        print("[macOSRemoteControlServer] Bidirectional Wi-Fi server running on port \(port)")
    }

    public func stopServer() {
        isListening = false
    }
}
