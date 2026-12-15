package com.spendwise.security;

import com.spendwise.common.ErrorBody;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Writes the standard error JSON from filters, which run before the exception handler applies. */
@Component
@RequiredArgsConstructor
public class ErrorWriter {
    private final JsonMapper mapper;

    public void write(HttpServletResponse res, int status, String code, String message) throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(mapper.writeValueAsString(ErrorBody.of(code, message, null)));
    }
}
