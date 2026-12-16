// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// This orchestration-only file contains no screen geometry.
// Native agent orchestration; workspace calls are allow-listed, permission-checked,
// cancellable, and limited to eight consecutive tool rounds. No UI geometry applies.
package com.gratis.app.data

import java.util.concurrent.atomic.AtomicBoolean

// Runs provider responses and bounded workspace tools until the provider returns a final answer.
// Approval is delegated to the UI; a denied call is returned to the provider as a tool result.
class NativeAgentLoop(
    private val provider: ProviderClient,
    private val tools: WorkspaceToolExecutor,
    private val maxToolRounds: Int = 8
) {
    fun run(
        providerId: String,
        model: String,
        history: List<ProviderMessage>,
        onText: (String) -> Unit,
        onApprovalRequired: (ProviderToolCall, String, (Boolean) -> Unit) -> Unit,
        onFinished: () -> Unit,
        onFailure: (String) -> Unit
    ): AgentRun {
        val session = RunSession(
            provider = provider,
            tools = tools,
            providerId = providerId,
            model = model,
            history = history,
            maxToolRounds = maxToolRounds,
            onText = onText,
            onApprovalRequired = onApprovalRequired,
            onFinished = onFinished,
            onFailure = onFailure
        )
        session.start()
        return AgentRun { session.cancel() }
    }

    private class RunSession(
        private val provider: ProviderClient,
        private val tools: WorkspaceToolExecutor,
        private val providerId: String,
        private val model: String,
        history: List<ProviderMessage>,
        private val maxToolRounds: Int,
        private val onText: (String) -> Unit,
        private val onApprovalRequired: (ProviderToolCall, String, (Boolean) -> Unit) -> Unit,
        private val onFinished: () -> Unit,
        private val onFailure: (String) -> Unit
    ) {
        private val cancelled = AtomicBoolean(false)
        private val conversation = history.toMutableList()
        @Volatile private var activeRequest: StreamRequest? = null
        private var toolRounds = 0

        fun start() {
            if (cancelled.get()) return
            val pendingCalls = mutableListOf<ProviderToolCall>()
            activeRequest = provider.stream(
                providerId = providerId,
                model = model,
                messages = conversation.toList(),
                callback = object : ProviderCallback {
                    override fun onToken(text: String) {
                        if (!cancelled.get()) onText(text)
                    }

                    override fun onToolCall(call: ProviderToolCall) {
                        if (!cancelled.get()) pendingCalls += call
                    }

                    override fun onComplete() {
                        if (cancelled.get()) return
                        if (pendingCalls.isEmpty()) {
                            onFinished()
                            return
                        }
                        toolRounds += 1
                        if (toolRounds > maxToolRounds) {
                            onFailure("Gratis stopped after $maxToolRounds workspace tool rounds. Ask it to continue with a smaller task.")
                            return
                        }
                        val calls = pendingCalls.toList()
                        conversation += ProviderMessage(
                            role = "assistant",
                            content = "",
                            toolCalls = calls
                        )
                        executeToolAt(calls, 0)
                    }

                    override fun onError(message: String) {
                        if (!cancelled.get()) onFailure(message)
                    }
                },
                tools = WorkspaceToolCatalog.definitions
            )
        }

        private fun executeToolAt(calls: List<ProviderToolCall>, index: Int) {
            if (cancelled.get()) return
            if (index >= calls.size) {
                start()
                return
            }

            val call = calls[index]
            val parsed = runCatching { WorkspaceToolCatalog.toCall(call) }
            val result = parsed.fold(
                onSuccess = { tools.execute(it) },
                onFailure = { WorkspaceToolResult(false, message = it.message ?: "Invalid workspace tool arguments.") }
            )

            fun appendResult(finalResult: WorkspaceToolResult) {
                if (cancelled.get()) return
                val body = buildString {
                    append(finalResult.message)
                    if (finalResult.output.isNotBlank()) {
                        append("\n")
                        append(finalResult.output)
                    }
                }
                conversation += ProviderMessage(
                    role = "tool",
                    content = body,
                    name = call.name,
                    toolCallId = call.id
                )
                executeToolAt(calls, index + 1)
            }

            if (result.approvalRequired) {
                onApprovalRequired(call, result.message) { approved ->
                    if (!cancelled.get()) {
                        val finalResult = if (approved && parsed.isSuccess) {
                            tools.execute(parsed.getOrThrow(), approvedOnce = true)
                        } else {
                            WorkspaceToolResult(false, message = "The owner denied this workspace action. No change was made.")
                        }
                        appendResult(finalResult)
                    }
                }
            } else {
                appendResult(result)
            }
        }

        fun cancel() {
            if (cancelled.compareAndSet(false, true)) {
                activeRequest?.cancel()
                activeRequest = null
            }
        }
    }
}

// Handle used by the chat screen to stop the current stream and all later tool rounds.
class AgentRun internal constructor(private val cancelAction: () -> Unit) {
    fun cancel() = cancelAction()
}
