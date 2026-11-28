package com.ebike.service.chatbot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** An answer Gemini cut off at the token limit is dropped so the chatbot uses its own answer instead. */
class GeminiTruncatedAnswerTest {

    private static Map<String, Object> response(String finishReason) {
        return Map.of("candidates", List.of(Map.of(
            "finishReason", finishReason,
            "content", Map.of("parts", List.of(Map.of("text", " Xe phù hợp đi làm vì quãng đường dài và ")))
        )));
    }

    @Test
    void anAnswerStoppedAtTheTokenLimitIsDropped() {
        assertNull(GeminiChatClient.extractText(response("MAX_TOKENS")));
    }

    @Test
    void aNormallyFinishedAnswerIsReturnedTrimmed() {
        assertEquals("Xe phù hợp đi làm vì quãng đường dài và", GeminiChatClient.extractText(response("STOP")));
    }

    @Test
    void emptyResponsesGiveNull() {
        assertNull(GeminiChatClient.extractText(null));
        assertNull(GeminiChatClient.extractText(Map.of()));
    }
}
