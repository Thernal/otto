import SwiftUI
import UIKit
import ComposeApp

@main
struct OttoApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea()
        }
    }
}

/// Hosts the Compose root. The graph lives in Kotlin (`MainViewController.kt`) for the life of the
/// process; this view only carries the root controller.
struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
