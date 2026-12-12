package com.example.core.registry

/** Roadmap items that are not built yet. Delete an entry here when its feature ships. */
object NexPlannedFeatures {

    data class Planned(val id: String, val name: String, val category: String, val step: Int)

    val items: List<Planned> = listOf(
        // Step 2 – camera aids (shipped; only the live exposure meter moved to step 3)
        // Step 3 – capture engines (shipped; leftovers moved to later steps)
        Planned("motion_photo", "Motion Photo", "Capture Engines", 10),
        // Step 4 – security and export (shipped except export history, which moves to step 10)
        // Step 5 – editor 1 (shipped; selective colour is covered by the HSL mixer)
        // Step 6 – editor 2 (shipped)
        // Step 7 – on-device AI (shipped)
        // Step 10 – gallery, tools, customisation
        Planned("custom_layout", "Custom Camera Layout & Shortcuts", "Customisation", 10),
        Planned("custom_sounds", "Custom Camera Sounds & Fonts", "Customisation", 10)
    )
}
