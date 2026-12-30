package com.kojo.assistant.ui.neural

enum class NeuralCoreState(
    val label: String, val speed: Float, val glow: Float, val links: Float,
    val primary: Int, val secondary: Int,
) {
    IDLE("", 0.2f, 0.4f, 0.2f, 0xFFA855F7.toInt(), 0xFF22D3EE.toInt()),
    THINKING("Thinking...", 1f, 0.75f, 0.8f, 0xFFA855F7.toInt(), 0xFF22D3EE.toInt()),
    GENERATING("Generating response...", 1.5f, 0.9f, 1f, 0xFFC084FC.toInt(), 0xFF22D3EE.toInt()),
    LISTENING("KOJO is listening...", 0.9f, 0.85f, 0.5f, 0xFFA855F7.toInt(), 0xFF22D3EE.toInt()),
    SEARCHING("Searching...", 1.7f, 0.9f, 1f, 0xFF22D3EE.toInt(), 0xFFA855F7.toInt()),
    BACKGROUND("Working in background...", 0.35f, 0.45f, 0.35f, 0xFFA855F7.toInt(), 0xFFC084FC.toInt()),
    SUCCESS("Done!", 0.5f, 1f, 0.6f, 0xFF4ADE80.toInt(), 0xFF22D3EE.toInt()),
    ERROR("Something went wrong.", 0.5f, 0.8f, 0.3f, 0xFFF87171.toInt(), 0xFFFB923C.toInt());

    companion object {
        private val errors = listOf("couldn't", "could not", "failed", "isn't available",
            "didn't hear", "don't recognize", "permission denied")

        fun from(message: String): NeuralCoreState {
            val m = message.lowercase()
            return when {
                m.startsWith("command completed") -> SUCCESS
                errors.any { it in m } -> ERROR
                m.startsWith("processing") || m.startsWith("loading") -> THINKING
                m.startsWith("listening stopped") -> IDLE
                m.startsWith("starting") || "listening" in m -> LISTENING
                else -> IDLE
            }
        }
    }
}
