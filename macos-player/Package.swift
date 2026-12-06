// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "CouchPlayMacPlayer",
    platforms: [.macOS(.v13)],
    products: [
        .executable(name: "CouchPlayMacPlayer", targets: ["CouchPlayMacPlayer"]),
    ],
    targets: [
        .executableTarget(
            name: "CouchPlayMacPlayer",
            path: "Sources/CouchPlayMacPlayer"
        ),
    ]
)
