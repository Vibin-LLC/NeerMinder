import SwiftUI
import CloudKit
import NeerMinderShared

struct IdentifiableShare: Identifiable {
    let id = UUID()
    let share: CKShare
}

/// Clean iOS social hydration sharing tab with compact per-friend menus,
/// rolling 24h nudge/cheer limits, unfollow + mutual removal, 1-tap Share Back,
/// push-notification-only incoming reactions, and floating toast feedback.
struct SharingView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.colorScheme) private var colorScheme
    @State private var sharing = CloudKitSharingManager.shared
    @State private var presentingShare: IdentifiableShare?
    @State private var friendPendingUnfollow: SharedFriendProgress?
    @State private var showManageShareAfterUnfollowAlert = false
    @State private var lastUnfollowedName: String = ""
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
            ZStack(alignment: .bottom) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        HStack(alignment: .bottom) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Stay hydrated together 💧")
                                    .font(.title3.weight(.bold))
                                Text("Follow friends and send quiet nudges or cheers.")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text("Today")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                        }

                        // Prompt to Share Back right after accepting a friend's invite link
                        if let newFriend = sharing.pendingShareBackFriend {
                            shareBackPromptCard(for: newFriend)
                                .transition(.move(edge: .top).combined(with: .opacity))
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

                        // Friends List (compact cards; Nudge / Cheer / Share Back / Unfollow inside ••• menu)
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
                            VStack(alignment: .leading, spacing: 10) {
                                Text("Following")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.secondary)

                                ForEach(sharing.friends) { friend in
                                    friendProgressCard(friend)
                                }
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

                        Text("Friends you invite can see your hydration progress and send you friendly nudges & cheers as notifications via iCloud.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity)
                    }
                    .padding(20)
                    .padding(.bottom, 54)
                    .frame(maxWidth: 720)
                    .frame(maxWidth: .infinity)
                }
                .background(Color(.systemGroupedBackground))

                // Ephemeral Floating Toast
                if let toast = sharing.toastMessage {
                    HStack(spacing: 10) {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundStyle(appState.accentColor)
                        Text(toast)
                            .font(.subheadline.weight(.semibold))
                            .lineLimit(2)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .background(.ultraThinMaterial, in: Capsule())
                    .overlay(
                        Capsule().stroke(Color.primary.opacity(0.08), lineWidth: 1)
                    )
                    .shadow(color: .black.opacity(0.14), radius: 14, y: 6)
                    .padding(.horizontal, 20)
                    .padding(.bottom, 16)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .onTapGesture {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            sharing.clearToast()
                        }
                    }
                }
            }
            .animation(.spring(response: 0.35, dampingFraction: 0.85), value: sharing.toastMessage)
            .animation(.spring(response: 0.35, dampingFraction: 0.85), value: sharing.pendingShareBackFriend)
            .task(id: sharing.toastToken) {
                guard sharing.toastMessage != nil else { return }
                let activeToken = sharing.toastToken
                try? await Task.sleep(for: .seconds(2.8))
                if sharing.toastToken == activeToken {
                    withAnimation(.easeOut(duration: 0.25)) {
                        sharing.clearToast()
                    }
                }
            }
            .navigationTitle("Sharing")
            .refreshable {
                await sharing.publishMyProgress(from: appState.snapshot)
                await sharing.fetchSharedFriends()
                await sharing.fetchIncomingReactions(notifyIfNew: true)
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
                await sharing.fetchIncomingReactions(notifyIfNew: true)
            }
            .sheet(item: $presentingShare, onDismiss: {
                Task { await sharing.refreshMyShareParticipants() }
            }) { wrapper in
                CloudSharingSheetView(share: wrapper.share, container: sharing.shareContainer())
            }
            .confirmationDialog(
                "Unfollow \(friendPendingUnfollow?.displayName ?? "Friend")?",
                isPresented: Binding(
                    get: { friendPendingUnfollow != nil },
                    set: { if !$0 { friendPendingUnfollow = nil } }
                ),
                titleVisibility: .visible
            ) {
                if let target = friendPendingUnfollow {
                    Button("Unfollow & Remove From My Feed", role: .destructive) {
                        friendPendingUnfollow = nil
                        performUnfollow(target, alsoRemoveFromMine: true)
                    }
                    Button("Unfollow Only", role: .destructive) {
                        friendPendingUnfollow = nil
                        performUnfollow(target, alsoRemoveFromMine: false)
                    }
                    Button("Cancel", role: .cancel) {
                        friendPendingUnfollow = nil
                    }
                }
            } message: {
                if let target = friendPendingUnfollow {
                    Text("Do you also want to stop sharing your progress with \(target.displayName) so you no longer appear in their feed?")
                }
            }
            .alert("Remove \(lastUnfollowedName) From Your Feed?", isPresented: $showManageShareAfterUnfollowAlert) {
                Button("Open Share Settings") {
                    startInvite()
                }
                Button("Done", role: .cancel) {}
            } message: {
                Text("iCloud keeps participant identities private until you open Share Settings. Remove \(lastUnfollowedName) under Manage Share to stop showing up in their feed.")
            }
        }
    }

    private func shareBackPromptCard(for friend: SharedFriendProgress) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                DualToneIconBadge(
                    systemName: "person.badge.plus",
                    primaryColor: appState.accentColor,
                    size: 38,
                    iconSize: 18
                )
                VStack(alignment: .leading, spacing: 2) {
                    Text("Share back with \(friend.displayName)?")
                        .font(.subheadline.weight(.bold))
                    Text("Send your invite link so \(friend.displayName) can see your hydration too.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
            }

            HStack(spacing: 10) {
                Button {
                    sharing.pendingShareBackFriend = nil
                    startShareBack(for: friend)
                } label: {
                    Text("Share Back")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                }
                .buttonStyle(.borderedProminent)
                .tint(appState.accentColor)
                .clipShape(Capsule())

                Button("Not Now") {
                    withAnimation {
                        sharing.pendingShareBackFriend = nil
                    }
                }
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.secondary)
                .padding(.horizontal, 12)
            }
        }
        .padding(14)
        .background(appState.accentColor.opacity(0.10), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(appState.accentColor.opacity(0.24), lineWidth: 1)
        )
    }

    private func friendProgressCard(_ friend: SharedFriendProgress) -> some View {
        let pct = Int((friend.progressRatio * 100).rounded())
        let remaining = sharing.remainingReactions(for: friend.id)
        let limited = remaining == 0
        let resetCountdown = sharing.formattedResetCountdown(for: friend.id)
        let isBusy = sharing.sendingReactionKey?.hasPrefix(friend.id) == true || sharing.unfollowingFriendId == friend.id
        let isMutual = sharing.isFriendFollowingMe(friend)

        return HStack(spacing: 14) {
            StaticCharacterFillView(
                progress: friend.progressRatio * progressReveal,
                characterId: friend.characterId,
                style: .SILHOUETTE,
                silhouette: .CLASSIC,
                fillColor: appState.accentColor,
                outlineColor: colorScheme == .dark ? .white.opacity(0.8) : Color(red: 0.22, green: 0.29, blue: 0.38),
                backingColor: colorScheme == .dark ? .white.opacity(0.08) : .black.opacity(0.05)
            )
            .frame(width: 42, height: 78)

            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) {
                    Text(friend.displayName)
                        .font(.headline)
                        .lineLimit(1)
                    Spacer()
                    Text("\(Int((Double(pct) * progressReveal).rounded()))%")
                        .font(.subheadline.weight(.bold).monospacedDigit())
                        .foregroundStyle(appState.accentColor)
                        .contentTransition(.numericText())

                    Menu {
                        friendMenuItems(
                            for: friend,
                            remaining: remaining,
                            limited: limited,
                            resetCountdown: resetCountdown,
                            isMutual: isMutual
                        )
                    } label: {
                        Group {
                            if isBusy {
                                ProgressView()
                                    .scaleEffect(0.75)
                            } else {
                                Image(systemName: "ellipsis.circle.fill")
                                    .font(.title3)
                                    .symbolRenderingMode(.hierarchical)
                                    .foregroundStyle(limited ? Color.secondary : appState.accentColor)
                            }
                        }
                        .frame(width: 30, height: 30)
                        .contentShape(Rectangle())
                    }
                    .disabled(isBusy)
                    .accessibilityLabel("Actions for \(friend.displayName)")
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

                HStack(spacing: 8) {
                    Text("\(appState.formatVolume(friend.intakeMl)) / \(appState.formatVolume(friend.goalMl))")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    if limited {
                        Spacer()
                        Label(
                            resetCountdown.map { "3/3 sent · \($0)" } ?? "3/3 sent",
                            systemImage: "clock.fill"
                        )
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(Color.primary.opacity(0.06), in: Capsule())
                    }
                }
            }
        }
        .padding(14)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .contextMenu {
            friendMenuItems(
                for: friend,
                remaining: remaining,
                limited: limited,
                resetCountdown: resetCountdown,
                isMutual: isMutual
            )
        }
    }

    @ViewBuilder
    private func friendMenuItems(
        for friend: SharedFriendProgress,
        remaining: Int,
        limited: Bool,
        resetCountdown: String?,
        isMutual: Bool
    ) -> some View {
        Section(
            limited
                ? "Daily limit reached (3/3 in 24h)\(resetCountdown.map { " · Resets in \($0)" } ?? "")"
                : "Reactions (\(remaining) of \(CloudKitSharingManager.maxReactionsPer24Hours) left in 24h)"
        ) {
            Button {
                HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                Task {
                    await sharing.sendReaction(to: friend, kind: .nudge, from: profile.displayName)
                }
            } label: {
                Label("Nudge to Drink", systemImage: "drop.fill")
            }
            .disabled(limited || sharing.sendingReactionKey != nil)

            Button {
                HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                Task {
                    await sharing.sendReaction(to: friend, kind: .cheer, from: profile.displayName)
                }
            } label: {
                Label("Cheer Progress", systemImage: "hands.clap.fill")
            }
            .disabled(limited || sharing.sendingReactionKey != nil)
        }

        Section {
            if !isMutual {
                Button {
                    startShareBack(for: friend)
                } label: {
                    Label("Invite \(friend.displayName) Back", systemImage: "person.badge.plus")
                }
            } else {
                Button {
                    startInvite()
                } label: {
                    Label("Manage Who Sees You", systemImage: "person.2.badge.gearshape")
                }
            }

            Button(role: .destructive) {
                friendPendingUnfollow = friend
            } label: {
                Label("Unfollow \(friend.displayName)", systemImage: "person.badge.minus")
            }
        }
    }

    private func startInvite() {
        Task {
            if let share = await sharing.prepareShareForPresentation(snapshot: appState.snapshot) {
                presentingShare = IdentifiableShare(share: share)
            }
        }
    }

    private func startShareBack(for friend: SharedFriendProgress) {
        Task {
            if let share = await sharing.prepareShareForPresentation(
                snapshot: appState.snapshot,
                preAddUserRecordName: friend.zoneOwnerName
            ) {
                presentingShare = IdentifiableShare(share: share)
            }
        }
    }

    private func performUnfollow(_ friend: SharedFriendProgress, alsoRemoveFromMine: Bool) {
        Task {
            let outcome = await sharing.unfollowFriend(friend, alsoRemoveFromMyShare: alsoRemoveFromMine)
            if outcome.needsManualShareRemoval {
                lastUnfollowedName = friend.displayName
                showManageShareAfterUnfollowAlert = true
            }
        }
    }

    #if DEBUG
    private func seedDemoSharingPreviewIfNeeded() {
        let now = Date()
        sharing.friends = [
            SharedFriendProgress(
                id: "demo_friend_maya",
                recordName: "demo_friend_maya",
                zoneName: "Demo",
                zoneOwnerName: "Demo",
                shareRecordName: nil,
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
                shareRecordName: nil,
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
                shareRecordName: nil,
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
