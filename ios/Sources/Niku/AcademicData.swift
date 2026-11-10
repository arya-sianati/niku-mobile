import Foundation

public struct Course: Identifiable, Sendable {
    public let id: String
    public let code: String
    public let title: String
    public let credits: Int
    public let grade: String
    public let instructor: String
    
    public init(id: String, code: String, title: String, credits: Int, grade: String, instructor: String) {
        self.id = id
        self.code = code
        self.title = title
        self.credits = credits
        self.grade = grade
        self.instructor = instructor
    }
}

public struct Assignment: Identifiable, Sendable {
    public let id: String
    public let title: String
    public let courseCode: String
    public let dueDate: String
    public let status: String
    
    public init(id: String, title: String, courseCode: String, dueDate: String, status: String) {
        self.id = id
        self.title = title
        self.courseCode = courseCode
        self.dueDate = dueDate
        self.status = status
    }
}

public struct AcademicSampleData {
    public static let term = "Fall 2026"
    
    public static let courses: [Course] = [
        Course(id: "1", code: "CS 4120", title: "Mobile Application Development", credits: 3, grade: "A", instructor: "Dr. Vance"),
        Course(id: "2", code: "CS 4300", title: "Database Systems", credits: 3, grade: "A-", instructor: "Prof. Sterling"),
        Course(id: "3", code: "MATH 3010", title: "Linear Algebra", credits: 3, grade: "B+", instructor: "Dr. Chen"),
        Course(id: "4", code: "ENGL 2100", title: "Technical Communication", credits: 3, grade: "A", instructor: "Prof. Miller")
    ]
    
    public static let assignments: [Assignment] = [
        Assignment(id: "a1", title: "Mobile Proof of Concept", courseCode: "CS 4120", dueDate: "Nov 14, 11:59 PM", status: "In Progress"),
        Assignment(id: "a2", title: "SQL Indexing Benchmark", courseCode: "CS 4300", dueDate: "Nov 17, 5:00 PM", status: "Upcoming"),
        Assignment(id: "a3", title: "Eigenvalues Problem Set", courseCode: "MATH 3010", dueDate: "Nov 20, 11:59 PM", status: "Upcoming")
    ]
}
