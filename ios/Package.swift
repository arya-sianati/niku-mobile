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
        .library(
            name: "NikuWidget",
            targets: ["NikuWidget"]
        ),
    ],
    targets: [
        .target(
            name: "Niku"
        ),
        .target(
            name: "NikuWidget",
            dependencies: ["Niku"]
        ),
        .testTarget(
            name: "NikuTests",
            dependencies: ["Niku"]
        ),
    ]
)
