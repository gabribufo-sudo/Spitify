//
// ContentView.swift — Main 3D Ultra-Liquid Glass UI for iPhone & iPad
// Aligned 100% with Spitify Android app (`app/`)
//

import SwiftUI

enum HomeTab: String, CaseIterable, Identifiable {
    case tutti = "Tutti"
    case musica = "Musica"
    case podcast = "Podcast"
    case amici = "Amici"
    case wrapped = "Wrapped"

    var id: String { rawValue }
}

struct ContentView: View {
    @State private var selectedTab: HomeTab = .tutti
    @State private var showEqualizer = false
    @State private var showMetronome = false
    @State private var showWrappedParty = false
    @State private var showRemoteControl = false
    @State private var showSyncBackup = false

    @EnvironmentObject private var remoteControl: RemoteControlManager
    @EnvironmentObject private var audioEngine: NativeAudioEngine

    var body: some View {
        ZStack {
            // Dark Crimson Radial Glow Background (1:1 Spitify Liquid Glass)
            Color(red: 0.08, green: 0.06, blue: 0.06)
                .ignoresSafeArea()

            RadialGradient(
                gradient: Gradient(colors: [
                    Color(red: 0.62, green: 0.28, blue: 0.28).opacity(0.22),
                    Color.clear
                ]),
                center: .topLeading,
                startRadius: 0,
                endRadius: 500
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {
                // Top Liquid Glass Header
                headerView

                // Main Section Switcher
                ScrollView {
                    VStack(spacing: 20) {
                        switch selectedTab {
                        case .tutti:
                            tuttiSection
                        case .musica:
                            musicaSection
                        case .podcast:
                            podcastSection
                        case .amici:
                            amiciSection
                        case .wrapped:
                            wrappedSection
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 100)
                }
            }

            // Floating Mini-Player & Remote Dock
            VStack {
                Spacer()
                miniPlayerDock
                    .padding(.horizontal, 16)
                    .padding(.bottom, 12)
            }
        }
        .sheet(isPresented: $showEqualizer) {
            EqualizerView()
        }
        .sheet(isPresented: $showMetronome) {
            MetronomeView()
        }
        .sheet(isPresented: $showWrappedParty) {
            WrappedPartyView()
        }
        .sheet(isPresented: $showRemoteControl) {
            RemoteControlView()
        }
        .sheet(isPresented: $showSyncBackup) {
            SyncBackupView()
        }
        .onAppear {
            checkAppleUpdates()
        }
    }

    private func checkAppleUpdates() {
        guard let url = URL(string: "https://spitify-website.vercel.app/manifest.json") else { return }
        URLSession.shared.dataTask(with: url) { data, _, _ in
            guard let data = data,
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let remoteVersion = json["version"] as? String else { return }
            let currentVersion = "5.9.6"
            if isNewerVersion(remoteVersion, currentVersion) {
                DispatchQueue.main.async {
                    showUpdateAlert = true
                }
            }
        }.resume()
    }

    private func isNewerVersion(_ remote: String, _ current: String) -> Bool {
        let rParts = remote.replacingOccurrences(of: "v", with: "").split(separator: ".").compactMap { Int($0) }
        let cParts = current.replacingOccurrences(of: "v", with: "").split(separator: ".").compactMap { Int($0) }
        for i in 0..<max(rParts.count, cParts.count) {
            let r = i < rParts.count ? rParts[i] : 0
            let c = i < cParts.count ? cParts[i] : 0
            if r > c { return true }
            if r < c { return false }
        }
        return false
    }

    // MARK: - Header
    private var headerView: some View {
        VStack(spacing: 12) {
            HStack {
                // Spitify Official 5-Bar Mark
                SpitifyLogoMark()
                    .frame(width: 32, height: 32)

                Text("Spitify")
                    .font(.system(size: 22, weight: .bold, design: .rounded))
                    .foregroundColor(.white)

                Spacer()

                // Quick Action Pill Buttons
                HStack(spacing: 10) {
                    Button(action: { showMetronome = true }) {
                        Image(systemName: "metronome.fill")
                            .foregroundColor(Color(red: 0.91, green: 0.72, blue: 0.70))
                    }
                    .buttonStyle(LiquidGlassButtonStyle())

                    Button(action: { showEqualizer = true }) {
                        Image(systemName: "slider.horizontal.3")
                            .foregroundColor(Color(red: 0.91, green: 0.72, blue: 0.70))
                    }
                    .buttonStyle(LiquidGlassButtonStyle())

                    Button(action: { showRemoteControl = true }) {
                        Image(systemName: remoteControl.isConnected ? "wifi" : "arrow.triangle.2.circlepath")
                            .foregroundColor(remoteControl.isConnected ? Color(red: 0.06, green: 0.73, blue: 0.51) : .white)
                    }
                    .buttonStyle(LiquidGlassButtonStyle())
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)

            // Home Sub-Pills Filter (`Tutti | Musica | Podcast | Amici | Wrapped`)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(HomeTab.allCases) { tab in
                        Button(action: { selectedTab = tab }) {
                            Text(tab.rawValue)
                                .font(.system(size: 14, weight: .semibold))
                                .padding(.horizontal, 16)
                                .padding(.vertical, 8)
                                .background(
                                    selectedTab == tab ?
                                    Color(red: 0.36, green: 0.16, blue: 0.16) :
                                    Color.white.opacity(0.08)
                                )
                                .foregroundColor(selectedTab == tab ? .white : Color.white.opacity(0.7))
                                .clipShape(Capsule())
                                .overlay(
                                    Capsule()
                                        .stroke(Color.white.opacity(selectedTab == tab ? 0.3 : 0.1), lineWidth: 1)
                                )
                        }
                    }
                }
                .padding(.horizontal, 16)
            }
        }
        .padding(.bottom, 8)
        .background(
            Color.black.opacity(0.4)
                .background(.ultraThinMaterial)
        )
    }

    // MARK: - Sections
    private var tuttiSection: some View {
        VStack(spacing: 16) {
            // Wrapped Party Feature Card
            Button(action: { showWrappedParty = true }) {
                HStack(spacing: 16) {
                    ZStack {
                        Circle()
                            .fill(LinearGradient(colors: [.purple, .blue], startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 54, height: 54)
                        Image(systemName: "award.fill")
                            .font(.system(size: 24))
                            .foregroundColor(.yellow)
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Wrapped Party 2026")
                            .font(.headline)
                            .foregroundColor(.white)
                        Text("Medaglie sul nastro viola-blu e classifica amici")
                            .font(.subheadline)
                            .foregroundColor(.gray)
                    }
                    Spacer()
                    Image(systemName: "chevron.right")
                        .foregroundColor(.gray)
                }
                .padding(16)
                .background(LiquidGlassCardBackground())
            }

            // Synchronized Centered Lyrics Preview Card
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Image(systemName: "quote.bubble.fill")
                        .foregroundColor(Color(red: 0.06, green: 0.73, blue: 0.51))
                    Text("Testi Sincronizzati (Centrati riga per riga)")
                        .font(.headline)
                        .foregroundColor(.white)
                }

                VStack(spacing: 8) {
                    Text("♪ Non ho mai cercato altro se non te ♪")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(Color(red: 0.91, green: 0.72, blue: 0.70))
                        .multilineTextAlignment(.center)
                    Text("Come un fiume che scorre verso il mare")
                        .font(.system(size: 14))
                        .foregroundColor(.gray)
                        .multilineTextAlignment(.center)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
            }
            .padding(16)
            .background(LiquidGlassCardBackground())

            // Accounts & Backup Card
            Button(action: { showSyncBackup = true }) {
                HStack {
                    Image(systemName: "person.crop.circle.badge.checkmark")
                        .font(.title2)
                        .foregroundColor(Color(red: 0.91, green: 0.72, blue: 0.70))
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Sincronizzazione Account & Backup")
                            .font(.headline)
                            .foregroundColor(.white)
                        Text("YouTube Music • Spotify • ListenBrainz")
                            .font(.caption)
                            .foregroundColor(.gray)
                    }
                    Spacer()
                    Image(systemName: "cloud.fill")
                        .foregroundColor(Color(red: 0.06, green: 0.73, blue: 0.51))
                }
                .padding(16)
                .background(LiquidGlassCardBackground())
            }
        }
    }

    private var musicaSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Musica in Alta Fedeltà")
                .font(.title3.bold())
                .foregroundColor(.white)
            Text("Motore Audio C++/Oboe bit-perfect, transizioni Automix e profili AutoEQ 15 bande.")
                .foregroundColor(.gray)
        }
        .padding(16)
        .background(LiquidGlassCardBackground())
    }

    private var podcastSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Podcast & Show")
                .font(.title3.bold())
                .foregroundColor(.white)
            Text("Episodi completi con velocizzazione audio e capitoli sincronizzati.")
                .foregroundColor(.gray)
        }
        .padding(16)
        .background(LiquidGlassCardBackground())
    }

    private var amiciSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("Stanze Multi-Jam & Amici")
                    .font(.title3.bold())
                    .foregroundColor(.white)
                Spacer()
                Text("LIVE")
                    .font(.caption.bold())
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Color.green)
                    .foregroundColor(.black)
                    .clipShape(Capsule())
            }
            Text("Ascolta musica in tempo reale con i tuoi amici su iPhone, iPad, Android, Windows e Mac.")
                .foregroundColor(.gray)
        }
        .padding(16)
        .background(LiquidGlassCardBackground())
    }

    private var wrappedSection: some View {
        WrappedPartyView()
    }

    // MARK: - Mini Player
    private var miniPlayerDock: some View {
        HStack(spacing: 12) {
            RoundedRectangle(cornerRadius: 8)
                .fill(LinearGradient(colors: [.red, .purple], startPoint: .topLeading, endPoint: .bottomTrailing))
                .frame(width: 44, height: 44)
                .overlay(
                    Image(systemName: "music.note")
                        .foregroundColor(.white)
                )

            VStack(alignment: .leading, spacing: 2) {
                Text("Spitify Bit-Perfect Audio Engine")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Text("15 Bande EQ • 800 BPM Metronomo • Remote Active")
                    .font(.system(size: 11))
                    .foregroundColor(.gray)
                    .lineLimit(1)
            }

            Spacer()

            Button(action: {}) {
                Image(systemName: "play.fill")
                    .foregroundColor(.white)
                    .padding(10)
                    .background(Circle().fill(Color.white.opacity(0.15)))
            }
        }
        .padding(10)
        .background(
            Capsule()
                .fill(Color(red: 0.18, green: 0.14, blue: 0.14).opacity(0.85))
                .background(.ultraThinMaterial)
        )
        .overlay(
            Capsule()
                .stroke(Color.white.opacity(0.2), lineWidth: 1)
        )
        .shadow(color: .black.opacity(0.5), radius: 16, x: 0, y: 8)
    }
}

// MARK: - Subviews & Supporting Models
struct SpitifyLogoMark: View {
    var body: some View {
        HStack(spacing: 3) {
            RoundedRectangle(cornerRadius: 2).frame(width: 4, height: 14)
            RoundedRectangle(cornerRadius: 2).frame(width: 4, height: 24)
            RoundedRectangle(cornerRadius: 2).frame(width: 4, height: 32)
            RoundedRectangle(cornerRadius: 2).frame(width: 4, height: 24)
            RoundedRectangle(cornerRadius: 2).frame(width: 4, height: 14)
        }
        .foregroundColor(Color(red: 0.06, green: 0.73, blue: 0.51))
    }
}

struct LiquidGlassButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .padding(10)
            .background(Circle().fill(Color.white.opacity(configuration.isPressed ? 0.2 : 0.08)))
            .overlay(Circle().stroke(Color.white.opacity(0.15), lineWidth: 1))
    }
}

struct LiquidGlassCardBackground: View {
    var body: some View {
        RoundedRectangle(cornerRadius: 22)
            .fill(LinearGradient(
                colors: [Color(red: 0.22, green: 0.17, blue: 0.17).opacity(0.78), Color(red: 0.12, green: 0.09, blue: 0.09).opacity(0.88)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            ))
            .background(.ultraThinMaterial)
            .overlay(
                RoundedRectangle(cornerRadius: 22)
                    .stroke(Color.white.opacity(0.15), lineWidth: 1)
            )
    }
}

// MARK: - Modal Screens (Metronome, EQ, Wrapped Party, Remote, Sync)
struct MetronomeView: View {
    @State private var bpm: Double = 120
    @State private var subdivision: String = "1/4"
    @State private var isRunning = false

    let subdivisions = ["1/4", "1/8", "3/8", "1/16"]

    var body: some View {
        VStack(spacing: 24) {
            Text("Metronomo Manuale di Precisione")
                .font(.title2.bold())
                .foregroundColor(.white)

            Text("\(Int(bpm)) BPM")
                .font(.system(size: 64, weight: .bold, design: .monospaced))
                .foregroundColor(Color(red: 0.91, green: 0.72, blue: 0.70))

            Slider(value: $bpm, in: 20...800, step: 1)
                .accentColor(Color(red: 0.91, green: 0.72, blue: 0.70))
                .padding(.horizontal)

            Picker("Suddivisione", selection: $subdivision) {
                ForEach(subdivisions, id: \.self) { sub in
                    Text(sub).tag(sub)
                }
            }
            .pickerStyle(SegmentedPickerStyle())
            .padding(.horizontal)

            Button(action: { isRunning.toggle() }) {
                Text(isRunning ? "PAUSA" : "AVVIA METRONOMO")
                    .font(.headline)
                    .foregroundColor(isRunning ? .black : .white)
                    .padding()
                    .frame(maxWidth: .infinity)
                    .background(isRunning ? Color.green : Color(red: 0.36, green: 0.16, blue: 0.16))
                    .cornerRadius(16)
            }
            .padding(.horizontal)
        }
        .padding()
        .background(Color(red: 0.1, green: 0.08, blue: 0.08).ignoresSafeArea())
    }
}

struct EqualizerView: View {
    @State private var bands: [Double] = Array(repeating: 0.0, count: 15)

    var body: some View {
        VStack(spacing: 16) {
            Text("Equalizzatore a 15 Bande")
                .font(.title2.bold())
                .foregroundColor(.white)

            ScrollView(.horizontal) {
                HStack(spacing: 12) {
                    ForEach(0..<15, id: \.self) { i in
                        VStack {
                            Text("\(i + 1)")
                                .font(.caption)
                                .foregroundColor(.gray)
                            Slider(value: $bands[i], in: -12...12)
                                .rotationEffect(.degrees(-90))
                                .frame(width: 30, height: 180)
                        }
                    }
                }
                .padding()
            }
        }
        .padding()
        .background(Color(red: 0.1, green: 0.08, blue: 0.08).ignoresSafeArea())
    }
}

struct WrappedPartyView: View {
    var body: some View {
        VStack(spacing: 20) {
            ZStack {
                Rectangle()
                    .fill(LinearGradient(colors: [.purple, .blue], startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(height: 120)
                    .cornerRadius(20)

                VStack {
                    Image(systemName: "award.fill")
                        .font(.system(size: 40))
                        .foregroundColor(.yellow)
                    Text("Wrapped Party 2026")
                        .font(.title.bold())
                        .foregroundColor(.white)
                }
            }

            Text("Medaglie appese al nastro viola-blu")
                .font(.headline)
                .foregroundColor(.gray)

            VStack(spacing: 12) {
                HStack {
                    Text("🥇 1° Posto — Top Listener")
                        .foregroundColor(.white)
                    Spacer()
                    Text("142.500 Minuti")
                        .foregroundColor(.yellow)
                }
                Divider()
                HStack {
                    Text("🥈 2° Posto — Audiofilo Pro")
                        .foregroundColor(.white)
                    Spacer()
                    Text("98.200 Minuti")
                        .foregroundColor(.gray)
                }
            }
            .padding()
            .background(LiquidGlassCardBackground())
        }
        .padding()
        .background(Color(red: 0.08, green: 0.06, blue: 0.06).ignoresSafeArea())
    }
}

struct RemoteControlView: View {
    @EnvironmentObject var remoteControl: RemoteControlManager

    var body: some View {
        VStack(spacing: 20) {
            Image(systemName: "laptopcomputer.and.iphone")
                .font(.system(size: 50))
                .foregroundColor(Color(red: 0.91, green: 0.72, blue: 0.70))

            Text("Controllo Remoto Bidirezionale")
                .font(.title2.bold())
                .foregroundColor(.white)

            Text("Controlla la riproduzione in Wi-Fi tra iPhone/iPad ↔ Mac e Windows")
                .multilineTextAlignment(.center)
                .foregroundColor(.gray)

            Button(action: { remoteControl.toggleConnection() }) {
                Text(remoteControl.isConnected ? "DISCONNETTI DA MAC/PC" : "CONNETTI A MAC / PC")
                    .font(.headline)
                    .foregroundColor(.white)
                    .padding()
                    .frame(maxWidth: .infinity)
                    .background(remoteControl.isConnected ? Color.red : Color(red: 0.06, green: 0.73, blue: 0.51))
                    .cornerRadius(16)
            }
        }
        .padding()
        .background(Color(red: 0.1, green: 0.08, blue: 0.08).ignoresSafeArea())
    }
}

struct SyncBackupView: View {
    var body: some View {
        VStack(spacing: 16) {
            Text("Account & Backup Automatico")
                .font(.title2.bold())
                .foregroundColor(.white)

            HStack(spacing: 16) {
                Image(systemName: "person.crop.circle.fill")
                    .font(.system(size: 40))
                    .foregroundColor(.green)
                VStack(alignment: .leading) {
                    Text("Utente Spitify Verificato")
                        .font(.headline)
                        .foregroundColor(.white)
                    Text("Foto profilo reale collegata • Backup attivo")
                        .font(.caption)
                        .foregroundColor(.gray)
                }
            }
            .padding()
            .background(LiquidGlassCardBackground())
        }
        .padding()
        .background(Color(red: 0.1, green: 0.08, blue: 0.08).ignoresSafeArea())
    }
}
