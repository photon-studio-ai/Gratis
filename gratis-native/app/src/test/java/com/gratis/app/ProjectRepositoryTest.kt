package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ProjectRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectRepositoryTest {
    @Test
    fun createsUpdatesListsAndDeletesProjects() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_projects", Context.MODE_PRIVATE).edit().clear().commit()
        val projects = ProjectRepository(context)
        val created = projects.create("Gratis")
        projects.update(created.id, "Gratis Native", "Use Kotlin and Compose")
        assertEquals("Gratis Native", projects.list().single().name)
        assertEquals("Use Kotlin and Compose", projects.list().single().instructions)
        projects.delete(created.id)
        assertTrue(projects.list().isEmpty())
    }
}
