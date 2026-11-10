#if canImport(SwiftUI)
import SwiftUI

public struct ContentView: View {
    public init() {}
    
    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    // Header Card
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Niku")
                            .font(.largeTitle)
                            .fontWeight(.bold)
                        Text("Academic Life Manager • \(AcademicSampleData.term)")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.horizontal)
                    
                    // Courses Section
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Current Courses")
                            .font(.title2)
                            .fontWeight(.semibold)
                            .padding(.horizontal)
                        
                        ForEach(AcademicSampleData.courses) { course in
                            HStack {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(course.code)
                                        .font(.headline)
                                    Text(course.title)
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                    Text("\(course.credits) Credits • \(course.instructor)")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Text(course.grade)
                                    .font(.title3)
                                    .fontWeight(.bold)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 4)
                                    .background(Color.accentColor.opacity(0.15))
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .padding()
                            .background(Color(.secondarySystemBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .padding(.horizontal)
                        }
                    }
                    
                    // Upcoming Deadlines Section
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Upcoming Deadlines")
                            .font(.title2)
                            .fontWeight(.semibold)
                            .padding(.horizontal)
                        
                        ForEach(AcademicSampleData.assignments) { assignment in
                            HStack {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(assignment.title)
                                        .font(.headline)
                                    Text(assignment.courseCode)
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                    Text("Due: \(assignment.dueDate)")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Text(assignment.status)
                                    .font(.caption)
                                    .fontWeight(.medium)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(Color.orange.opacity(0.15))
                                    .foregroundStyle(Color.orange)
                                    .clipShape(Capsule())
                            }
                            .padding()
                            .background(Color(.secondarySystemBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .padding(.horizontal)
                        }
                    }
                }
                .padding(.vertical)
            }
            .navigationTitle("Niku")
        }
    }
}
#endif
