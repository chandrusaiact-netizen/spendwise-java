package com.spendwise.ai;

import com.spendwise.config.AppProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Calls OpenAI from the server only. The key is never sent to the browser or written to a log. */
@Component
public class AiProvider {
    private final String model;
    private final boolean configured;
    private final RestClient client;

    public AiProvider(AppProperties props) {
        model = props.openaiModel();
        configured = props.openaiApiKey() != null && !props.openaiApiKey().isBlank();
        SimpleClientHttpRequestFactory http = new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(Duration.ofSeconds(5));
        http.setReadTimeout(Duration.ofSeconds(25));
        RestClient.Builder b = RestClient.builder().baseUrl("https://api.openai.com/v1").requestFactory(http);
        if (configured) b.defaultHeaders(h -> h.setBearerAuth(props.openaiApiKey().trim()));
        client = b.build();
    }

    public record Message(String role, String content) {
    }

    private record Completion(List<Choice> choices) {
    }

    private record Choice(Message message) {
    }

    public boolean isConfigured() {
        return configured;
    }

    public String complete(List<Message> messages) {
        Completion c = client.post().uri("/chat/completions")
                .body(Map.of("model", model, "messages", messages, "temperature", 0.2, "max_tokens", 500))
                .retrieve().body(Completion.class);
        String text = c == null || c.choices() == null || c.choices().isEmpty() || c.choices().getFirst().message() == null ? null : c.choices().getFirst().message().content();
        if (text == null || text.isBlank()) throw new IllegalStateException("AI provider returned an empty response");
        return text.trim();
    }
}
