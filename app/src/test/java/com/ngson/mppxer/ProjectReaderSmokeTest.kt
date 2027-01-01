package com.ngson.mppxer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.mpxj.reader.UniversalProjectReader
import java.io.File

class ProjectReaderSmokeTest {
    @Test
    fun readsMspdiXmlAndTaskFields() {
        val fixture = File(javaClass.classLoader!!.getResource("reader-smoke-test.xml")!!.toURI())
        val project = UniversalProjectReader().read(fixture)
        assertNotNull(project)
        val task = project.tasks.firstOrNull { it.name == "Test task" }
        assertNotNull(task)
        assertEquals(1, task!!.id)
        assertEquals(25, task.percentageComplete)
    }
}
