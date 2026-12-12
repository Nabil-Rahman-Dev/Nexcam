package com.example.core.tools

data class Tutorial(val title: String, val tag: String, val steps: List<String>)

/** Short offline photography guides. Plain text, no network. */
object NexTutorials {
    val all: List<Tutorial> = listOf(
        Tutorial("Sharper handheld photos", "Basics", listOf(
            "Hold the phone with both hands and tuck your elbows in.",
            "Tap the subject to focus, then wait for the focus box to settle.",
            "Press the shutter gently, or use the volume key or the self-timer.",
            "In dim light keep still for a moment after the shutter sound."
        )),
        Tutorial("Compose with the grid", "Composition", listOf(
            "Turn on the Rule-of-thirds grid in the camera menu.",
            "Place the subject on a line crossing, not in the centre.",
            "Leave space in the direction the subject is looking or moving.",
            "Use the horizon level so the horizon stays straight."
        )),
        Tutorial("Control exposure", "Exposure", listOf(
            "Drag the exposure slider until the live meter reads near 0 EV.",
            "If highlights clip (histogram pushed to the right edge), lower exposure.",
            "Use the false-colour view to find blown or crushed areas.",
            "Lock exposure with AF/AE lock if the scene is changing."
        )),
        Tutorial("Blurred background (DSLR look)", "Depth", listOf(
            "Get close to the subject and keep the background far away.",
            "Use the Portrait or DSLR tab; zoom to 2x for a flatter look.",
            "Afterwards open Studio > Portrait to blur the background of a person.",
            "Use the Depth of Field calculator in Photo Tools to see how aperture changes things."
        )),
        Tutorial("Golden hour portraits", "Light", listOf(
            "Open Photo Tools > Sun & Moon to see today's golden hour.",
            "Place the sun behind or beside the subject for soft rim light.",
            "Add +0.3 to +0.7 EV when the subject is backlit.",
            "Use the Warm look sparingly; the real light is already warm."
        )),
        Tutorial("Night photos", "Low light", listOf(
            "Rest the phone on a solid surface or use a tripod.",
            "Use Night mode or the Long Exposure engine in the Creative tab.",
            "Keep ISO low if you can wait; use a longer shutter instead.",
            "Tap to focus on a bright point and avoid pointing straight at lights."
        )),
        Tutorial("Light trails and stars", "Creative", listOf(
            "Open Creative > Light Painting or Star Trail and fix the phone on a tripod.",
            "Start the engine and leave it running; the shutter button finishes early.",
            "Star trails need a dark sky and many minutes; keep the phone plugged in.",
            "Results depend on the phone; the app stacks frames, it is not a real long exposure."
        )),
        Tutorial("Edit like a pro", "Editing", listOf(
            "Start with Exposure and Contrast, then fix white balance.",
            "Use the HSL mixer to change one colour without touching others.",
            "Use Curves for contrast; a gentle S-curve works for most photos.",
            "Use Local masks to brighten only the face or darken a sky."
        )),
        Tutorial("Shoot better video", "Video", listOf(
            "Turn stabilisation on and hold the phone with both hands.",
            "Pick 30 fps for normal video, 60 fps for sport or slow-motion.",
            "Keep the microphone uncovered; use a plug-in mic for wind or noise.",
            "Plan clips of 5 to 10 seconds; join them later in Movie Maker."
        )),
        Tutorial("Social media sizes", "Sharing", listOf(
            "Open Photo Tools > Social sizes and pick a platform.",
            "Choose Crop to fill the frame, or Fit to keep the whole photo with bars.",
            "Export keeps your quality and metadata settings from Settings.",
            "Stories, Reels and TikTok use 9:16; Instagram feed prefers 4:5."
        ))
    )
}
