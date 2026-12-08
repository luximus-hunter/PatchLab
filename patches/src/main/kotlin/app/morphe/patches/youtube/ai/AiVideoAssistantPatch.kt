package app.morphe.patches.youtube.ai

import app.morphe.patcher.patch.patch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.youtube.settings.patchLabSettingsPatch
import app.morphe.patches.youtube.settings.registerInstalledPatchKey

@Suppress("unused")
val aiVideoAssistantPatch = patch(
    name = "PatchLab AI Video Assistant",
    description = "Adds an opt-in AI Video Assistant inside YouTube supporting Gemini, OpenAI, OpenRouter, " +
        "OpenAI-compatible and custom servers with Android Keystore AES-256-GCM API key storage, summaries, " +
        "Q&A, smart chapters with timestamp seek, study notes, bilingual subtitles, quizzes, and Markdown export. " +
        "Remains disabled until configured by the user and never invents content without a transcript.",
    default = true,
) {
    category("AI")
    compatibleWith(*AppCompatibilities.youtube())
    dependsOn(patchLabSettingsPatch)

    execute {
        registerInstalledPatchKey("ai_assistant")
    }
}
