import SwiftUI
import NeerMinderShared

/// Cross-platform Google Drive bidirectional sync settings for iOS & Android.
struct GoogleDriveSyncSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var drive = GoogleDriveSyncManager.shared

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // Hero Privacy & Cross-Platform Card
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "externaldrive.badge.icloud", primaryColor: .green, size: 40, iconSize: 20)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Google Drive Sync")
                                .font(.headline.weight(.bold))
                            Text("Sync across iPhone, iPad & Android")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text(drive.isConnected ? "Connected" : "Off")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(drive.isConnected ? .green : .secondary)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background((drive.isConnected ? Color.green : Color.secondary).opacity(0.14), in: Capsule())
                    }

                    Text("Back up your hydration logs and keep everything in sync across your iPhone, iPad, and Android devices using your Google Drive. NeerMinder uses a private space reserved just for this app and can never see or access any of your other Drive files.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .padding(16)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                if drive.isConnected {
                    VStack(spacing: 0) {
                        if let email = drive.connectedEmail {
                            HStack {
                                Text("Account").font(.subheadline).foregroundStyle(.secondary)
                                Spacer()
                                Text(email).font(.subheadline.weight(.semibold))
                            }
                            .padding(.vertical, 12)
                            Divider()
                        }

                        Toggle("Auto-Sync on App Launch", isOn: $drive.isEnabled)
                            .tint(appState.accentColor)
                            .padding(.vertical, 10)

                        if let last = drive.lastSyncDate {
                            Divider()
                            HStack {
                                Text("Last Synced").font(.subheadline).foregroundStyle(.secondary)
                                Spacer()
                                Text(last.formatted(date: .abbreviated, time: .shortened))
                                    .font(.caption.weight(.medium))
                                    .foregroundStyle(.secondary)
                            }
                            .padding(.vertical, 12)
                        }
                    }
                    .padding(.horizontal, 16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                    Button {
                        Task { await drive.syncNow(using: appState) }
                    } label: {
                        HStack {
                            if drive.isSyncing {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: "arrow.triangle.2.circlepath")
                            }
                            Text(drive.isSyncing ? "Syncing..." : "Sync Now")
                        }
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(appState.accentColor.gradient, in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .disabled(drive.isSyncing)

                    Button(role: .destructive) {
                        drive.signOut()
                    } label: {
                        Text("Disconnect Google Drive")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                    }
                } else {
                    Button {
                        Task { await drive.signInAndSync(using: appState) }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "person.badge.key.fill")
                            Text("Sign in with Google")
                        }
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(appState.accentColor.gradient, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }

                if let msg = drive.statusMessage {
                    Text(msg)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Google Drive Sync")
        .navigationBarTitleDisplayMode(.inline)
    }
}
