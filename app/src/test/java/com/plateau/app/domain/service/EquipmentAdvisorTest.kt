package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EquipmentAdvisorTest {
    private fun ex(id: String, muscle: String, equipment: String) =
        Exercise(id, id, "[]", muscle, null, "none", equipment, 1, false, "", "catalog")

    private val catalog = listOf(
        ex("c1", "calves", "machine"),
        ex("c2", "calves", "machine"),
        ex("c3", "calves", "barbell"),
        ex("p1", "chest", "barbell"),
    )

    @Test fun suggest_picksEquipmentWithMostExercises() =
        assertEquals("machine", EquipmentAdvisor.suggest("calves", setOf("bodyweight"), catalog))

    @Test fun suggest_tieFollowsEquipmentOptionsOrder() =
        assertEquals("barbell", EquipmentAdvisor.suggest("calves", setOf("bodyweight"), catalog + ex("c4", "calves", "barbell")))

    @Test fun suggest_noEquipmentHelps_returnsNull() {
        assertNull(EquipmentAdvisor.suggest("forearms", setOf("bodyweight"), catalog))
        assertNull(EquipmentAdvisor.suggest("calves", setOf("machine", "barbell"), catalog))
    }
}
