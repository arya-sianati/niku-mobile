import Testing
@testable import Niku

@Suite("Academic Data Smoke Tests")
struct AcademicDataTests {
    @Test("Verify sample courses are populated")
    func testSampleCoursesCount() {
        #expect(AcademicSampleData.courses.count == 4)
        #expect(AcademicSampleData.courses.first?.code == "CS 4120")
    }

    @Test("Verify sample assignments are populated")
    func testSampleAssignmentsCount() {
        #expect(AcademicSampleData.assignments.count == 3)
        #expect(AcademicSampleData.term == "Fall 2026")
    }
}
