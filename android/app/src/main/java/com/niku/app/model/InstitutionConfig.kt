package com.niku.app.model

/** Centralized institution and demo profile configuration (UCM initially). */
data class InstitutionConfig(
    val id: String,
    val name: String,
    val shortName: String,
    val lmsName: String,
    val host: String = "ucm.brightspace.com",
    val status: String,
    val isDemoMode: Boolean,
    val demoIndicatorLabel: String,
    val privacySummary: String,
    val demoProfile: StudentProfile
) {
    companion object {
        val UCM = InstitutionConfig(
            id = "ucm",
            name = "University of Central Missouri (UCM)",
            shortName = "UCM",
            lmsName = "Brightspace",
            status = "Demo Mode — Official Brightspace API Authorization Pending",
            isDemoMode = true,
            demoIndicatorLabel = "Demo / Sample Data",
            privacySummary = "All academic records, submissions, and reminders shown in Demo Mode remain locally on your device. No UCM credentials or personal data are transmitted.",
            demoProfile = StudentProfile(
                name = "Jordan Patel",
                sampleBadge = "Fictional sample student",
                degreeProgram = "B.S. Computer Science & Mathematics",
                classification = "Senior",
                studentId = "UCM-DEMO-4092",
                email = "jordan.patel@ucmo.edu",
                currentTermLabel = "Fall 2026"
            )
        )
    }
}

data class StudentProfile(
    val name: String,
    val sampleBadge: String,
    val degreeProgram: String,
    val classification: String,
    val studentId: String,
    val email: String,
    val currentTermLabel: String
) {
    val initials: String
        get() = name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
}
