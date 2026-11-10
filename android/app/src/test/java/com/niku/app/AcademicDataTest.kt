package com.niku.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AcademicDataTest {

    @Test
    fun testAcademicCoursesPopulated() {
        assertEquals(4, AcademicSampleData.courses.size)
        assertEquals("CS 4120", AcademicSampleData.courses[0].code)
    }

    @Test
    fun testAcademicAssignmentsPopulated() {
        assertEquals(3, AcademicSampleData.assignments.size)
        assertEquals("Fall 2026", AcademicSampleData.term)
    }
}
