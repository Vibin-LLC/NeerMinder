import UIKit
import Messages

/// Native iMessage Sticker Pack Extension bundling all Invincible-style die-cut NeerMojis
/// so users can peel, drag, and send hydration stickers right in Messages!
final class StickersViewController: MSMessagesAppViewController {

    private var browserController: NeerStickerBrowserViewController?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground

        let browser = NeerStickerBrowserViewController(stickerSize: .regular)
        addChild(browser)
        view.addSubview(browser.view)
        browser.view.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            browser.view.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            browser.view.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            browser.view.topAnchor.constraint(equalTo: view.topAnchor),
            browser.view.bottomAnchor.constraint(equalTo: view.bottomAnchor)
        ])
        browser.didMove(toParent: self)
        browser.stickerBrowserView.backgroundColor = .systemBackground
        browser.stickerBrowserView.reloadData()
        self.browserController = browser
    }
}

private final class NeerStickerBrowserViewController: MSStickerBrowserViewController {

    private let stickerDefs: [(file: String, label: String)] = [
        ("neermoji_01_chug", "Chug Water Hero"),
        ("neermoji_02_think", "Think Hydrate"),
        ("neermoji_03_desert", "Need Water Now"),
        ("neermoji_04_gym", "Gallon Jug Gains"),
        ("neermoji_05_coffee", "Coffee and Water Balance"),
        ("neermoji_06_victory", "Hydration Goal Victory"),
        ("neermoji_08_sparkle", "Sparkling Refresh"),
        ("neermoji_10_sahur", "Tung Tung Tung Sahur Hydrate"),
        ("neermoji_11_fit_hydrate", "Fit Girl Hydrate"),
        ("neermoji_12_fit_victory", "Fit Girl Hydration Goal Victory")
    ]

    private lazy var stickers: [MSSticker] = {
        let bundle = Bundle(for: NeerStickerBrowserViewController.self)
        return stickerDefs.compactMap { def in
            guard let url = bundle.url(forResource: def.file, withExtension: "png") else { return nil }
            return try? MSSticker(contentsOfFileURL: url, localizedDescription: def.label)
        }
    }()

    override func numberOfStickers(in stickerBrowserView: MSStickerBrowserView) -> Int {
        stickers.count
    }

    override func stickerBrowserView(_ stickerBrowserView: MSStickerBrowserView, stickerAt index: Int) -> MSSticker {
        stickers[index]
    }
}
