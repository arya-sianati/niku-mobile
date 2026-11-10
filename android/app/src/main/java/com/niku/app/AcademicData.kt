package com.niku.app

data class Course(
    val id: String,
    val code: String,
    val title: String,
    val credits: Int,
    val grade: String,
    val instructor: String
)

data class Assignment(
    val id: String,
    val title: String,
    val courseCode: String,
    val dueDate: String,
    val status: String
)

object AcademicSampleData {
    const val term: String = "Fall 2026"

    val courses: List<Course> = listOf(
        Course("1", "CS 4120", "Mobile Application Development", 3, "A", "Dr. Vance"),
        Course("2", "CS 4300", "Database Systems", 3, "A-", "Prof. Sterling"),
        Course("3", "MATH 3010", "Linear Algebra", 3, "B+", "Dr. Chen"),
        Course("4", "ENGL 2100", "Technical Communication", 3, "A", "Prof. Miller")
    )

    val assignments: List<Assignment> = listOf(
        Assignment("a1", "Mobile Proof of Concept", "CS 4120", "Nov 14, 11:59 PM", "In Progress"),
        Assignment("a2", "SQL Indexing Benchmark", "CS 4300", "Nov 17, 5:00 PM", "Upcoming"),
        Assignment("a3", "Eigenvalues Problem Set", "MATH 3010", "Nov 20, 11:59 PM", "Upcoming")
    )
}
