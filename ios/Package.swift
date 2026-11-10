// swift-tools-version: 6.0

import PackageDescription

let package = Package(
    name: "Niku",
    platforms: [
        .iOS(.v17),
        .macOS(.v14),
    ],
    products: [
        .library(
            name: "Niku",
            targets: ["Niku"]
        ),
    ],
    targets: [
        .target(
            name: "Niku"
        ),
        .testTarget(
            name: "NikuTests",
            dependencies: ["Niku"]
        ),
    ]
)
