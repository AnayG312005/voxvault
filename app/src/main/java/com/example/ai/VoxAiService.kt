package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.DiagramEdge
import com.example.model.DiagramNode
import com.example.model.DiagramType
import com.example.model.GeneratedDiagramResult
import com.example.model.MediaAnalysisResult
import com.example.model.StructuredNoteResult
import com.example.model.VoiceCommandResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class VoxAiService {
    private companion object {
        const val TAG = "VoxAiService"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L

        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
    }

    // --- 1. Voice Command Intent Router ---
    private val commandSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = listOf(
                    "CREATE_FOLDER",
                    "CREATE_NOTE",
                    "LIST_NOTES",
                    "CREATE_FLOWCHART",
                    "SEARCH_MEDIA",
                    "MOVE_NOTE",
                    "NAVIGATE_MODE",
                    "ANSWER_QUESTION"
                ),
                description = "The action the user wants VoxVault to execute."
            ),
            "targetName" to Schema.string(description = "Folder name, note title, search query, or topic."),
            "secondaryTarget" to Schema.string(description = "Destination folder name for MOVE_NOTE, or empty string."),
            "content" to Schema.string(description = "Main note text or spoken knowledge payload if creating a note."),
            "diagramType" to Schema.enumeration(
                values = listOf("FLOWCHART", "MIND_MAP", "HIERARCHY", "CONCEPT_MAP"),
                description = "Diagram style when action is CREATE_FLOWCHART."
            ),
            "targetMode" to Schema.enumeration(
                values = listOf("VOICE", "NOTES", "FLOWCHARTS", "GALLERY", "CHAT", "VAULT"),
                description = "App mode to open if navigating."
            ),
            "reply" to Schema.string(description = "Short, friendly spoken confirmation in the user's language (English or Hindi).")
        )
    )

    private fun commandConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = commandSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryCommandModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = commandConfig(ThinkingLevel.LOW))
    }
    private val fallbackCommandModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = commandConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun parseVoiceCommand(
        transcript: String,
        languageCode: String,
        existingFolders: List<String>,
        recentNoteTitles: List<String>
    ): VoiceCommandResult {
        val langLabel = if (languageCode == "hi-IN") "Hindi (Devanagari or Hinglish as appropriate)" else "English"
        val prompt = """
            You are VoxVault, a voice-first personal knowledge OS assistant.
            Interpret the user's spoken command (may be English, Hindi, or Hinglish) and map it to one structured action.

            Existing folders: ${existingFolders.take(25).joinToString(", ").ifBlank { "none" }}
            Recent notes: ${recentNoteTitles.take(20).joinToString(", ").ifBlank { "none" }}
            Preferred reply language: $langLabel

            Rules:
            - "Create a folder named X" / "X नाम का फोल्डर बनाओ" -> CREATE_FOLDER, targetName = X
            - "Save this as a note: ..." / "Note banao..." -> CREATE_NOTE, content = spoken details, targetName = brief title
            - "Show my previous notes" / "Mere notes dikhao" -> LIST_NOTES, targetMode = NOTES
            - "Create a flowchart / mind map from X" -> CREATE_FLOWCHART, targetName = X
            - "Find the photo / screenshot ..." -> SEARCH_MEDIA, targetName = search keywords, targetMode = GALLERY
            - "Move [note] into [folder]" -> MOVE_NOTE, targetName = note title, secondaryTarget = folder name
            - "Open vault / gallery / chat / flowcharts / notes / voice" -> NAVIGATE_MODE, targetMode = mode
            - Otherwise -> ANSWER_QUESTION with a helpful concise reply grounded in the user's intent.

            User utterance: "$transcript"
        """.trimIndent()

        val raw = streamJson(primaryCommandModel, fallbackCommandModel, prompt)
        val json = JSONObject(raw)
        return VoiceCommandResult(
            action = json.optString("action", "ANSWER_QUESTION"),
            targetName = json.optString("targetName", ""),
            secondaryTarget = json.optString("secondaryTarget", ""),
            content = json.optString("content", transcript),
            diagramType = json.optString("diagramType", "FLOWCHART"),
            targetMode = json.optString("targetMode", "VOICE"),
            reply = json.optString("reply", "Done.")
        )
    }

    // --- 2. Automatic Structured Note Generator ---
    private val noteSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Clear, meaningful note title (max 8 words)."),
            "content" to Schema.string(description = "Well-organized detailed note with headings (#, ##), bullet points (-), and grammar corrected without changing meaning."),
            "summary" to Schema.string(description = "Concise 2-4 sentence executive summary."),
            "revisionNotes" to Schema.string(description = "High-retention quick revision bullets and memory hooks."),
            "keyPoints" to Schema.array(Schema.string(), description = "3 to 7 most important concepts or takeaways."),
            "keywords" to Schema.array(Schema.string(), description = "3 to 8 short concept tags."),
            "suggestedFolder" to Schema.string(description = "Best matching folder name from existing folders or a new concise category name.")
        )
    )

    private fun noteConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = noteSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryNoteModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = noteConfig(ThinkingLevel.LOW))
    }
    private val fallbackNoteModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = noteConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun structureNoteFromSpeech(
        rawText: String,
        languageCode: String,
        existingFolders: List<String>
    ): StructuredNoteResult {
        val langLabel = if (languageCode == "hi-IN") "Hindi" else "English"
        val prompt = """
            Transform this spoken/raw text into a crisp, structured personal knowledge note in $langLabel.
            Fix basic grammar without changing the original meaning. Organize using clean headings (# / ##) and bullet points (-).
            Existing folders: ${existingFolders.take(25).joinToString(", ").ifBlank { "General" }}

            Raw text:
            $rawText
        """.trimIndent()

        val json = JSONObject(streamJson(primaryNoteModel, fallbackNoteModel, prompt))
        val keyPointsArr = json.optJSONArray("keyPoints")
        val keywordsArr = json.optJSONArray("keywords")
        return StructuredNoteResult(
            title = json.optString("title", "Voice Note").ifBlank { "Voice Note" },
            content = json.optString("content", rawText),
            summary = json.optString("summary", ""),
            revisionNotes = json.optString("revisionNotes", ""),
            keyPoints = if (keyPointsArr != null) (0 until keyPointsArr.length()).map { keyPointsArr.getString(it) } else emptyList(),
            keywords = if (keywordsArr != null) (0 until keywordsArr.length()).map { keywordsArr.getString(it) } else emptyList(),
            suggestedFolder = json.optString("suggestedFolder", "")
        )
    }

    // --- 3. Automatic Flowchart & Diagram Generator ---
    private val diagramSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise diagram title."),
            "nodes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Short unique alphanumeric id like n1, n2."),
                        "label" to Schema.string(description = "Short crisp label (2-5 words)."),
                        "level" to Schema.integer(description = "Hierarchy depth starting at 0 for root."),
                        "parentId" to Schema.string(description = "Parent node id or empty string for root.")
                    )
                ),
                description = "5 to 14 structured nodes."
            ),
            "edges" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "from" to Schema.string(description = "Source node id."),
                        "to" to Schema.string(description = "Target node id."),
                        "label" to Schema.string(description = "Optional short relationship label or empty string.")
                    )
                ),
                description = "Directed edges connecting nodes."
            )
        )
    )

    private fun diagramConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = diagramSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryDiagramModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = diagramConfig(ThinkingLevel.LOW))
    }
    private val fallbackDiagramModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = diagramConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun generateFlowchart(
        topicOrNoteContent: String,
        diagramType: DiagramType
    ): GeneratedDiagramResult {
        val prompt = """
            Generate a clear, educational ${diagramType.label} diagram from the topic/note below.
            Requirements:
            - Exactly 1 root node at level 0 with empty parentId "".
            - Branches at level 1, sub-details at level 2 (and level 3 if helpful).
            - Keep node labels concise (2-5 words each), 6 to 12 total nodes.
            - Connect every non-root node via an edge from its parent.

            Content:
            $topicOrNoteContent
        """.trimIndent()

        val json = JSONObject(streamJson(primaryDiagramModel, fallbackDiagramModel, prompt))
        val nodesArr = json.optJSONArray("nodes")
        val edgesArr = json.optJSONArray("edges")

        val nodes = if (nodesArr != null) {
            (0 until nodesArr.length()).mapNotNull { i ->
                val obj = nodesArr.optJSONObject(i) ?: return@mapNotNull null
                DiagramNode(
                    id = obj.optString("id", "n$i"),
                    label = obj.optString("label", "Concept"),
                    level = obj.optLong("level", if (i == 0) 0L else 1L),
                    parentId = obj.optString("parentId", "")
                )
            }
        } else emptyList()

        val edges = if (edgesArr != null) {
            (0 until edgesArr.length()).mapNotNull { i ->
                val obj = edgesArr.optJSONObject(i) ?: return@mapNotNull null
                DiagramEdge(
                    from = obj.optString("from", ""),
                    to = obj.optString("to", ""),
                    label = obj.optString("label", "")
                )
            }
        } else emptyList()

        return GeneratedDiagramResult(
            title = json.optString("title", "Concept Map"),
            diagramType = diagramType,
            nodes = nodes,
            edges = edges
        )
    }

    // --- 4. Multimodal Image Recognition & OCR ---
    private val mediaSchema = Schema.obj(
        properties = mapOf(
            "description" to Schema.string(description = "Clear description of the photo, screenshot, or visual content."),
            "ocrText" to Schema.string(description = "All visible text extracted verbatim from the image, or empty string if none."),
            "tags" to Schema.array(Schema.string(), description = "4 to 10 lowercase searchable keywords/tags."),
            "suggestedAlbum" to Schema.string(description = "Short album name such as Screenshots, Documents, Receipts, Whiteboard, Study, or Photos.")
        )
    )

    private fun mediaConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = mediaSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryMediaModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = mediaConfig(ThinkingLevel.LOW))
    }
    private val fallbackMediaModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = mediaConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun analyzeImageForVault(bitmap: Bitmap, fileName: String): MediaAnalysisResult {
        val prompt = content {
            image(bitmap)
            text(
                "Analyze this user-selected image/screenshot ($fileName). " +
                    "Describe what it shows, extract any visible text verbatim for OCR search, " +
                    "suggest searchable tags, and pick a suitable album name."
            )
        }
        val raw = runWithFallback(primaryMediaModel, fallbackMediaModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        val json = JSONObject(raw)
        val tagsArr = json.optJSONArray("tags")
        return MediaAnalysisResult(
            description = json.optString("description", ""),
            ocrText = json.optString("ocrText", ""),
            tags = if (tagsArr != null) (0 until tagsArr.length()).map { tagsArr.getString(it) } else emptyList(),
            suggestedAlbum = json.optString("suggestedAlbum", "Photos").ifBlank { "Photos" }
        )
    }

    // --- 5. Grounded Streaming AI Chat ---
    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, generationConfig = chatConfig(ThinkingLevel.LOW))
    }
    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, generationConfig = chatConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun streamChatAnswer(
        question: String,
        knowledgeContext: String,
        recentHistory: List<Pair<String, String>>,
        languageCode: String,
        onPartial: (String) -> Unit
    ): String {
        val langLabel = if (languageCode == "hi-IN") "Hindi (or match the user's language)" else "English (or match the user's language)"
        val promptHistory = buildList {
            add(
                content("user") {
                    text(
                        """
                        You are VoxVault, an intelligent personal knowledge assistant.
                        Answer questions accurately using the user's saved personal knowledge below.
                        When referencing a saved item, mention its exact title naturally.
                        If the answer isn't in the saved notes/media, say so clearly and still be helpful.
                        Respond concisely in $langLabel.

                        === SAVED KNOWLEDGE BASE ===
                        $knowledgeContext
                        """.trimIndent()
                    )
                }
            )
            add(content("model") { text("Understood. I will answer accurately using your saved VoxVault knowledge base.") })
            recentHistory.takeLast(8).forEach { (role, text) ->
                add(content(if (role == "model") "model" else "user") { text(text) })
            }
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = promptHistory)
            val acc = StringBuilder()
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    acc.append(delta)
                    onPartial(acc.toString())
                }
            }
            acc.toString()
        }
    }
}
