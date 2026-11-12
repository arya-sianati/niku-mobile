import Foundation

/// Fictional sample student profile displayed in Demo Mode.
public struct StudentProfile: Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let fullName: String
    public let initials: String
    public let degreeProgram: String
    public let email: String
    public let institutionName: String
    public let isSampleProfile: Bool

    public init(
        id: String,
        fullName: String,
        initials: String,
        degreeProgram: String,
        email: String,
        institutionName: String,
        isSampleProfile: Bool
    ) {
        self.id = id
        self.fullName = fullName
        self.initials = initials
        self.degreeProgram = degreeProgram
        self.email = email
        self.institutionName = institutionName
        self.isSampleProfile = isSampleProfile
    }
}

/// Centralized institution and LMS configuration.
/// Currently configured exclusively for University of Central Missouri (UCM) in Demo Mode.
public struct InstitutionConfig: Codable, Equatable, Hashable, Sendable {
    public let institutionId: String
    public let institutionName: String
    public let shortName: String
    public let lmsName: String
    public let isDemoMode: Bool
    public let demoIndicatorText: String
    public let connectionStatusText: String
    public let connectionDetailText: String
    public let studentProfile: StudentProfile

    public init(
        institutionId: String,
        institutionName: String,
        shortName: String,
        lmsName: String,
        isDemoMode: Bool,
        demoIndicatorText: String,
        connectionStatusText: String,
        connectionDetailText: String,
        studentProfile: StudentProfile
    ) {
        self.institutionId = institutionId
        self.institutionName = institutionName
        self.shortName = shortName
        self.lmsName = lmsName
        self.isDemoMode = isDemoMode
        self.demoIndicatorText = demoIndicatorText
        self.connectionStatusText = connectionStatusText
        self.connectionDetailText = connectionDetailText
        self.studentProfile = studentProfile
    }

    public static let ucmDefault = InstitutionConfig(
        institutionId: "ucm-missouri",
        institutionName: "University of Central Missouri (UCM)",
        shortName: "UCM",
        lmsName: "Brightspace",
        isDemoMode: true,
        demoIndicatorText: "Demo / Sample Data",
        connectionStatusText: "Demo Mode — Official Brightspace API Authorization Pending",
        connectionDetailText: "All courses, grades, schedules, and notifications shown in Niku are realistic sample records stored locally on your device. No live Brightspace network calls or credentials are used.",
        studentProfile: StudentProfile(
            id: "demo-jordan-patel",
            fullName: "Jordan Patel",
            initials: "JP",
            degreeProgram: "B.S. Computer Science & Mathematics",
            email: "j.patel.sample@ucm.demo",
            institutionName: "University of Central Missouri (UCM)",
            isSampleProfile: true
        )
    )
}
