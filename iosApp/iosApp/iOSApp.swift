import SwiftUI
import UIKit
import ComposeApp

#if DEBUG
private final class PublicationHaptics: PublicationFeedback {
    func confirm() {
        guard Thread.isMainThread, UIApplication.shared.applicationState == .active else { return }
        UINotificationFeedbackGenerator().notificationOccurred(.success)
    }
}
#endif

@main
struct iOSApp: App {
    init() {
        ViewControllerFactoryCompanion().shared = TheViewControllerFactory()
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-TacklePublishHaptics") {
            IosMotion.shared.feedback = PublicationHaptics()
        }
        #endif
    }
    
	var body: some Scene {
		WindowGroup {
			ContentView()
		}
	}
}
