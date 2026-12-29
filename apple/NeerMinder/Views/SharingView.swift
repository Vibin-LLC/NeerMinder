import SwiftUI
import CloudKit
import NeerMinderShared

struct IdentifiableShare: Identifiable {
    let id = UUID()
    let share: CKShare
}

/// Friendly iOS social hydration sharing tab with live CloudKit Friend Nudge & Cheer reactions.
struct SharingView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.colorScheme) private var colorScheme
    @State private var sharing = CloudKitSharingManager.shared
    @State private var presentingShare: IdentifiableShare?
    @State private var progressReveal: Double = {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains(where: { $0.hasPrefix("--screenshot-screen=") }) ? 1.0 : 0.0
        #else
        0.0
        #endif
    }()

    private var summary: model.DailyHydrationSummary { appState.snapshot.todaySummary }
    private var profile: model.UserProfile { appState.snapshot.profile }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack(alignment: .bottom) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Stay hydrated together 💧")
                                .font(.title3.weight(.bold))
                            Text("Cheer friends on or nudge them to drink water.")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text("Today")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                    }

                    // Incoming Nudges & Cheers from Friends
                    if !sharing.incomingReactions.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("Recent Nudges & Cheers")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.secondary)

                            ForEach(sharing.incomingReactions) { reaction in
                                HStack(spacing: 12) {
                                    Text(reaction.kind.emoji)
                                        .font(.title2)
                                        .frame(width: 40, height: 40)
                                        .background(
                                            (reaction.kind == .nudge ? appState.accentColor : Color.orange).opacity(0.16),
                                            in: Circle()
                                        )

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(reaction.message)
                                            .font(.subheadline.weight(.semibold))
                                        Text(reaction.createdAt, style: .relative)
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Button {
                                        Task { await sharing.dismissReaction(reaction) }
                                    } label: {
                                        Image(systemName: "xmark.circle.fill")
                                            .foregroundStyle(.secondary)
                                    }
                                    .buttonStyle(.plain)
                                }
                                .padding(14)
                                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                            }
                        }
                    }

                    // My Live Preview Card
                    HStack(spacing: 16) {
                        StaticCharacterFillView(
                            progress: summary.progressRatio * progressReveal,
                            characterId: profile.selectedCharacterId,
                            style: profile.homeDisplayStyle,
                            silhouette: profile.silhouetteVariant,
                            fillColor: appState.accentColor,
                            outlineColor: colorScheme == .dark ? .white.opacity(0.8) : Color(red: 0.22, green: 0.29, blue: 0.38),
                            backingColor: colorScheme == .dark ? .white.opacity(0.08) : .black.opacity(0.05)
                        )
                        .frame(width: 58, height: 112)

                        VStack(alignment: .leading, spacing: 8) {
                            Text("\(profile.displayName) (Me)")
                                .font(.headline)
                            Text("\(appState.formatVolume(summary.totalEffectiveHydrationMl * progressReveal)) • \(Int((Double(summary.progressPercent) * progressReveal).rounded()))%")
                                .font(.subheadline.weight(.semibold).monospacedDigit())
                                .contentTransition(.numericText())

                            GeometryReader { geo in
                                let ratio = min(1.0, max(0.0, summary.progressRatio * progressReveal))
                                ZStack(alignment: .leading) {
                                    Capsule().fill(Color.primary.opacity(0.08))
                                    Capsule()
                                        .fill(appState.accentColor.gradient)
                                        .frame(width: ratio > 0.004 ? max(8, geo.size.width * ratio) : 0)
                                }
                            }
                            .frame(height: 8)

                            Text("Remaining: \(appState.formatVolume(summary.remainingMl))")
                                .font(.caption)
                                .foregroundStyle(.secondary)

                            Label("Friends you invite can view, nudge & cheer", systemImage: "hand.wave.fill")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    // Action Feedback Banner
                    if let feedback = sharing.lastActionFeedback {
                        HStack(spacing: 8) {
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundStyle(.green)
                            Text(feedback)
                                .font(.footnote.weight(.medium))
                            Spacer()
                        }
                        .padding(12)
                        .background(Color.green.opacity(0.12), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }

                    // Friends List with Nudge & Cheer Buttons
                    if sharing.friends.isEmpty {
                        HStack(spacing: 14) {
                            DualToneIconBadge(
                                systemName: "plus",
                                primaryColor: appState.accentColor,
                                size: 46,
                                iconSize: 20
                            )

                            Text("Your friend here")
                                .font(.headline)
                                .foregroundStyle(.secondary)
                            Spacer()
                            Button("Invite") {
                                startInvite()
                            }
                            .buttonStyle(.glass)
                            .clipShape(Capsule())
                        }
                        .padding(16)
                        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                    } else {
                        ForEach(sharing.friends) { friend in
                            friendProgressCard(friend)
                        }
                    }

                    if let status = sharing.statusMessage {
                        Text(status)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .padding(.horizontal, 4)
                    }

                    Button {
                        startInvite()
                    } label: {
                        HStack {
                            if sharing.isLoading {
                                ProgressView().tint(.white)
                            } else {
                                Text("Share Your Progress")
                                    .font(.headline)
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                    }
                    .buttonStyle(.glassProminent)
                    .tint(appState.accentColor)
                    .clipShape(Capsule())

                    Text("Friends you invite can see your hydration progress and send you friendly nudges & cheers right through iCloud.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: .infinity)
                }
                .padding(20)
                .frame(maxWidth: 720)
                .frame(maxWidth: .infinity)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Sharing")
            .refreshable {
                await sharing.publishMyProgress(from: appState.snapshot)
                await sharing.fetchSharedFriends()
                await sharing.fetchIncomingReactions(notifyIfNew: false)
            }
            .onAppear {
                #if DEBUG
                if ProcessInfo.processInfo.arguments.contains("--screenshot-screen=sharing") {
                    progressReveal = 1.0
                    seedDemoSharingPreviewIfNeeded()
                    return
                }
                #endif
                progressReveal = 0.0
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) {
                    withAnimation(.spring(response: 0.78, dampingFraction: 0.84)) {
                        progressReveal = 1.0
                    }
                }
            }
            .task {
                #if DEBUG
                if ProcessInfo.processInfo.arguments.contains("--screenshot-screen=sharing") {
                    seedDemoSharingPreviewIfNeeded()
                    return
                }
                #endif
                await sharing.fetchSharedFriends()
                await sharing.fetchIncomingReactions(notifyIfNew: false)
            }
            .sheet(item: $presentingShare) { wrapper in
                CloudSharingSheetView(share: wrapper.share, container: sharing.shareContainer())
            }
        }
    }

    private func friendProgressCard(_ friend: SharedFriendProgress) -> some View {
        let pct = Int((friend.progressRatio * 100).rounded())
        let nudgeKey = "\(friend.id)_nudge"
        let cheerKey = "\(friend.id)_cheer"

        return VStack(spacing: 14) {
            HStack(spacing: 14) {
                StaticCharacterFillView(
                    progress: friend.progressRatio * progressReveal,
                    characterId: friend.characterId,
                    style: .SILHOUETTE,
                    silhouette: .CLASSIC,
                    fillColor: appState.accentColor,
                    outlineColor: colorScheme == .dark ? .white.opacity(0.8) : Color(red: 0.22, green: 0.29, blue: 0.38),
                    backingColor: colorScheme == .dark ? .white.opacity(0.08) : .black.opacity(0.05)
                )
                .frame(width: 44, height: 82)

                VStack(alignment: .leading, spacing: 5) {
                    HStack {
                        Text(friend.displayName)
                            .font(.headline)
                        Spacer()
                        Text("\(Int((Double(pct) * progressReveal).rounded()))%")
                            .font(.subheadline.weight(.bold).monospacedDigit())
                            .foregroundStyle(appState.accentColor)
                            .contentTransition(.numericText())
                    }
                    GeometryReader { geo in
                        let ratio = min(1.0, max(0.0, friend.progressRatio * progressReveal))
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.primary.opacity(0.08))
                            Capsule()
                                .fill(appState.accentColor.gradient)
                                .frame(width: ratio > 0.004 ? max(8, geo.size.width * ratio) : 0)
                        }
                    }
                    .frame(height: 8)
                    Text("\(appState.formatVolume(friend.intakeMl)) / \(appState.formatVolume(friend.goalMl))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            HStack(spacing: 10) {
                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    Task {
                        await sharing.sendReaction(to: friend, kind: .nudge, from: profile.displayName)
                    }
                } label: {
                    HStack(spacing: 6) {
                        if sharing.sendingReactionKey == nudgeKey {
                            ProgressView().scaleEffect(0.75)
                        } else {
                            Image(systemName: "drop.fill")
                        }
                        Text("Nudge")
                            .font(.subheadline.weight(.semibold))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 9)
                    .background(appState.accentColor.opacity(0.14), in: Capsule())
                    .foregroundStyle(appState.accentColor)
                }
                .buttonStyle(.plain)
                .disabled(sharing.sendingReactionKey != nil)

                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    Task {
                        await sharing.sendReaction(to: friend, kind: .cheer, from: profile.displayName)
                    }
                } label: {
                    HStack(spacing: 6) {
                        if sharing.sendingReactionKey == cheerKey {
                            ProgressView().scaleEffect(0.75)
                        } else {
                            Image(systemName: "hands.clap.fill")
                        }
                        Text("Cheer")
                            .font(.subheadline.weight(.semibold))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 9)
                    .background(Color.orange.opacity(0.15), in: Capsule())
                    .foregroundStyle(.orange)
                }
                .buttonStyle(.plain)
                .disabled(sharing.sendingReactionKey != nil)
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private func startInvite() {
        Task {
            if let share = await sharing.prepareShareForPresentation(snapshot: appState.snapshot) {
                presentingShare = IdentifiableShare(share: share)
            }
        }
    }

    #if DEBUG
    private func seedDemoSharingPreviewIfNeeded() {
        let now = Date()
        sharing.incomingReactions = [
            IncomingFriendReaction(
                id: "demo_react_1",
                recordName: "demo_react_1",
                kind: .cheer,
                fromName: "Maya",
                message: "Maya cheered you on — keep hydrating!",
                createdAt: now.addingTimeInterval(-60 * 14)
            )
        ]
        sharing.friends = [
            SharedFriendProgress(
                id: "demo_friend_maya",
                recordName: "demo_friend_maya",
                zoneName: "Demo",
                zoneOwnerName: "Demo",
                displayName: "Maya",
                intakeMl: 2188.0,
                goalMl: 2543.0,
                progressRatio: 0.86,
                lastUpdated: now.addingTimeInterval(-60 * 8),
                silhouetteRaw: "CLASSIC",
                characterId: "char_classic_woman",
                reactionKeyData: nil
            ),
            SharedFriendProgress(
                id: "demo_friend_jordan",
                recordName: "demo_friend_jordan",
                zoneName: "Demo",
                zoneOwnerName: "Demo",
                displayName: "Jordan",
                intakeMl: 1833.0,
                goalMl: 2661.0,
                progressRatio: 0.69,
                lastUpdated: now.addingTimeInterval(-60 * 24),
                silhouetteRaw: "ATHLETIC",
                characterId: "char_active_man",
                reactionKeyData: nil
            ),
            SharedFriendProgress(
                id: "demo_friend_sam",
                recordName: "demo_friend_sam",
                zoneName: "Demo",
                zoneOwnerName: "Demo",
                displayName: "Sam",
                intakeMl: 2484.0,
                goalMl: 2661.0,
                progressRatio: 0.93,
                lastUpdated: now.addingTimeInterval(-60 * 5),
                silhouetteRaw: "CLASSIC",
                characterId: "char_cute_puppy",
                reactionKeyData: nil
            )
        ]
    }
    #endif
}
